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
