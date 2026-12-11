---
id: US-09
title: Tạo tài khoản và gán vai trò
status: draft               # draft | ready | in-progress | done
epic: E2
use_case: UC-05
priority: Must              # MoSCoW
estimate:
rules: [BR-02, BR-04]
updated: 2026-12-08
---
# US-09 Tạo tài khoản và gán vai trò

**As a** Quản trị hệ thống **I want** tạo tài khoản cho nhân viên và gán một vai trò ở công ty đang làm việc (kèm đơn vị nếu vai trò phạm vi đơn vị) **so that** nhân viên vào được hệ thống với đúng quyền.

## Acceptance criteria
- AC1 — Given nhân viên X có email hợp lệ When tôi tạo tài khoản và gán vai trò "Nhân viên" Then X nhận email kích hoạt để tự đặt mật khẩu
- AC2 — Given tôi khoá tài khoản của X When X đang đăng nhập gửi yêu cầu tiếp theo Then X bị đăng xuất (negative)
- AC3 — Given email đã dùng cho tài khoản khác When tôi tạo tài khoản với email đó Then hệ thống báo trùng email (negative)

## Business rules
BR-02, BR-04

## UI & Screen Specification
### Wireframe / Layout
```
[Tài khoản của công ty đang làm việc] [+ Tạo tài khoản]
| Email | Trạng thái | Vai trò ở công ty này | [Đổi vai trò] [Gỡ khỏi công ty] [Khoá] |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Tài khoản: email (duy nhất), liên kết nhân viên, trạng thái (chờ kích hoạt / hoạt động / khoá), tối đa một vai trò ở mỗi công ty (BR-02, TASK-057).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
