# Architecture
<!-- Bản đồ, không phải bách khoa (≤ 150 dòng). Inception (TASK-001) chỉ ghi điều ĐÃ chốt; phần còn lại do kit-sa quyết. -->

## Overview
Monorepo hai thành phần: `backend/` (Java Spring Boot, Maven) phục vụ REST API, `frontend/` (ReactJS) là web responsive.
PostgreSQL là kho dữ liệu chính; Redis dùng cho cache và làm hàng đợi khi cần xử lý bất đồng bộ (thông báo, email, nhập file, tính lương).
Đóng gói Docker, chạy on-prem hoặc cloud/VPS. Kiểu kiến trúc, ranh giới module và mô hình tách dữ liệu theo công ty: to be decided — kit-sa.

```mermaid
flowchart LR
  user([Người dùng - trình duyệt]) --> fe[frontend - React]
  fe --> api[backend - Spring Boot REST API]
  api --> db[(PostgreSQL)]
  api --> redis[(Redis - cache + queue)]
```

## Modules / components
| Module | Path | Responsibility | Depends on | Must NOT depend on |
|---|---|---|---|---|
| backend | `backend/` | REST API, nghiệp vụ, truy cập dữ liệu | PostgreSQL, Redis | frontend |
| frontend | `frontend/` | Giao diện web responsive, i18n (vi, sẵn en) | backend (qua OpenAPI `docs/api/openapi.yaml`) | truy cập DB trực tiếp |
Module nghiệp vụ bên trong backend: to be decided — kit-sa (`.agent/rules/project/modules.md`).

## Data
- Stores: PostgreSQL 16 (dữ liệu chính), Redis 7 (cache, hàng đợi) · Migrations: Flyway (stack spring) — quy ước đặt tên: to be decided — kit-sa / kit-datamodel
- Sensitive data & where it lives: CCCD, số tài khoản, lương, thông tin cá nhân nhân viên trong PostgreSQL — mã hoá trường nhạy cảm và nhật ký truy cập (Luật 91/2025); thiết kế: kit-appsec
- Tách dữ liệu theo công ty (dùng chung schema có cột công ty, schema riêng, hay DB riêng): to be decided — kit-sa / kit-datamodel

## External integrations
| System | Purpose | Auth | Failure mode |
|---|---|---|---|
| SMTP (email) | Gửi thông báo | to be decided — kit-sa | Gửi qua hàng đợi Redis, thử lại |
| File máy chấm công | Nhập dữ liệu chấm công | không (nhập file) | File sai định dạng bị từ chối, báo dòng lỗi |

## Cross-cutting
- AuthN/AuthZ: tài khoản riêng của hệ thống; RBAC vai trò tuỳ chỉnh + phạm vi theo đơn vị tổ chức (cơ chế phiên/token: to be decided — kit-sa / kit-appsec)
- Errors: to be decided — kit-api (RFC 9457) · Logging/observability: to be decided — kit-devops · Config: env vars listed in `.env.example`

## Architectural rules (enforce with tests where possible, e.g. ArchUnit / dependency-cruiser / import-linter)
- Frontend chỉ gọi backend qua API theo hợp đồng OpenAPI; không truy cập DB/Redis trực tiếp.
- Mọi truy vấn dữ liệu nghiệp vụ phải bị giới hạn theo công ty của người dùng (cơ chế cụ thể: kit-sa).
- Quy tắc tầng trong backend: `.agent/stack/java-maven/snippets/ArchitectureTest.java` (ArchUnit), áp dụng khi dựng khung backend.
