---
id: US-14
title: Duyệt hoặc từ chối đơn
status: draft               # draft | ready | in-progress | done
epic: E3
use_case: UC-09
priority: Must              # MoSCoW
estimate:
rules: [BR-11, BR-13, BR-17]
updated: 2026-12-08
---
# US-14 Duyệt hoặc từ chối đơn

**As a** Người duyệt **I want** duyệt hoặc từ chối đơn đang chờ tôi **so that** nhân viên nhận kết quả trong vòng 1 ngày.

## Acceptance criteria
- AC1 — Given đơn nghỉ phép năm 2 ngày đang ở bước cuối giao cho tôi When tôi bấm Duyệt Then đơn "Đã duyệt", quỹ phép người gửi giảm 2 ngày và người gửi nhận thông báo
- AC2 — Given đơn đang chờ tôi When tôi bấm Từ chối mà không nhập lý do Then hệ thống không cho gửi (negative)
- AC3 — Given đơn không giao cho tôi When tôi gửi yêu cầu duyệt đơn đó Then hệ thống trả "Không có quyền" (negative)

## Business rules
BR-11, BR-13, BR-17

## UI & Screen Specification
### Wireframe / Layout
```
[Chờ tôi duyệt (5)]
| Người gửi | Loại | Ngày | Chờ từ | [Duyệt] [Từ chối] |
[Chi tiết] quỹ phép còn lại của người gửi; ô Lý do (bắt buộc khi từ chối)
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Hành động: duyệt / từ chối (lý do bắt buộc, ≤ 500 ký tự).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
