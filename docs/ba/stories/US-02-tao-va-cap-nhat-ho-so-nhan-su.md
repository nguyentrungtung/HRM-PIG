---
id: US-02
title: Tạo và cập nhật hồ sơ nhân sự
status: draft               # draft | ready | in-progress | done
epic: E1
use_case: UC-02
priority: Must              # MoSCoW
estimate:
rules: [BR-03, BR-04, BR-07, BR-20]
updated: 2026-12-08
---
# US-02 Tạo và cập nhật hồ sơ nhân sự

**As a** HR công ty **I want** tạo và cập nhật hồ sơ nhân sự trong công ty mình **so that** có một nguồn thông tin nhân sự đúng và đủ.

## Acceptance criteria
- AC1 — Given tôi là HR công ty A When tôi lưu hồ sơ mới đủ trường bắt buộc Then hệ thống sinh mã nhân viên theo tiền tố công ty A và hiển thị hồ sơ
- AC2 — Given đã có nhân viên đang làm việc với CCCD 001090000001 When tôi tạo hồ sơ khác cùng CCCD Then hệ thống báo trùng CCCD và không lưu (negative)
- AC3 — Given tôi là Quản lý không có quyền xem dữ liệu nhạy cảm When tôi mở hồ sơ nhân viên đơn vị mình Then CCCD và số tài khoản hiển thị dạng che (negative)
- AC4 — Given tôi là HR có quyền xem dữ liệu nhạy cảm When tôi bấm hiện CCCD Then nhật ký ghi tôi, thời điểm, hồ sơ và trường CCCD

## Business rules
BR-03, BR-04, BR-07, BR-20

## UI & Screen Specification
### Wireframe / Layout
```
[Danh sách nhân sự: lọc Đơn vị | Trạng thái | Tìm tên/mã]  [+ Thêm]
| Mã | Họ tên | Đơn vị | Chức danh | Ngày vào |
[Hồ sơ] Tabs: Thông tin chung | Giấy tờ | Hợp đồng | Quá trình công tác | Trường tuỳ chỉnh
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Trường theo BR-07; email đúng định dạng; số điện thoại 10 số; ngày sinh < ngày vào làm; trường nhạy cảm theo BR-03.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
