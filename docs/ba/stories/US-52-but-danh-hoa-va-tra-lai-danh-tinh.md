---
id: US-52
title: Bút danh hoá và tra lại danh tính
status: draft               # draft | ready | in-progress | done
epic: E2
use_case: UC-32
priority: Should              # MoSCoW
estimate:
rules: [BR-43]
updated: 2026-12-09
---
# US-52 Bút danh hoá và tra lại danh tính

**As a** Quản trị dữ liệu **I want** hồ sơ người nghỉ lâu được bút danh hoá nhưng vẫn tra lại được khi cần **so that** lưu vĩnh viễn mà giảm rủi ro lộ danh tính.

## Acceptance criteria
- AC1 — Given X nghỉ việc 01/03/2016 và công ty cấu hình 10 năm When job chạy sau 01/03/2026 Then họ tên, CCCD, ngày sinh, SĐT, email, địa chỉ, STK, MST, số BHXH của X được thay bằng mã PSN và số liệu công/lương vẫn giữ
- AC2 — Given tôi có vai trò Quản trị dữ liệu When nhập mã PSN của X và lý do "Toà án yêu cầu cung cấp" Then thấy danh tính X trong 5 phút và có bản ghi nhật ký kèm lý do
- AC3 — Given tôi là Quản trị hệ thống (không có vai trò Quản trị dữ liệu) When mở màn hình tra danh tính Then hệ thống từ chối (negative)
- AC4 — Given lượt chấm công của kỳ công đã chốt 13 tháng trước When job xoá dữ liệu vị trí chạy Then IP và toạ độ bị xoá, giờ chấm công giữ nguyên

## Business rules
BR-43

## UI & Screen Specification
### Wireframe / Layout
```
[Tra lại danh tính]  Mã PSN ____  Lý do ________  [Tra]  → thẻ danh tính (tự ẩn sau 5 phút)
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Thiết kế: ADR-0015, SEC-18. Không xuất file kết quả tra.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
