---
id: US-25
title: Nhắc giấy tờ sắp hết hạn
status: draft               # draft | ready | in-progress | done
epic: E6
use_case: UC-16
priority: Must              # MoSCoW
estimate:
rules: [BR-22, BR-19]
updated: 2026-12-08
---
# US-25 Nhắc giấy tờ sắp hết hạn

**As a** HR công ty **I want** được nhắc khi giấy tờ của nhân viên sắp hết hạn **so that** kịp yêu cầu nhân viên bổ sung.

## Acceptance criteria
- AC1 — Given chứng chỉ của X hết hạn 30/06 When tới ngày 31/05 Then giấy tờ có nhãn "Sắp hết hạn" và HR công ty nhận thông báo
- AC2 — Given giấy tờ không có ngày hết hạn When hệ thống quét hằng ngày Then không có nhắc nào (negative)

## Business rules
BR-22, BR-19

## UI & Screen Specification
### Wireframe / Layout
```
[Giấy tờ sắp hết hạn] lọc 30/60/90 ngày
| Nhân viên | Loại | Hết hạn | Còn (ngày) |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Quét hằng ngày.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
