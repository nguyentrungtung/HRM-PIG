---
id: US-17
title: Đăng và nhận thông báo nội bộ
status: draft               # draft | ready | in-progress | done
epic: E5
use_case: UC-10
priority: Must              # MoSCoW
estimate:
rules: [BR-19]
updated: 2026-12-08
---
# US-17 Đăng và nhận thông báo nội bộ

**As a** HR công ty **I want** đăng thông báo tới công ty hoặc đơn vị đã chọn **so that** thông tin tới đúng người, có dấu đã đọc.

## Acceptance criteria
- AC1 — Given tôi chọn người nhận là phòng Kinh doanh When tôi đăng thông báo Then mọi nhân viên phòng Kinh doanh thấy thông báo trong ứng dụng và nhận email
- AC2 — Given máy chủ email tạm lỗi When tôi đăng thông báo Then thông báo trong ứng dụng vẫn hiển thị và email được gửi lại tự động (negative)
- AC3 — Given tôi là nhân viên phòng Kế toán When phòng Kinh doanh nhận thông báo Then tôi không thấy thông báo đó (negative)

## Business rules
BR-19

## UI & Screen Specification
### Wireframe / Layout
```
[Soạn thông báo] Tiêu đề ____ Nội dung ____ Đính kèm [ ]  Người nhận [Công ty/Đơn vị v]  [Đăng]
[Chuông] (3) danh sách thông báo, [Đánh dấu đã đọc]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Thông báo: tiêu đề (≤ 200), nội dung, đính kèm, người nhận, thời điểm đăng; trạng thái đọc theo người.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
