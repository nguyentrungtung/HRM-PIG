---
id: US-40
title: Đặt phòng họp
status: draft               # draft | ready | in-progress | done
epic: E9
use_case: UC-24
priority: Must              # MoSCoW
estimate:
rules: [BR-33, BR-36]
updated: 2026-12-08
---
# US-40 Đặt phòng họp

**As a** Nhân viên **I want** đặt phòng họp theo khung giờ trống và mời người tham dự **so that** cuộc họp không bị trùng phòng.

## Acceptance criteria
- AC1 — Given phòng "Họp 1" trống 09:00–10:00 When tôi đặt 09:00–10:00 và mời A, B Then lượt đặt được xác nhận và A, B thấy sự kiện trên lịch
- AC2 — Given phòng "Họp 1" đã đặt 09:00–10:00 When tôi đặt 09:30–10:30 Then hệ thống từ chối và gợi ý 10:00–11:00 (negative)
- AC3 — Given tôi đặt 09:10–09:40 When lưu Then hệ thống yêu cầu theo bước 15 phút (negative)

## Business rules
BR-33, BR-36

## UI & Screen Specification
### Wireframe / Layout
```
[Phòng họp] Ngày [__]  | Phòng | 08:00 | 08:15 | ... | (ô đã đặt tô màu)
[Đặt phòng] Tiêu đề ___ Phòng [v] Từ [__] Đến [__] Mời [chọn người]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Phòng: tên, sức chứa, thiết bị, chi nhánh, cần duyệt (có/không), đang dùng.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
