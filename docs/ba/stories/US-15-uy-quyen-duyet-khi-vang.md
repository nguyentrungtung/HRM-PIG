---
id: US-15
title: Uỷ quyền duyệt khi vắng
status: draft               # draft | ready | in-progress | done
epic: E3
use_case: UC-09
priority: Should              # MoSCoW
estimate:
rules: [BR-12]
updated: 2026-12-08
---
# US-15 Uỷ quyền duyệt khi vắng

**As a** Người duyệt **I want** uỷ quyền duyệt cho một đồng nghiệp trong thời gian vắng **so that** đơn không bị treo khi tôi nghỉ.

## Acceptance criteria
- AC1 — Given tôi uỷ quyền cho Y từ 10/03 đến 14/03 When ngày 11/03 một đơn tới lượt tôi Then đơn giao cho Y và Y nhận thông báo
- AC2 — Given Y đang nhận uỷ quyền từ tôi When Y uỷ quyền tiếp cho Z Then hệ thống từ chối uỷ quyền chuỗi (negative)

## Business rules
BR-12

## UI & Screen Specification
### Wireframe / Layout
```
[Uỷ quyền duyệt]  Người nhận [chọn]  Từ [__] Đến [__]  [Lưu]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Uỷ quyền: người uỷ quyền, người nhận (cùng công ty), từ ngày, đến ngày.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
