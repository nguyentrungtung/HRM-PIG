---
id: ADR-0003
title: Tách dữ liệu theo công ty: cột tập đoàn/công ty + lọc bắt buộc + Row-Level Security
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0003: Tách dữ liệu theo công ty: cột tập đoàn/công ty + lọc bắt buộc + Row-Level Security

## Context
BR-01: dữ liệu thuộc đúng một công ty, người dùng chỉ thấy phạm vi được gán; báo cáo hợp nhất toàn tập đoàn (FR-31); sau này có thể
mở SaaS cho nhiều tập đoàn (PROJECT non-goals). Lọt dữ liệu giữa công ty là rủi ro số 1 (BRIEF › Rủi ro). SOLUTION §0 câu 4.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **Chung DB + schema, cột `group_id` + `company_id`, lọc ở tầng truy cập dữ liệu + PostgreSQL RLS** | Báo cáo hợp nhất 1 truy vấn; migration một lần; RLS chặn cả khi code quên lọc | Mọi truy vấn phải mang ngữ cảnh; cần test chống lọt | Thấp |
| Schema riêng mỗi công ty | Cách ly mạnh | Báo cáo hợp nhất phải UNION nhiều schema; migration nhân N | Trung bình |
| DB riêng mỗi công ty | Cách ly mạnh nhất | Vận hành N DB trên on-prem; báo cáo hợp nhất khó | Cao |

## Decision
Mọi bảng nghiệp vụ có `group_id` (tập đoàn) và `company_id`. Ứng dụng đặt ngữ cảnh người dùng (tập đoàn, danh sách công ty và đơn vị
được phép) cho mỗi request; repository luôn lọc theo ngữ cảnh (Hibernate filter bật mặc định). Mỗi transaction đặt
`SET LOCAL app.group_id` / `app.company_ids`; bảng nghiệp vụ bật **Row-Level Security** với policy so cột với các biến đó, làm lớp chặn
thứ hai. Phạm vi đơn vị (BR-02) lọc ở tầng ứng dụng theo cây đơn vị (đường dẫn vật chất hoá `unit_path`).

## Consequences
- Tích cực: báo cáo hợp nhất đơn giản; mở SaaS = thêm tập đoàn mới, không đổi cấu trúc.
- Tiêu cực: user DB của ứng dụng không được là owner/bypass RLS; job nền phải đặt ngữ cảnh rõ ràng (vai trò hệ thống có ghi log).
- Việc tiếp theo: kit-appsec viết test chống lọt dữ liệu giữa công ty; kit-datamodel chuẩn hoá policy RLS trong migration.

## Enforcement
Test tích hợp (Testcontainers) "người công ty A không đọc/ghi được dữ liệu công ty B" cho mọi repository; kiểm migration: bảng có `company_id` phải có policy RLS.
