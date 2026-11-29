# Luyện TOEIC cùng Đình nè

Ứng dụng web luyện **TOEIC Reading** từ chính các cuốn sách đề bạn có. Bạn upload file PDF đề và đáp án, AI đọc
từng trang và chuyển thành ngân hàng câu hỏi. Sau khi bạn duyệt, ứng dụng **trộn câu hỏi giữa các đề và các bộ sách**
để tạo đề mới mỗi lần luyện.

## Tính năng

- **Import đề từ PDF bằng AI**: Gemini (gói miễn phí) hoặc Claude đọc Part 5, 6, 7 và bảng đáp án, kể cả sách scan.
  Mỗi đề vào trạng thái *chờ duyệt*, kèm cảnh báo khi thiếu câu, thiếu đáp án hoặc số câu lệch chuẩn 30/16/54.
- **Duyệt và sửa đề**: xem ảnh trang gốc cạnh dữ liệu đã trích; sửa đề bài, lựa chọn, đáp án, đoạn văn; tự thêm
  section hoặc câu hỏi; publish khi đã sẵn sàng.
- **Trộn đề thông minh**: Full Reading 100 câu / 75 phút theo đúng cấu trúc TOEIC, hoặc luyện riêng từng Part. Các
  đoạn văn luôn đi kèm đủ câu hỏi của nó; câu chưa làm được ưu tiên.
- **Làm bài và xem kết quả**: đồng hồ đếm ngược, lưới câu hỏi, điểm theo từng Part, xem lại trang gốc.
- **Giải thích bằng tiếng Việt** do AI tạo cho từng câu: dịch nghĩa, lý do đáp án đúng/sai, từ vựng.
- **Báo lỗi câu hỏi** ngay khi luyện (⚑), kèm lý do và bản sửa đề xuất; lỗi được đánh dấu và đếm theo từng Part trong
  màn hình sửa đề.
- **Phải đăng nhập mới luyện đề được**: một tài khoản luyện đề dùng chung cho người học (nội dung sách có bản quyền,
  nên không mở công khai); chỉ tài khoản quản trị được import, sửa và publish.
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
4. **Luyện đề**: chọn Full Reading hoặc một Part, chọn bộ sách, bắt đầu làm bài.

Script mẫu cho bộ Hackers 3 (đã khai báo sẵn khoảng trang của 10 đề): `scripts/import-hackers3.sh`.

## Triển khai lên Render (CI/CD)

```mermaid
flowchart LR
    Dev["git push"] --> GH["GitHub Actions<br/>test · lint · build · Docker"]
    GH -- "checks xanh trên main" --> R["Render<br/>build Dockerfile, deploy"]
    Local["Máy local<br/>import + duyệt đề"] -- "scripts/sync-db-to-render.sh" --> DB[("Render Postgres<br/>(chung với Portfolio, schema toeic)")]
    R --- DB
```

- **CI** (`.github/workflows/ci.yml`): mỗi lần push hoặc mở pull request, GitHub Actions chạy unit test backend,
  lint và build frontend, rồi build thử Docker image.
- **CD** (`render.yaml`, `autoDeployTrigger: checksPass`): Render chỉ deploy một commit trên `main` khi mọi check
  của nó đã xanh. Frontend và backend chạy chung một container (Spring Boot phục vụ bản build React).

### Thiết lập lần đầu

Ứng dụng **không có database riêng** trên Render: gói Free chỉ cho một Postgres, nên nó dùng chung database của
ứng dụng Portfolio và đặt toàn bộ bảng (kể cả lịch sử Flyway) trong schema **`toeic`** (`DB_SCHEMA=toeic`). Schema
`public` trong database đó thuộc về Portfolio, đừng đụng vào.

1. Đăng nhập [Render](https://dashboard.render.com) bằng GitHub → **New → Blueprint** → chọn repo này. Render đọc
   `render.yaml` và tạo web service `toeic-practice` (vùng Singapore, gói Free).
2. Khi được hỏi, nhập:
   - `DATABASE_URL` = *Internal Database URL* của Postgres dùng chung (tên đăng nhập và mật khẩu lấy từ chuỗi đó);
   - `GEMINI_API_KEY`, `ADMIN_USERNAME`, `ADMIN_PASSWORD`, `LEARNER_USERNAME`, `LEARNER_PASSWORD`.

   Sau này sửa ở tab *Environment*. `DB_SCHEMA=toeic` và `APP_AUTH_SECURE_COOKIE=true` đã có sẵn trong
   `render.yaml`; nếu tạo web service thủ công thì tự thêm hai biến này.
3. Chờ lần deploy đầu tiên xong (Flyway tạo bảng trong schema `toeic`), rồi đưa ngân hàng câu hỏi từ máy local lên:
   ```bash
   export PGPASSWORD='<mật khẩu postgres local>'
   RENDER_DATABASE_URL='<External Database URL>?sslmode=require' scripts/sync-db-to-render.sh
   ```
   Dùng *External* URL (host dạng `dpg-xxxx-a.singapore-postgres.render.com`); Internal URL chỉ chạy được bên trong
   Render và script sẽ báo lỗi. Script chỉ đụng tới schema `toeic` và **thay toàn bộ** dữ liệu ở đó bằng dữ liệu local
   trong một transaction, sau khi hỏi xác nhận. Vì vậy đề thi và báo lỗi người học tạo trên Render sẽ mất khi đồng
   bộ lại.

### Giới hạn của gói Free

- Service ngủ sau 15 phút không có truy cập; lần mở đầu tiên mất khoảng 1 phút. Khi ngủ, phiên đăng nhập bị xóa.
- Ổ đĩa là tạm thời: file PDF upload mất sau mỗi lần deploy, nên *Xem trang gốc* chỉ dùng được ở bản local. Vì vậy hãy
  **import và duyệt đề ở máy local**, rồi chạy script đồng bộ.
- RAM 512 MB không đủ để mở các file sách lớn; database Free hết hạn sau 30 ngày (Render gửi email nhắc trước) và
  khi đó cả Portfolio lẫn TOEIC đều mất dữ liệu. Dữ liệu TOEIC luôn tạo lại được bằng script đồng bộ.
- Có link thôi chưa đủ: phải đăng nhập (tài khoản luyện đề dùng chung hoặc quản trị) mới thấy đề. Nội dung sách có
  bản quyền, nên chỉ đưa tài khoản luyện đề cho người cùng học và đổi `LEARNER_PASSWORD` khi cần thu hồi.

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
    auth/              đăng nhập (quản trị, luyện đề), phân quyền API
    domain/ repo/      entity JPA và repository
    importing/         import đề, thư viện, duyệt/sửa, báo lỗi
    exam/              sinh đề, làm bài, chấm điểm, giải thích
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
