# Architecture
<!-- Bản đồ ≤ 150 dòng. Chi tiết: docs/architecture/SOLUTION.md (kit-sa, TASK-004). ADR-0001…0025 đã accepted, ADR-0026 proposed (.agent/memory/DECISIONS.md). -->

## Overview
Monorepo: `backend/` = một ứng dụng Spring Boot 4.2 / Java 21 dạng **modular monolith Spring Modulith** (17 module, ADR-0002, ADR-0022);
`frontend/` = React 19 + TypeScript + Vite + Ant Design 6 + Tailwind CSS 4 + Apache ECharts 6 (ADR-0009, ADR-0012, ADR-0017, ADR-0025). PostgreSQL 16 là nguồn sự thật, tách dữ liệu theo công ty bằng cột
+ RLS (ADR-0003); Redis cho phiên đăng nhập (ADR-0004), cache (ADR-0011), Redis Streams + ShedLock cho việc nền (ADR-0005), và Redis Pub/Sub cho thông báo realtime SSE (ADR-0024); Garage (S3) cho file (ADR-0006, ADR-0018).
Chạy bằng Docker Compose trên một máy chủ on-prem/VPS.

```mermaid
flowchart LR
  user([Trình duyệt]) --> web[frontend React]
  web -->|/api JSON, SSE, cookie phiên| api[backend Spring Modulith]
  api --> db[(PostgreSQL + RLS)]
  api --> redis[(Redis: phiên, cache, Streams, Pub/Sub)]
  api --> garage[(Garage: file)]
  api --> smtp[SMTP]
```

## Modules / components
Danh sách module, bảng sở hữu, phụ thuộc cho phép: `.agent/rules/project/modules.md` (luật). Trong mỗi module: phân lớp
controller → service → repository (entity, dto, mapper Java thuần trong `service/`) dưới `internal/`; module khác chỉ gọi `XxxFacade` + `dto/` + `event/` (`ADR-0010`, `ADR-0026`). Bố cục thư mục: `docs/architecture/project-structure.md`.

## Data
- Stores: PostgreSQL 16 (Flyway, `backend/src/main/resources/db/migration/`, `V<yyyyMMddHHmm>__<module>_<verb>_<detail>.sql`), Redis 7, Garage.
- Khoá UUIDv7 (ADR-0008); mọi bảng nghiệp vụ có `group_id`, `company_id` + RLS; tiền tố bảng theo module. Chi tiết: `docs/architecture/data-model.md`.
- Dữ liệu nhạy cảm (CCCD, lương, tài khoản ngân hàng, MST, số BHXH) mã hoá tầng ứng dụng; mọi lần xem ghi `audit_log` (BR-20).

## External integrations
| System | Purpose | Auth | Failure mode |
|---|---|---|---|
| SMTP | Email thông báo | tài khoản SMTP (biến môi trường) | job Redis Streams thử lại 5 lần → `jobs:dead` |
| File máy chấm công / Excel | Nhập dữ liệu | — | báo lỗi theo dòng |
| Ngân hàng | File chi lương (tải tay) | — | — |

## Cross-cutting
- Edge & security: chỉ HTTPS qua Traefik, ClamAV quét file, ASVS L2 (ADR-0014); SEC-01…SEC-20 trong docs/security/THREAT-MODEL.md;
  lưu vĩnh viễn + bút danh hoá (ADR-0015); mật mã theo ADR-0013.
- AuthN/AuthZ: phiên Spring Session trên Redis, cookie HttpOnly, CSRF; RBAC vai trò + phạm vi đơn vị (module identity).
- Errors: RFC 9457 problem+json · Async: outbox Spring Modulith + Redis Streams + SSE/Redis Pub/Sub (ADR-0024) · Time: UTC lưu, Asia/Ho_Chi_Minh hiển thị · i18n: vi (sẵn en, lazy-load).
- Config: biến môi trường trong `.env.example`; cấu hình nghiệp vụ theo công ty trong DB.
- Dữ liệu mẫu dev (TASK-050, TASK-082): mỗi module cài `shared.devseed.DevSeedStep` trong `internal/service` của mình, gắn `@DevSeedOnly`
  (chỉ khi `app.seed.demo=true` và cookie không Secure);
  `identity` `DevSeedRunner` chạy chúng theo `order()` trong một transaction, dưới quyền quản trị hệ thống, khi DB chưa có công ty.

## Architectural rules (enforce with tests where possible, e.g. ArchUnit / dependency-cruiser / import-linter)
- Module chỉ dùng package gốc (public API) của module khác, không chạm `internal/` hay bảng của module khác — `ModularityTest` (Spring Modulith).
- Controller → service → repository một chiều; controller không dùng repository/entity; `*Facade` là interface ở gốc module — `ArchitectureTest` (ArchUnit, ADR-0010). Không field injection, không System.out.
- Redis (cache, Streams, khoá) chỉ qua `shared/cache` + `shared/redis`; tên cache trong `CacheNames`, TTL/bật-tắt trong `app.cache.*`; key có công ty; không cache dữ liệu nhạy cảm — ArchUnit (ADR-0011).
- Mọi repository lọc theo công ty; test chống lọt dữ liệu bắt buộc (ADR-0003).
- Frontend: features chỉ import nhau qua `index.ts`; client API chỉ sinh từ `docs/api/openapi.yaml` — dependency-cruiser.
