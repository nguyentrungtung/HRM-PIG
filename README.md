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
