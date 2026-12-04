# Luyện TOEIC cùng Đình nè

Ứng dụng web luyện **TOEIC Reading** từ chính các cuốn sách đề bạn có. Bạn upload file PDF đề và đáp án, AI đọc
từng trang và chuyển thành ngân hàng câu hỏi. Sau khi bạn duyệt, ứng dụng **trộn câu hỏi giữa các đề và các bộ sách**
để tạo đề mới mỗi lần luyện.

## Tính năng

- **Import đề từ PDF bằng AI**: Gemini (gói miễn phí) hoặc Claude đọc Part 5, 6, 7 và bảng đáp án, kể cả sách scan.
  Mỗi đề vào trạng thái *chờ duyệt*, kèm cảnh báo khi thiếu câu, thiếu đáp án hoặc số câu lệch chuẩn 30/16/54.
- **Duyệt và sửa đề**: xem ảnh trang gốc cạnh dữ liệu đã trích; sửa đề bài, lựa chọn, đáp án, đoạn văn; tự thêm
  section hoặc câu hỏi; publish khi đã sẵn sàng.
- **Trộn đề thông minh**: Full Reading 100 câu / 75 phút theo đúng cấu trúc TOEIC, hoặc luyện riêng từng Part, lấy câu từ
  mọi đề hoặc chỉ trộn những đề học viên chọn (ví dụ Test 1 của Hackers 2 với Test 4 của Hackers 3). Các đoạn văn luôn đi kèm đủ câu hỏi của nó; câu chưa làm được ưu tiên, xen kẽ khoảng 30% câu từng làm sai.
- **Ôn theo đề**: chọn một đề trong sách, làm cả đề hoặc một Part, giữ nguyên thứ tự và số câu gốc.
- **Nhắc làm lại câu sai**: trang luyện đề và trang kết quả báo số câu sai chưa sửa được; bấm *Làm lại câu sai* để
  tạo bài ôn khoảng 30 câu. Làm đúng một lần là câu được gỡ khỏi danh sách.
- **Làm bài và xem kết quả**: đồng hồ đếm ngược, lưới câu hỏi, điểm theo từng Part, xem lại trang gốc.
- **Giải thích bằng tiếng Việt** cho từng câu: dịch nghĩa, lý do đáp án đúng/sai, từ vựng. Quản trị viên bấm *Tạo
  giải thích* trong thư viện, AI viết cho cả đề và lưu vào database; học viên đọc ngay khi xem kết quả. Có thể sửa
  từng giải thích trong màn hình duyệt đề.
- **Báo lỗi câu hỏi** ngay khi luyện (⚑), kèm lý do và bản sửa đề xuất; lỗi được đánh dấu và đếm theo từng Part trong
  màn hình sửa đề.
- **Phải đăng nhập mới luyện đề được** (nội dung sách có bản quyền, nên không mở công khai). Học viên **tự đăng ký**
  bằng tên đăng nhập và mật khẩu; ứng dụng gợi ý tên khác khi tên bị trùng. Mỗi tài khoản có **nhật ký học tập
  riêng**: lịch sử làm bài, và đề mới ưu tiên câu mà chính học viên đó chưa gặp. Vẫn còn tài khoản luyện đề dùng chung
  trong cấu hình nếu muốn.
- **Quản lý học viên** (quản trị viên): danh sách học viên, hồ sơ từng người với nhật ký học tập (độ chính xác theo
  Part, từng bài đã làm), khóa / mở khóa, cấp hoặc bỏ quyền quản trị, đặt lại mật khẩu về `000000`. Chỉ tài khoản quản trị được
  import, sửa và publish đề.
- **Hồ sơ của tôi**: mỗi tài khoản có một biểu tượng con vật (hiện ở góc trên sau khi đăng nhập), tự chọn biểu tượng
  khác, đổi mật khẩu và xem nhật ký học tập của mình. Mọi trang có breadcrumb.
- Giao diện **responsive** (điện thoại, máy tính bảng, máy tính) và hỗ trợ dark mode.

## Công nghệ

| | |
|---|---|
| Frontend | React 19, TypeScript, Vite, Tailwind CSS v4 |
| Backend | Java 21, Spring Boot 4.2, Spring Data JPA, Flyway |
| Cơ sở dữ liệu | PostgreSQL |
| PDF | Apache PDFBox |
| AI | Google Gemini (Gen AI SDK), Anthropic Claude (Java SDK) |

Chi tiết thiết kế: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Cài đặt

### Yêu cầu

- JDK 21 (Maven Wrapper có sẵn, không cần cài Maven)
- Node.js 22+
- PostgreSQL 15+
- Một API key Gemini miễn phí từ [Google AI Studio](https://aistudio.google.com/apikey) (hoặc API key Claude)

### 1. Tạo database

```sql
CREATE DATABASE toeic_practice;
```

Bảng được tạo tự động bằng Flyway khi backend khởi động lần đầu.

### 2. Cấu hình cá nhân

Tạo file `backend/src/main/resources/application-local.properties`. File này đã nằm trong `.gitignore`; **không bao giờ
commit nó**.

```properties
# PostgreSQL
spring.datasource.url=jdbc:postgresql://localhost:5432/toeic_practice
spring.datasource.password=<mật khẩu postgres>
# Nếu dùng chung database với ứng dụng khác, đặt bảng vào schema riêng:
# spring.datasource.url=jdbc:postgresql://localhost:5432/<database>?currentSchema=toeic
# app.db.schema=toeic

# AI đọc PDF và giải thích (mặc định Gemini)
app.gemini.api-key=<Gemini API key>
# app.llm.provider=claude
# app.claude.api-key=<Anthropic API key>

# Tài khoản quản trị thư viện đề
app.admin.username=<tên đăng nhập>
app.admin.password=<mật khẩu>

# Tài khoản luyện đề dùng chung (bỏ trống mật khẩu = chỉ quản trị viên luyện được)
app.learner.username=hocvien
app.learner.password=<mật khẩu>
```

Mọi thuộc tính khác và biến môi trường tương ứng được liệt kê trong
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#cấu-hình).

### 3. Chạy

```bash
# Terminal 1: backend, http://localhost:8081
cd backend
./mvnw spring-boot:run

# Terminal 2: frontend, http://localhost:5174
cd frontend
npm install
npm run dev
```

Mở **http://localhost:5174**. Frontend chuyển tiếp mọi request `/api` sang backend.

## Sử dụng

1. **Thư viện đề**: đăng nhập, tạo bộ sách, upload PDF đề và file đáp án (PDF hoặc ảnh), khai báo khoảng trang của từng
   đề (có công cụ xem trang và tạo bảng nhanh), rồi bấm *Bắt đầu import*.
2. Theo dõi tiến độ trong bảng. Mỗi đề mất khoảng 4–6 phút. Gói Gemini miễn phí có giới hạn số lượt mỗi ngày; khi hết,
   các đề còn lại báo lỗi và giữ phần đã xong, ngày hôm sau bấm *Chạy lại tất cả đề lỗi*.
3. **Duyệt / sửa** từng đề, đối chiếu với ảnh trang gốc, rồi **Publish**.
4. **Luyện đề**: học viên bấm *Đăng ký* ở màn hình đăng nhập để tạo tài khoản, rồi chọn Full Reading hoặc một Part
   và các đề muốn trộn (không chọn = tất cả), hoặc *Ôn theo đề* để làm đúng một đề trong sách. Bài làm
   được đặt tên theo các đề đã chọn.
5. **Học viên** (menu của quản trị viên): xem nhật ký học tập của từng người, khóa tài khoản khi cần (học viên bị
   đăng xuất ngay và không đăng nhập lại được cho tới khi mở khóa).

Script mẫu cho bộ Hackers 3 (đã khai báo sẵn khoảng trang của 10 đề): `scripts/import-hackers3.sh`.

## Triển khai lên Render (CI/CD)

```mermaid
flowchart LR
    Dev["git push"] --> GH["GitHub Actions<br/>test · lint · build · Docker"]
    GH -- "checks xanh trên main" --> R["Render<br/>build Dockerfile, deploy"]
    Local["Máy local<br/>import + duyệt đề"] -- "scripts/sync-db-to-render.sh" --> DB[("Render Postgres")]
    R --- DB
```

- **CI** (`.github/workflows/ci.yml`): mỗi lần push hoặc mở pull request, GitHub Actions chạy unit test backend,
  lint và build frontend, rồi build thử Docker image.
- **CD** (`render.yaml`, `autoDeployTrigger: checksPass`): Render chỉ deploy một commit trên `main` khi mọi check
  của nó đã xanh. Frontend và backend chạy chung một container (Spring Boot phục vụ bản build React).

### Thiết lập lần đầu

1. Đăng nhập [Render](https://dashboard.render.com) bằng GitHub → **New → Blueprint** → chọn repo này. Render đọc
   `render.yaml` và tạo database `toeic-db` cùng web service `toeic-practice` (vùng Singapore, gói Free).
2. Khi được hỏi, nhập `GEMINI_API_KEY`, `ADMIN_USERNAME`, `ADMIN_PASSWORD`, `LEARNER_USERNAME`, `LEARNER_PASSWORD`
   (sau này sửa ở tab *Environment*).
   Nếu bạn tạo web service thủ công thay vì qua Blueprint, chỉ cần thêm biến `DATABASE_URL` = *Internal Database URL*
   của database; tên đăng nhập và mật khẩu được lấy từ chuỗi đó. Đặt thêm `APP_AUTH_SECURE_COOKIE=true`.
3. Chờ lần deploy đầu tiên xong (Flyway tạo bảng), rồi đưa ngân hàng câu hỏi từ máy local lên:
   ```bash
   RENDER_DATABASE_URL='<External Database URL của toeic-db>' scripts/sync-db-to-render.sh
   ```
   Script **thay toàn bộ** dữ liệu trên Render bằng dữ liệu local trong một transaction, sau khi hỏi xác nhận.

### Giới hạn của gói Free

- Service ngủ sau 15 phút không có truy cập; lần mở đầu tiên mất khoảng 1 phút. Khi ngủ, phiên đăng nhập bị xóa.
- Ổ đĩa là tạm thời: file PDF upload mất sau mỗi lần deploy, nên *Xem trang gốc* chỉ dùng được ở bản local. Vì vậy hãy
  **import và duyệt đề ở máy local**, rồi chạy script đồng bộ.
- RAM 512 MB không đủ để mở các file sách lớn; database Free hết hạn sau 30 ngày (Render gửi email nhắc trước).
- Có link thôi chưa đủ: phải đăng nhập mới thấy đề. Nhưng ai có link cũng **tự đăng ký** được (tối đa 20 tài khoản
  mới mỗi giờ), nên chỉ chia sẻ link cho người cùng học và khóa tài khoản lạ trong trang *Học viên*.
- Script đồng bộ thay **toàn bộ** dữ liệu trên Render, kể cả tài khoản học viên và lịch sử làm bài của họ. Khi đã có
  học viên dùng bản trên Render, xem số `learners` script in ra trước khi xác nhận.

## Phát triển

```bash
cd backend && ./mvnw test                # unit test (không cần database)
cd frontend && npm run build             # kiểm tra kiểu + build
cd frontend && npm run lint              # oxlint
```

Thay đổi schema: thêm migration mới `backend/src/main/resources/db/migration/V<n>__mo_ta.sql`.

### Cấu trúc thư mục

```
backend/               Spring Boot API
  src/main/java/com/toeicpractice/
    auth/              đăng nhập, đăng ký học viên, băm mật khẩu, phân quyền API
    domain/ repo/      entity JPA và repository
    importing/         import đề, thư viện, duyệt/sửa, báo lỗi
    exam/              sinh đề, làm bài, chấm điểm
    explain/           viết giải thích đáp án hàng loạt, lưu vào database
    llm/ gemini/ claude/   lớp gọi AI
    pdf/               lưu file, cắt trang, render ảnh trang
    web/               REST controller
  src/main/resources/db/migration/   Flyway
frontend/              React + Vite
  src/pages/           Luyện đề, Làm bài, Thư viện, Duyệt/sửa đề
  src/components/      form câu hỏi, báo lỗi, đăng nhập, đoạn văn Markdown
docs/                  tài liệu kiến trúc
scripts/               script import mẫu, đồng bộ database lên Render
.github/workflows/     CI (GitHub Actions)
Dockerfile, docker/    image chạy trên Render (frontend + backend)
render.yaml            cấu hình Render (Blueprint)
.claude/               cấu hình và skill cho Claude Code
```

### Làm việc với Claude Code

Repo có sẵn `CLAUDE.md` (hướng dẫn cho Claude Code) và ba skill trong `.claude/skills/`:

| Skill | Dùng khi |
|---|---|
| `toeic-import-book` | Import sách mới, chạy lại đề lỗi, kiểm tra chất lượng đề sau import (kèm script `check_import.py` đối chiếu đáp án) |
| `toeic-dev-run` | Khởi động hoặc khởi động lại database, backend, frontend và kiểm tra hoạt động |
| `toeic-ship` | Chạy test và build, kiểm tra không lọt bí mật hay file sách, commit và push |

## Lưu ý về bản quyền

Sách và audio luyện thi (Hackers, YBM, …) là tài liệu có bản quyền. Chúng **không** nằm trong repo này (đã được
`.gitignore`) và chỉ nên dùng cho mục đích học tập cá nhân. Đừng triển khai công khai ứng dụng kèm dữ liệu đã import.

---

© 2026 · Created by Đình
