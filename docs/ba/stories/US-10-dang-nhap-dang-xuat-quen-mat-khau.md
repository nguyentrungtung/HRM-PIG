---
id: US-10
title: Đăng nhập, đăng xuất, quên mật khẩu
status: draft               # draft | ready | in-progress | done
epic: E2
use_case: UC-06
priority: Must              # MoSCoW
estimate:
rules: [BR-02]
updated: 2026-12-08
---
# US-10 Đăng nhập, đăng xuất, quên mật khẩu

**As a** Người dùng **I want** đăng nhập bằng email và mật khẩu, đặt lại khi quên **so that** dùng hệ thống an toàn.

## Acceptance criteria
- AC1 — Given tài khoản đã kích hoạt When tôi nhập đúng email và mật khẩu Then tôi vào trang chủ theo vai trò
- AC2 — Given tôi nhập sai mật khẩu When tôi bấm Đăng nhập Then hệ thống báo "Email hoặc mật khẩu không đúng" mà không cho biết email có tồn tại (negative)
- AC3 — Given tôi đã nhập sai 5 lần liên tiếp When tôi thử lần thứ 6 trong 15 phút Then hệ thống báo tài khoản tạm khoá (negative)

## Business rules
BR-02

## UI & Screen Specification
### Wireframe / Layout
```
[Đăng nhập]  Email ____  Mật khẩu ____  [Đăng nhập]  "Quên mật khẩu?"
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Mật khẩu theo BR-39 (10–128 ký tự, chặn mật khẩu phổ biến/đã lộ — ADR-0014).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
