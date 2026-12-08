---
id: US-13
title: Gửi đơn và theo dõi trạng thái
status: draft               # draft | ready | in-progress | done
epic: E3
use_case: UC-08
priority: Must              # MoSCoW
estimate:
rules: [BR-10, BR-11, BR-13, BR-17]
updated: 2026-12-08
---
# US-13 Gửi đơn và theo dõi trạng thái

**As a** Nhân viên **I want** gửi đơn và xem đơn đang ở bước nào **so that** không phải hỏi lại người duyệt.

## Acceptance criteria
- AC1 — Given tôi còn 8 ngày phép When tôi gửi đơn nghỉ phép năm 2 ngày Then đơn ở trạng thái "Chờ duyệt" và người duyệt bước 1 nhận thông báo
- AC2 — Given tôi còn 1 ngày phép When tôi gửi đơn nghỉ phép năm 2 ngày Then hệ thống không cho gửi và hiển thị "Còn 1 ngày phép" (negative)
- AC3 — Given kỳ công tháng 3 đã chốt When tôi gửi đơn có ngày trong tháng 3 Then hệ thống không cho gửi và báo liên hệ HR (negative)
- AC4 — Given đơn của tôi chưa duyệt xong When tôi bấm Huỷ Then đơn chuyển "Đã huỷ" và người duyệt không còn thấy đơn trong hộp chờ

## Business rules
BR-10, BR-11, BR-13, BR-17

## UI & Screen Specification
### Wireframe / Layout
```
[Đơn của tôi] [+ Tạo đơn]  lọc trạng thái
| Loại | Ngày | Trạng thái | Bước hiện tại | [Huỷ] |
[Chi tiết đơn] dòng thời gian: Gửi → Bước 1 (Đã duyệt) → Bước 2 (Đang chờ)
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Trạng thái đơn: Chờ duyệt → Đang duyệt → Đã duyệt / Từ chối / Đã huỷ (xem process.md).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
