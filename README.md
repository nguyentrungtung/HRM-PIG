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
.agent/scripts/kit-run up      # postgres, redis, garage (S3), clamav, mailpit, backend, frontend — chờ healthy
.agent/scripts/kit-run down
deploy/check-ports.sh          # SEC-16: dịch vụ dữ liệu không mở cổng ra ngoài
```
Web: http://127.0.0.1:8081 (trang trạng thái: `/he-thong`) · API: http://127.0.0.1:8080 · Mailpit: http://127.0.0.1:8025.
Lần đầu ClamAV tải chữ ký vài phút. Kiểu TypeScript của API sinh bằng `.agent/scripts/kit-run apigen` từ `docs/api/openapi.yaml`.

## Frontend (`frontend/`)
Yêu cầu: Node 22+. React 19 + Vite + Ant Design 6 + Tailwind 4 (ADR-0009, ADR-0012, ADR-0017).

```bash
cd frontend
npm install
npm run dev                # http://localhost:5173, /api chuyển tới backend :8080
npm test                   # Vitest + Testing Library
npm run build              # tsc + vite build → dist/
```
Màu, chữ, bo góc chỉ sửa ở `src/shared/ui/tokens.ts`; Ant Design và class Tailwind cùng đổi theo. Chữ giao diện ở `src/shared/i18n/` (mặc định `vi`).
