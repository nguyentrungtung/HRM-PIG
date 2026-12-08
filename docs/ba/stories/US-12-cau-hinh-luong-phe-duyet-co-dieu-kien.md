---
id: US-12
title: Cấu hình luồng phê duyệt có điều kiện
status: draft               # draft | ready | in-progress | done
epic: E3
use_case: UC-07
priority: Must              # MoSCoW
estimate:
rules: [BR-10]
updated: 2026-12-08
---
# US-12 Cấu hình luồng phê duyệt có điều kiện

**As a** HR công ty **I want** đặt các bước duyệt, người duyệt và điều kiện cho từng loại đơn **so that** đơn đi đúng người duyệt mà không cần chuyển tay.

## Acceptance criteria
- AC1 — Given loại đơn "Nghỉ phép năm" có bước 1 = quản lý trực tiếp, bước 2 = trưởng đơn vị cấp trên với điều kiện số ngày > 3 When nhân viên gửi đơn 2 ngày Then đơn chỉ đi qua bước 1
- AC2 — Given cùng luồng When nhân viên gửi đơn 5 ngày Then đơn đi bước 1 rồi bước 2
- AC3 — Given nhân viên là chính trưởng đơn vị của bước 2 When gửi đơn 5 ngày Then bước 2 chuyển cho người duyệt của cấp kế, không giao cho chính người gửi (negative)
- AC4 — Given nhân viên không có quản lý trực tiếp When gửi đơn Then bước 1 giao cho HR công ty (negative)

## Business rules
BR-10

## UI & Screen Specification
### Wireframe / Layout
```
[Luồng phê duyệt]  Bước 1 [Quản lý trực tiếp v]  Điều kiện: (không)
Bước 2 [Trưởng đơn vị cấp trên v]  Điều kiện: [Số ngày] [>] [3]  [+ Thêm bước]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Bước: thứ tự, loại người duyệt (quản lý trực tiếp / trưởng đơn vị / trưởng đơn vị cấp trên / HR công ty / người cụ thể), điều kiện (trường, phép so sánh =, ≠, >, ≥, <, ≤, giá trị).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
