---
id: US-05
title: Nhân viên xem hồ sơ của mình
status: draft               # draft | ready | in-progress | done
epic: E1
use_case: UC-02
priority: Must              # MoSCoW
estimate:
rules: [BR-21, BR-01]
updated: 2026-12-08
---
# US-05 Nhân viên xem hồ sơ của mình

**As a** Nhân viên **I want** xem hồ sơ, hợp đồng, quá trình công tác của chính mình **so that** tự kiểm tra thông tin mà không cần hỏi HR.

## Acceptance criteria
- AC1 — Given tôi là nhân viên đã đăng nhập When tôi mở "Hồ sơ của tôi" Then tôi thấy hồ sơ của mình ở chế độ chỉ xem
- AC2 — Given tôi là nhân viên When tôi mở đường dẫn hồ sơ của người khác Then hệ thống trả "Không có quyền" (negative)

## Business rules
BR-21, BR-01

## UI & Screen Specification
### Wireframe / Layout
```
[Hồ sơ của tôi]  (chỉ xem)  "Thông tin sai? Liên hệ HR"
Tabs: Thông tin | Hợp đồng | Quá trình công tác | Quỹ phép
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Chỉ đọc. Trường nhạy cảm của chính mình hiển thị đầy đủ.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
