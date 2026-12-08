---
id: ADR-0008
title: Khoá chính UUIDv7
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0008: Khoá chính UUIDv7

## Context
Dữ liệu nhiều công ty trong một DB (ADR-0003), có thể gộp/tách tập đoàn khi mở SaaS; ID xuất hiện trong URL và API; nhập hàng loạt từ Excel.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **UUIDv7 làm khoá chính (`uuid`), sinh ở ứng dụng** | Không đoán được, không lộ số lượng; gộp dữ liệu không đụng khoá; có thứ tự thời gian nên index B-tree tốt | 16 byte, dài hơn BIGINT | Thấp |
| BIGINT identity + `public_id` UUID | Khoá nhỏ | Hai định danh, dễ lộ khoá nội bộ | Thấp |
| UUIDv4 | Phổ biến | Ngẫu nhiên → phân mảnh index | Thấp |

## Decision
Mọi bảng dùng khoá chính `id uuid` theo **UUIDv7** sinh ở ứng dụng; mã nghiệp vụ dễ đọc (mã nhân viên, số công văn, mã tài sản)
là cột riêng có ràng buộc duy nhất theo công ty.

## Consequences
- Tích cực: an toàn khi đưa ID ra URL; dễ gộp dữ liệu.
- Tiêu cực: debug bằng ID dài hơn — dùng mã nghiệp vụ khi tra cứu.

## Enforcement
Kiểm migration (review) + ArchUnit: entity dùng kiểu `UUID` cho `@Id`.
