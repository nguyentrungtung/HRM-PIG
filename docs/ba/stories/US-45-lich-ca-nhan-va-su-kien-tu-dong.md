---
id: US-45
title: Lịch cá nhân và sự kiện tự động
status: draft               # draft | ready | in-progress | done
epic: E10
use_case: UC-27
priority: Must              # MoSCoW
estimate:
rules: [BR-36]
updated: 2026-12-08
---
# US-45 Lịch cá nhân và sự kiện tự động

**As a** Nhân viên **I want** ghi chú nhắc việc cá nhân và thấy ngày phép, ngày lễ, sinh nhật trên lịch **so that** quản lý lịch trình của mình ở một chỗ.

## Acceptance criteria
- AC1 — Given đơn nghỉ phép 10–11/03 của tôi đã duyệt When tôi mở lịch tháng 3 Then thấy "Nghỉ phép" ngày 10 và 11
- AC2 — Given tôi tạo nhắc việc cá nhân "Nộp báo cáo" 16:00 When đồng nghiệp xem lịch Then không thấy nhắc việc của tôi (negative)
- AC3 — Given hôm nay là sinh nhật đồng nghiệp A cùng công ty When tôi mở lịch Then thấy "Sinh nhật A" mà không thấy năm sinh

## Business rules
BR-36

## UI & Screen Specification
### Wireframe / Layout
```
[Lịch của tôi]  lớp hiển thị: [x] Công ty [x] Cá nhân [x] Phép [x] Lễ [x] Sinh nhật
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Sự kiện tự động sinh từ dữ liệu, không sửa trực tiếp.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
