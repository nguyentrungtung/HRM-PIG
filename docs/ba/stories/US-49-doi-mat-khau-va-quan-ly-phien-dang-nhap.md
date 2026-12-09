---
id: US-49
title: Đổi mật khẩu và quản lý phiên đăng nhập
status: draft               # draft | ready | in-progress | done
epic: E2
use_case: UC-30
priority: Must              # MoSCoW
estimate:
rules: [BR-39, BR-40]
updated: 2026-12-09
---
# US-49 Đổi mật khẩu và quản lý phiên đăng nhập

**As a** Người dùng **I want** tự đổi mật khẩu, xem và đăng xuất các phiên đang mở, được báo khi có đăng nhập lạ **so that** tài khoản an toàn khi chưa có MFA.

## Acceptance criteria
- AC1 — Given tôi đang đăng nhập trên 2 thiết bị When tôi đổi mật khẩu với mật khẩu hiện tại đúng và mật khẩu mới "Hoa-sen-2026" Then mật khẩu được đổi và phiên trên thiết bị kia bị đăng xuất
- AC2 — Given tôi đổi mật khẩu When mật khẩu mới là "12345678910" (nằm trong danh sách phổ biến) Then hệ thống từ chối và nêu lý do (negative)
- AC3 — Given tôi đăng nhập thành công từ trình duyệt chưa từng dùng When đăng nhập xong Then tôi nhận email cảnh báo có thời điểm, IP, trình duyệt
- AC4 — Given tôi có 3 phiên đang hoạt động When tôi chọn "Đăng xuất" một phiên Then phiên đó hết hiệu lực ngay ở lần gọi tiếp theo
- AC5 — Given quản trị chọn tài khoản X When bấm "Thu hồi mọi phiên" Then mọi phiên của X hết hiệu lực

## Business rules
BR-39, BR-40

## UI & Screen Specification
### Wireframe / Layout
```
[Tài khoản của tôi]  Đổi mật khẩu: hiện tại ___ mới ___ nhập lại ___ [Lưu]
[Phiên đang hoạt động]  Trình duyệt | IP | Lần cuối | [Đăng xuất]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Mật khẩu theo BR-39 (ADR-0014). Thiết bị nhận biết bằng cookie thiết bị dài hạn (giá trị ngẫu nhiên, lưu băm).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
