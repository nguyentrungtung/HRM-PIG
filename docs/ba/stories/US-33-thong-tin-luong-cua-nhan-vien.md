---
id: US-33
title: Thông tin lương của nhân viên
status: draft               # draft | ready | in-progress | done
epic: E7
use_case: UC-20
priority: Must              # MoSCoW
estimate:
rules: [BR-03, BR-28]
updated: 2026-12-08
---
# US-33 Thông tin lương của nhân viên

**As a** HR công ty **I want** khai báo lương cơ bản, lương đóng bảo hiểm, phụ cấp, số người phụ thuộc, tài khoản nhận lương theo ngày hiệu lực **so that** kỳ lương có đủ đầu vào.

## Acceptance criteria
- AC1 — Given X có lương cơ bản 10.000.000 từ 01/01 và 12.000.000 từ 01/04 When lập kỳ lương tháng 4 Then dùng 12.000.000
- AC2 — Given tôi là Quản lý không có quyền xem dữ liệu nhạy cảm When tôi mở tab Lương của nhân viên Then không thấy số liệu (negative)

## Business rules
BR-03, BR-28

## UI & Screen Specification
### Wireframe / Layout
```
[Hồ sơ > Lương]  [+ Thay đổi lương]
| Hiệu lực từ | Lương cơ bản | Lương đóng BH | Phụ cấp | Người phụ thuộc |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Dữ liệu nhạy cảm (BR-03); lịch sử theo ngày hiệu lực.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
