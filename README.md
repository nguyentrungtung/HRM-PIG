# HRM-PIG
HRM

Hệ thống quản lý nhân sự (modular monolith Spring Boot 4.2 + React). Tài liệu: [docs/README.md](docs/README.md).

## Backend (`backend/`)
Yêu cầu: Java 21, Maven 3.9+.

```bash
cd backend
mvn -B test                # unit + ArchUnit + Spring Modulith
mvn spotless:apply         # định dạng (google-java-format)
mvn -B verify              # thêm test tích hợp *IntegrationTest (Testcontainers: cần Docker), Checkstyle, PMD, JaCoCo ≥ 70%
```
Hoặc qua kit: `.agent/scripts/kit-run test`, `.agent/scripts/kit-run lint`.
Lỗi API theo RFC 9457 (`code`, `correlationId`); bật/tắt cache bằng `APP_CACHE_ENABLED`, TTL từng cache ở `app.cache.specs`.
Biến cấu hình (PostgreSQL, Redis, cache): xem file mẫu biến môi trường ở gốc repo.

## Chạy cả hệ thống trên máy (Docker)
```bash
.agent/scripts/kit-run up      # postgres, redis, garage (S3), clamav, mailpit, swagger-ui, backend, frontend — chờ healthy
.agent/scripts/kit-run down
deploy/check-ports.sh          # SEC-16: dịch vụ dữ liệu không mở cổng ra ngoài
```
Web: http://127.0.0.1:8081 (trang trạng thái: `/he-thong`) · API: http://127.0.0.1:8080 · Mailpit: http://127.0.0.1:8025 · Swagger UI (chỉ đọc `docs/api/openapi.yaml`, chỉ dev): http://127.0.0.1:8082.
Lần đầu ClamAV tải chữ ký vài phút.
Đăng nhập lần đầu: đặt `ADMIN_EMAIL` + `ADMIN_INITIAL_PASSWORD` (10–128 ký tự) trong `compose/.env.dev` trước `kit-run up`; backend
tạo tài khoản quản trị khi chưa có tài khoản nào (dev chạy http nên `APP_COOKIE_SECURE=false`). Sai 5 lần liên tiếp → khoá 15 phút. Kiểu TypeScript của API sinh bằng `.agent/scripts/kit-run apigen` từ `docs/api/openapi.yaml`.
Hai user DB (TASK-013): Flyway chạy migration bằng `POSTGRES_USER` (chủ bảng), ứng dụng kết nối bằng `hrm_app` với mật khẩu
`APP_DB_PASSWORD` (không chứa dấu `'`; mỗi lần migrate Flyway đặt lại mật khẩu này) — vì không phải chủ bảng nên RLS luôn áp dụng. Dev có sẵn mật khẩu mặc định
(`compose/compose.dev.yaml`); staging/prod **bắt buộc** đặt `APP_DB_PASSWORD` trong file env (để trống thì backend không kết nối được).
Tài khoản quản trị đầu tiên là quản trị hệ thống: menu **Cơ cấu tổ chức** (`/to-chuc`) và **Công ty** (`/to-chuc/cong-ty`).
Vai trò và tài khoản (TASK-015): menu **Vai trò** (`/phan-quyen/vai-tro`) và **Tài khoản** (`/phan-quyen/tai-khoan`) cho quản trị hệ thống
và người có quyền "Người dùng & phân quyền". Mỗi công ty có sẵn 4 vai trò mẫu. Tạo tài khoản → email kích hoạt (link `/kich-hoat`, 72 giờ,
dùng một lần) gửi qua outbox sau commit: dev/staging vào Mailpit, prod qua Gmail SMTP (`SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`,
`SMTP_PASSWORD`, `SMTP_AUTH=true`, `SMTP_STARTTLS=true`, `SMTP_FROM`; xem `.env.example`). `APP_PUBLIC_URL` là địa chỉ web dùng trong link.
SMTP lỗi thì tài khoản vẫn được tạo; email được gửi lại mỗi 5 phút (`app.outbox.retry-interval`) và khi khởi động lại.
Hồ sơ nhân sự (TASK-017): menu **Nhân sự** (`/nhan-su`, quyền "Nhân sự · Xem") và **Hồ sơ của tôi** (`/ho-so-cua-toi`, mọi người).
CCCD, MST, số BHXH, STK được mã hoá AES-256-GCM bằng `APP_FIELD_ENC_KEY`; CCCD còn có chỉ mục HMAC bằng `APP_FIELD_HMAC_KEY` (mỗi khoá
= base64 của 32 byte ngẫu nhiên, ví dụ `openssl rand -base64 32`; hai khoá khác nhau). Thiếu khoá → backend không khởi động. Dev có
khoá mặc định chỉ dùng cho dev (`compose/compose.dev.yaml`); staging/prod **bắt buộc** đặt trong file env. **Mất khoá = không đọc lại
được dữ liệu nhạy cảm**: sao lưu hai khoá ở nơi tách khỏi bản sao lưu cơ sở dữ liệu (két mật khẩu của tổ chức), không đổi khoá khi đã có
dữ liệu (xoay khoá làm sau, cột đã có `key_version`). Mọi lần xem trường nhạy cảm và mọi lần sửa hồ sơ ghi vào `audit_log` (chỉ thêm).

### Dữ liệu mẫu dev (TASK-050)
Giống seeder của Laravel: khi backend khởi động với `APP_SEED_DEMO=true` (mặc định bật **chỉ ở dev**, `compose/compose.dev.yaml`) và
`APP_COOKIE_SECURE=false` (chặn thứ hai: nơi dùng cookie Secure — staging/prod — luôn từ chối, log ERROR), đã có quản trị hệ thống
đang hoạt động (`ADMIN_EMAIL`) và DB **chưa có công ty nào**, backend tạo một lần qua đúng các service (mã hoá, nhật ký, kiểm quyền như
nhập tay):
- 2 công ty: **PIG** (mã NV `PIG00001…`, cây 3 cấp Chi nhánh Hà Nội → Phòng Kinh doanh → Tổ Miền Bắc) và **FEED** (mã NV `FED…`);
  mỗi công ty 4 đơn vị, 4 vai trò mẫu, 20 hồ sơ nhân viên tiếng Việt có người phụ thuộc, học vấn.
- 8 tài khoản đang hoạt động, mật khẩu chung là `APP_SEED_PASSWORD` (10–128 ký tự, đặt trong `compose/.env.dev`; trống → không tạo tài
  khoản): `admin.pig@hrm.local` (Quản trị), `hr.pig@hrm.local` (HR), `quanly.pig@hrm.local` (Quản lý — Phòng Kinh doanh),
  `nhanvien.pig@hrm.local` (Nhân viên), và tương tự `*.feed@hrm.local` (Quản lý — Phòng Sản xuất). Mỗi tài khoản đã liên kết hồ sơ của mình.

Đã có công ty thì không seed nữa (khởi động lại không bị trùng). Muốn seed lại từ đầu: tự xoá volume DB dev rồi `kit-run up`. Lỗi giữa
chừng → không lưu gì, log ERROR, backend vẫn chạy. Staging/prod không bao giờ đặt `APP_SEED_DEMO=true`. Module mới thêm dữ liệu mẫu bằng
một bean `DevSeedStep` (`shared/devseed`) trong `internal/service` của chính nó, gắn `@DevSeedOnly`, kiểm request bằng
`DevSeedValidation.valid(...)` (service bỏ qua `@Valid` của controller).

## Frontend (`frontend/`)
Yêu cầu: Node 22+. React 19 + Vite + Ant Design 6 + Tailwind 4 (ADR-0009, ADR-0012, ADR-0017).
Kiểm tra trình duyệt + khả năng truy cập (axe, WCAG 2.1 AA): `cd frontend && npx playwright install chromium && npm run e2e`
(chỉ chạy ở máy, CI chưa chạy — TASK-012).

```bash
cd frontend
npm install
npm run dev                # http://localhost:5173, /api chuyển tới backend :8080
npm test                   # Vitest + Testing Library
npm run build              # tsc + vite build → dist/
```
Màu, chữ, bo góc chỉ sửa ở `src/shared/ui/tokens.ts`; Ant Design và class Tailwind cùng đổi theo. Chữ giao diện ở `src/shared/i18n/` (mặc định `vi`).
