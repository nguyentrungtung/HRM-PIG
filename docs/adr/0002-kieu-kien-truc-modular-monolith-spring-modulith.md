---
id: ADR-0002
title: Kiểu kiến trúc: modular monolith với Spring Modulith
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0002: Kiểu kiến trúc: modular monolith với Spring Modulith

## Context
HRM-PIG có nhiều miền nghiệp vụ (tổ chức, nhân sự, đơn từ, chấm công, lương, tài liệu, tài sản, lịch, công văn) nhưng đội nhỏ
(SOLUTION §0 câu 1, ASSUMPTION ≤ 10 người), một máy chủ Docker Compose (câu 3), tải ≤ 500 người dùng đồng thời (NFR-01). Cần ranh giới module
rõ để nhiều task chạy song song không giẫm chân nhau, nhưng vận hành phải đơn giản. Chấm điểm: `docs/architecture/options/architecture-style.md`.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| Layered MVC một khối | Đơn giản nhất | 15 miền trộn lẫn, lương/chấm công phụ thuộc chéo khó kiểm soát | Thấp |
| **Modular monolith (Spring Modulith)** | Một bản build, một DB; ranh giới module được `ApplicationModules.verify()` kiểm; tách service sau theo ranh giới đã chứng minh | Cần kỷ luật public API / internal | Thấp–trung bình |
| Microservices | Deploy/scale độc lập | Không đủ đội, không có nhu cầu scale độc lập, vận hành nặng cho on-prem | Cao |

## Decision
Backend là **một ứng dụng Spring Boot dạng modular monolith dùng Spring Modulith**: mỗi module một package gốc (public API: facade,
sự kiện, DTO) và `internal/` (api, application, domain, infrastructure). Giao tiếp giữa module qua facade hoặc sự kiện miền; danh sách
module và phụ thuộc cho phép ở `.agent/rules/project/modules.md`. Bên trong module có luật nghiệp vụ phức tạp (workflow, attendance, payroll)
dùng hexagonal: domain không import Spring.

## Consequences
- Tích cực: vận hành như một ứng dụng; refactor ranh giới rẻ; test module độc lập bằng `@ApplicationModuleTest`.
- Tiêu cực: scale theo cả khối (đủ cho NFR-01/02); một lỗi bộ nhớ ảnh hưởng mọi chức năng.
- Việc tiếp theo: task walking skeleton dựng khung module + `ModularityTest`.

## Enforcement
`ModularityTest` gọi `ApplicationModules.of(Application.class).verify()` + `ArchitectureTest` (ArchUnit) chạy trong `kit-run arch` và CI.
