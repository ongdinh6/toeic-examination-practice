# Kiến trúc ứng dụng

Tài liệu này mô tả cách các phần của ứng dụng luyện TOEIC phối hợp với nhau: từ một cuốn sách PDF đến một bài thi
được trộn từ nhiều đề. Hướng dẫn cài đặt và chạy nằm trong [README](../README.md).

## Tổng quan

```mermaid
flowchart LR
    subgraph Browser["Trình duyệt"]
        UI["React + Vite<br/>(Tailwind CSS)"]
    end
    subgraph Backend["Spring Boot (:8081)"]
        API["REST API /api/**"]
        Auth["AuthInterceptor<br/>(chặn mặc định)"]
        Import["Import pipeline<br/>(1 job / đề, chạy tuần tự)"]
        Exam["Bộ sinh đề + chấm điểm"]
        Pdf["PDFBox<br/>(cắt trang, render ảnh)"]
    end
    DB[("PostgreSQL<br/>Flyway")]
    Store[["storage/<br/>file PDF, ảnh trang"]]
    LLM{{"LLM<br/>Gemini (mặc định) · Claude"}}

    UI -- "/api (Vite proxy :5174)" --> Auth --> API
    API --> Import & Exam
    Import --> Pdf --> Store
    Import -- "PDF đề + đáp án" --> LLM
    Import -- "viết giải thích hàng loạt" --> LLM
    API & Import & Exam --> DB
```

| Thành phần | Công nghệ | Thư mục |
|---|---|---|
| Frontend | React 19, TypeScript, Vite, react-router, react-markdown, Tailwind CSS v4 | `frontend/` |
| Backend | Spring Boot 4.2, Java 21, Spring Data JPA (Hibernate), Flyway | `backend/` |
| Cơ sở dữ liệu | PostgreSQL | migration trong `backend/src/main/resources/db/migration` |
| Đọc PDF | Apache PDFBox | `backend/.../pdf/` |
| AI | Google Gen AI SDK (Gemini), Anthropic Java SDK (Claude) | `backend/.../gemini/`, `backend/.../claude/` |

Một quản trị viên quản lý đề; **học viên tự đăng ký** và mỗi người có nhật ký học tập riêng (xem
[Đăng nhập và phân quyền](#đăng-nhập-và-phân-quyền)).

## Mô hình dữ liệu

```mermaid
erDiagram
    BOOK ||--o{ TEST_SET : "có"
    SOURCE_FILE ||--o{ TEST_SET : "trang đề / đáp án"
    TEST_SET ||--o{ QUESTION_GROUP : "gồm"
    QUESTION_GROUP ||--|{ QUESTION : "gồm"
    TEST_SET ||--o{ IMPORT_JOB : "được import bởi"
    EXAM ||--|{ EXAM_QUESTION : "gồm"
    QUESTION ||--o{ EXAM_QUESTION : "xuất hiện trong"
    QUESTION ||--o{ QUESTION_REPORT : "bị báo lỗi"
    APP_USER |o--o{ EXAM : "làm"

    TEST_SET { int number  string status "EMPTY | DRAFT | PUBLISHED" }
    QUESTION_GROUP { int part  string group_type "SINGLE | PASSAGE | DOUBLE | TRIPLE"  text passage "Markdown" }
    QUESTION { int number  text prompt  text option_a_to_d  char answer  text explanation }
    EXAM_QUESTION { int display_number  char choice }
    QUESTION_REPORT { text reason  text suggested_fields  string status "OPEN | RESOLVED" }
    APP_USER { string username "chữ thường, duy nhất"  string password_hash "PBKDF2, Base64"  bool locked }
    EXAM { string mode  string status  int correct_count  bigint user_id "NULL = tài khoản trong cấu hình" }
```

- **`QuestionGroup` là đơn vị để trộn đề.** Một câu Part 5 là một nhóm `SINGLE`; một đoạn văn Part 6/7 cùng các câu
  hỏi của nó là một nhóm `PASSAGE` / `DOUBLE` / `TRIPLE` và không bao giờ bị tách ra.
- **Bài thi là ảnh chụp cố định.** `ExamQuestion` lưu câu nào, thứ tự nào và số câu hiển thị (`display_number`), nên
  sửa đề sau này không làm thay đổi bài đã làm. Vì vậy câu hỏi đã nằm trong một bài thi thì không xóa được.
- Entity chỉ giữ khóa ngoại dạng ID (không dùng quan hệ JPA) để tránh lỗi lazy-loading và giữ truy vấn rõ ràng.
- Quy ước lưu trữ mà cả prompt AI lẫn frontend dựa vào: đoạn văn là Markdown; chỗ trống Part 6 là `[[131]]`; nhiều văn
  bản trong một nhóm được ngăn bằng dòng `---`; `source_pages` là số trang tuyệt đối trong file PDF đề.

## Import đề từ PDF

```mermaid
sequenceDiagram
    actor Admin
    participant UI as Thư viện đề
    participant API as ImportService
    participant PDF as PdfService
    participant LLM as Gemini / Claude
    participant DB as PostgreSQL

    Admin->>UI: upload PDF đề + đáp án, khai báo khoảng trang từng đề
    UI->>API: POST /api/imports
    API->>DB: tạo TestSet + ImportJob (QUEUED) cho mỗi đề
    loop mỗi đề, lần lượt (1 luồng)
        API->>PDF: cắt trang của đề thành PDF nhỏ (~0,5 MB)
        loop Part 5, Part 6, Part 7
            API->>LLM: system prompt + PDF + yêu cầu Part
            LLM-->>API: JSON theo schema (nhóm, đoạn văn, câu hỏi)
            API->>DB: lưu checkpoint của Part
        end
        API->>LLM: trang đáp án (PDF hoặc ảnh)
        LLM-->>API: đáp án 101–200
        API->>DB: ghi nhóm + câu hỏi, đề chuyển sang DRAFT
    end
    Admin->>UI: duyệt / sửa, rồi Publish
```

- **Một lượt gọi cho mỗi Part** giữ phản hồi ngắn và cho phép dùng lại cache prompt (system prompt và PDF giống nhau
  giữa các lượt).
- **Checkpoint**: kết quả từng Part được lưu vào `import_job.checkpoint`. Job lỗi giữa chừng (thường do hết hạn mức)
  khi chạy lại chỉ làm những Part còn thiếu.
- **Hạn mức Gemini miễn phí** khoảng 20 lượt/ngày cho mỗi model. `app.gemini.model` là danh sách model; model nào hết
  hạn mức trong ngày sẽ được bỏ qua để chuyển sang model kế tiếp. Lỗi theo phút (429) và quá tải (503) được thử lại.
- **Kiểm tra sau import** (`LibraryService.warnings`): số câu từng Part so với chuẩn 30/16/54, câu thiếu đáp án hoặc
  thiếu lựa chọn, số câu trùng. Đề chỉ được publish khi đủ đáp án.
- Khi cắt PDF, annotation (link) bị loại bỏ vì chúng kéo theo cả các trang khác, làm file phình từ 0,5 MB lên 87 MB.

### Lớp gọi AI

`LlmClient` là interface chung với thao tác `extract` (trả JSON theo kiểu dữ liệu cho trước), dùng cho cả import và
viết giải thích. Bean được chọn bằng `app.llm.provider`:

| | `GeminiLlmClient` (mặc định) | `ClaudeLlmClient` |
|---|---|---|
| Ràng buộc JSON | `responseJsonSchema`, schema sinh từ record Java (`JsonSchemas`) | Structured outputs |
| Phản hồi dài | Một request, tối đa 65k token | Streaming, tối đa 64k token |
| Chi phí | Gói miễn phí, xoay vòng model khi hết hạn mức | Trả phí, prompt caching |

## Tạo đề và làm bài

`ExamGenerator` là logic thuần (không truy cập DB) và có unit test riêng.

- **Full Reading**: 30 câu Part 5, 4 đoạn Part 6, rồi Part 7. Các đoạn đơn của Part 7 đi theo **khung số câu của một đề
  thật chọn ngẫu nhiên** (ví dụ 2-2-2-2-3-3-3-4-4-4), nên tổng vẫn là 29 câu; tiếp theo là 2 đoạn đôi và 3 đoạn ba.
- **Luyện theo Part**: lấy trọn các nhóm cho đến khi đủ số câu yêu cầu.
- Hai chế độ trên trộn nhóm từ các đề trong `testIds` (đề của bất kỳ bộ sách nào; trống = mọi đề đã publish).
- **Ôn theo đề** (`TEST`): đúng một đề, cả đề (75 phút) hoặc một Part, giữ nguyên thứ tự và số câu của sách
  (`ExamGenerator.wholeTest`).
- Tên bài làm ghi các đề đã chọn, ví dụ `Hackers TOEIC 3 Reading - Test 4 + Hackers TOEIC 2 Reading - Test 1-3, 7 - Full
  Reading` (`ExamService.title`); không chọn đề nào thì giữ tên chung "Đề Reading ngẫu nhiên" / "Luyện Part n".
- Nhóm học viên chưa gặp được ưu tiên trước, nhưng mỗi chỗ có 30% khả năng dành cho một nhóm có **câu sai chưa sửa**
  (`MISTAKE_SHARE`). Khi hết câu mới, câu sai đứng trước các câu đã làm đúng.
- **Ôn câu sai** (`MISTAKES`): một câu là "sai chưa sửa" khi câu trả lời gần nhất trong các bài đã nộp là sai (câu bỏ
  trống không tính). Tính trực tiếp từ lịch sử (`ExamService.openMistakes`), không có bảng riêng. Bài ôn lấy câu sai
  lâu nhất trước, đủ khoảng 30 câu, giữ nguyên cả đoạn văn và đánh số từ 1.
- Khi hiển thị, câu (trừ bài ôn theo đề) được đánh số lại liên tục (101, 102, …); chỗ trống `[[n]]` trong đoạn văn và tiêu đề "Questions
  X-Y" được đổi theo. Đáp án chỉ được trả về sau khi nộp bài.
- Giải thích đáp án đọc thẳng từ `question.explanation`, cũng chỉ sau khi nộp bài; học viên không gọi AI.

### Giải thích đáp án (`explain/`)

- Quản trị viên bấm *Tạo giải thích* ở thư viện. `ExplanationService` xếp hàng mỗi đề đã publish còn thiếu giải thích
  thành một tác vụ, chạy chung luồng với import để cùng chia hạn mức AI.
- `ExplanationBatches` gom tối đa 30 câu mỗi lần gọi (khoảng 4 lần gọi một đề), không trộn Part và không tách đoạn văn.
- Mỗi lô xong được lưu ngay. Hết hạn mức thì dừng; bấm lại sẽ chỉ làm tiếp các câu còn thiếu.
- Giải thích không nhắc số câu, vì câu được đánh số lại trong bài thi.
- Sửa được ở màn hình duyệt đề. Đổi đáp án hoặc lựa chọn của câu sẽ xóa giải thích cũ để lần sau viết lại.

## Báo lỗi và chỉnh sửa đề

- Trong lúc luyện, mỗi câu có nút ⚑. Báo lỗi gồm lý do (bắt buộc) và bản sửa đề xuất cho đề bài, lựa chọn, đáp án,
  đoạn văn. Bản sửa dùng đoạn văn gốc (`rawPassage`, số câu gốc) để áp dụng được nguyên vẹn.
- Màn hình duyệt đề đếm báo lỗi chưa xử lý theo từng Part, tô đỏ câu bị báo, cho phép áp dụng đề xuất vào form và đánh
  dấu đã xử lý.
- Quản trị viên có thể tự thêm section (câu Part 5, hoặc đoạn văn kèm nhiều câu) và thêm hoặc xóa câu.

## Đăng nhập và phân quyền

- Hai tài khoản trong cấu hình: **quản trị** (`app.admin.*`, toàn quyền) và **luyện đề dùng chung**
  (`app.learner.*`, mặc định tên `hocvien`, có thể tắt bằng cách để trống mật khẩu). Đề lấy từ sách có bản quyền nên
  không có gì mở cho người chưa đăng nhập.
- **Học viên tự đăng ký** (`POST /api/auth/register`, bảng `app_user`, quyền `LEARNER`) rồi được đăng nhập luôn.
  Tên đăng nhập 3–30 ký tự (chữ không dấu, số, `.`, `_`), lưu chữ thường, không trùng với nhau hay với hai tài khoản
  trong cấu hình. Form kiểm tra tên trong lúc gõ (`GET /api/auth/username-check`); tên trùng trả 409 kèm 3 gợi ý còn
  trống (`UsernamePolicy.suggestions`: thêm năm hoặc số, bỏ dấu tiếng Việt). Toàn site tối đa 20 lượt đăng ký mỗi giờ.
- **Mật khẩu** (`PasswordHasher`) lưu dạng `pbkdf2_sha256$<số vòng>$<salt>$<hash>`, salt và hash mã hóa Base64.
  Không lưu Base64 của chính mật khẩu: Base64 giải ngược được ngay, ai đọc được bản dump database sẽ biết mật khẩu của
  mọi người. Salt ngẫu nhiên cho từng tài khoản; số vòng lưu kèm nên tăng về sau mà không làm hỏng tài khoản cũ.
- **Nhật ký học tập riêng**: `exam.user_id` là chủ bài thi (`NULL` = tài khoản trong cấu hình, gồm cả các bài cũ).
  `ExamService` chỉ cho chủ bài xem, trả lời, nộp, xóa; bài của người khác trả 404. Quản trị viên xem được mọi bài nhưng
  chỉ đọc (`ExamView.mine = false`). Khi tạo đề, câu "chưa làm" được tính theo từng học viên.
- **Quản lý học viên** (`/api/admin/learners`, chỉ quản trị viên): danh sách kèm số bài, điểm trung bình, lần đăng nhập
  cuối; nhật ký từng người (độ chính xác theo Part trên các bài đã nộp, danh sách bài); khóa / mở khóa. Khóa tài khoản
  xóa mọi phiên của học viên đó; đăng nhập đúng mật khẩu vào tài khoản bị khóa trả 403 (sai mật khẩu vẫn là 401, nên
  người lạ không biết tài khoản bị khóa).
- **Cấp quyền quản trị**: quản trị viên đặt `app_user.role` = `ADMIN` / `LEARNER` cho bất kỳ tài khoản đã đăng ký nào;
  phiên đang mở của tài khoản đó đổi quyền ngay (`AuthService.applyRole`). Một quản trị viên đã đăng ký không tự khóa
  hay tự bỏ quyền của mình được.
- **Đặt lại mật khẩu**: quản trị viên đưa mật khẩu của học viên về `000000` (`AuthService.resetPassword`, có dialog xác
  nhận); học viên bị đăng xuất khỏi mọi thiết bị và nên đổi mật khẩu ngay. Không áp dụng cho tài khoản quản trị.
- **Hồ sơ của tôi** (`/api/profile`): mỗi tài khoản đã đăng ký chọn biểu tượng con vật (`app_user.avatar`, danh sách
  khóa trong `auth/Avatars` và `frontend/src/avatars.ts`), đổi mật khẩu (cần mật khẩu hiện tại; các thiết bị khác bị
  đăng xuất) và xem nhật ký học tập của mình. Hai tài khoản trong cấu hình có biểu tượng cố định theo tên và đổi mật
  khẩu bằng biến môi trường.
- Đăng nhập thành công trả cookie `toeic_admin` (HttpOnly, SameSite=Lax, 7 ngày). Phiên được giữ trong bộ nhớ, nên
  khởi động lại backend sẽ đăng xuất. Sai mật khẩu 5 lần liên tiếp thì tạm khóa 1 phút.
- `AuthInterceptor` **chặn mặc định** mọi `/api/**`. `ApiAccess.required` trả về quyền cần có: không cần gì cho
  `/api/auth/*`; `LEARNER` cho làm bài, báo lỗi, danh sách bộ sách và ảnh trang gốc; `ADMIN` cho mọi thứ
  còn lại. API mới của thư viện vì vậy tự động chỉ dành cho quản trị viên.
- Chưa đăng nhập → 401 kèm `authRequired: true`, frontend hiện form đăng nhập thay cho trang. Tài khoản luyện đề gọi
  API thư viện → 403; menu *Thư viện đề* chỉ hiện với quản trị viên.

## Frontend

| Trang | Đường dẫn | Ghi chú |
|---|---|---|
| Luyện đề | `/` | Tạo đề (Full Reading / theo Part, trộn từ các đề đã chọn; ôn theo đề), nhắc làm lại câu sai, lịch sử làm bài |
| Làm bài / kết quả | `/exams/:id` | Đồng hồ, lưới câu, nộp bài, giải thích đáp án, báo lỗi |
| Thư viện đề | `/library` | Cần đăng nhập. Danh sách đề, tiến độ import, tạo giải thích, form import |
| Duyệt / sửa đề | `/library/tests/:id` | Cần đăng nhập. Ảnh trang gốc cạnh dữ liệu, sửa, thêm section, xử lý báo lỗi |
| Học viên | `/learners`, `/learners/:id` | Quản trị viên. Danh sách, hồ sơ học viên: nhật ký học tập, khóa, cấp quyền quản trị, đặt lại mật khẩu |
| Hồ sơ của tôi | `/profile` | Biểu tượng, đổi mật khẩu, nhật ký học tập của chính mình |

Màn hình đăng nhập (`components/RequireLogin.tsx`) có hai tab *Đăng nhập* / *Đăng ký*; trang quản trị chỉ có tab đăng
nhập. Sau khi đăng nhập, góc phải thanh trên cùng hiện biểu tượng con vật của tài khoản; bấm vào để mở *Hồ sơ của tôi*
hoặc đăng xuất. Mọi trang trừ trang chủ có **breadcrumb** (`components/Breadcrumbs.tsx`, tính từ URL; trang chi tiết
đặt tên mục cuối bằng `useCrumb`).

- Giao diện dùng Tailwind CSS v4. Các thành phần dùng chung (`.card`, `.btn`, `.field`, `.badge-*`…) định nghĩa một lần
  trong `src/index.css`; bố cục dùng utility class trực tiếp. Dark mode theo hệ điều hành.
- Responsive từ màn hình điện thoại: trang làm bài có cột bên cố định trên màn hình lớn và thanh dưới cố định (đồng hồ,
  lưới câu, nộp bài) trên điện thoại.
- `src/api.ts` chứa kiểu dữ liệu khớp với DTO của backend và mọi lời gọi API; `src/auth.tsx` giữ trạng thái đăng nhập.

## Cấu hình

Tất cả nằm trong `backend/src/main/resources/application.properties` và đọc được từ biến môi trường. Thông tin bí mật
đặt trong `application-local.properties` (đã git-ignore), được nạp qua `spring.config.import`.

| Thuộc tính | Biến môi trường | Mặc định |
|---|---|---|
| `spring.datasource.url` | `DB_URL` | `jdbc:postgresql://localhost:5432/toeic_practice` |
| `spring.datasource.password` | `DB_PASSWORD` | (trống) |
| `app.db.schema` | `DB_SCHEMA` | `public` (dùng schema riêng, ví dụ `toeic`, khi chung database với ứng dụng khác) |
| `app.llm.provider` | `LLM_PROVIDER` | `gemini` |
| `app.gemini.api-key` / `app.gemini.model` | `GEMINI_API_KEY` / `GEMINI_MODEL` | danh sách model Flash |
| `app.claude.api-key` / `app.claude.model` | `ANTHROPIC_API_KEY` / `CLAUDE_MODEL` | `claude-opus-5-5` |
| `app.admin.username` / `app.admin.password` | `ADMIN_USERNAME` / `ADMIN_PASSWORD` | `admin` / (trống: không đăng nhập được) |
| `app.learner.username` / `app.learner.password` | `LEARNER_USERNAME` / `LEARNER_PASSWORD` | `hocvien` / (trống: tắt tài khoản luyện đề) |
| `app.storage-dir` | `APP_STORAGE_DIR` | `../storage` |
| `app.auth.secure-cookie` | `APP_AUTH_SECURE_COOKIE` | `false` (`true` trên Render) |
| `server.port` | `PORT` | `8081` |

Thay đổi schema luôn đi kèm migration mới `V<n>__*.sql`; Hibernate chạy ở chế độ `validate`.

## CI/CD và triển khai

```mermaid
flowchart TB
    subgraph GHA["GitHub Actions (.github/workflows/ci.yml)"]
        BE["Backend tests<br/>./mvnw test"]
        FE["Frontend<br/>lint + build"]
        DK["Docker image builds<br/>(không push)"]
        BE & FE --> DK
    end
    Push["push / pull request"] --> BE & FE
    DK -- "check xanh trên main" --> Render
    subgraph Render["Render (render.yaml, vùng Singapore)"]
        Web["Web service (Docker, Free)<br/>Spring Boot + bản build React"]
        PG[("Postgres Free<br/>toeic_practice")]
        Web --> PG
    end
    Sync["scripts/sync-db-to-render.sh<br/>(dữ liệu local → Render)"] --> PG
```

- **Một image cho cả ứng dụng** (`Dockerfile`): stage 1 build React, stage 2 đóng bản build vào
  `classpath:/static` của Spring Boot và đóng gói jar, stage 3 chạy trên JRE 21 bằng user không phải root. File
  `application-local*.properties` bị xóa trước khi build để bí mật không bao giờ nằm trong image.
- **Định tuyến phía client**: `SpaController` trả `index.html` cho `/library/**` và `/exams/**` để tải lại trang
  hoặc mở link trực tiếp vẫn chạy. Ở môi trường dev, Vite đảm nhận việc này.
- **Kết nối database**: Render cung cấp `DATABASE_URL` dạng `postgresql://user:pass@host/db`; `docker/entrypoint.sh`
  đổi nó thành JDBC URL không kèm mật khẩu, còn tài khoản lấy từ `DB_USERNAME` / `DB_PASSWORD`.
- **Deploy có kiểm soát**: `autoDeployTrigger: checksPass` khiến Render chỉ deploy commit trên `main` khi mọi check
  CI đã xanh.
- **Bảo mật khi chạy HTTPS**: `APP_AUTH_SECURE_COOKIE=true` thêm cờ `Secure` cho cookie phiên.
- **Gói Free**: RAM 512 MB (JVM giới hạn ở 70% và tự khởi động lại khi hết bộ nhớ), ổ đĩa tạm thời, service ngủ khi
  không có truy cập. Vì vậy việc import diễn ra ở máy local và dữ liệu được đẩy lên bằng
  `scripts/sync-db-to-render.sh` (dump dữ liệu, rồi `TRUNCATE` và nạp lại trong một transaction, có kiểm tra phiên
  bản schema hai bên trùng nhau). Ảnh trang gốc trả 404 có thông báo khi file PDF không còn trên máy chủ.

## Giới hạn hiện tại

- Mới hỗ trợ phần **Reading** (Part 5–7). Listening cần cắt audio theo từng câu và chưa được làm.
- Phiên đăng nhập lưu trong bộ nhớ: chỉ phù hợp chạy cục bộ, một tiến trình backend.
- Tài liệu nguồn là sách có bản quyền: chỉ dùng cá nhân, không đưa lên kho mã hay triển khai công khai.
