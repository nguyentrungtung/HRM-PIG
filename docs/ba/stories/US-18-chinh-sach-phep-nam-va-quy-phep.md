---
id: US-18
title: Chính sách phép năm và quỹ phép
status: draft               # draft | ready | in-progress | done
epic: E4
use_case: UC-11
priority: Must              # MoSCoW
estimate:
rules: [BR-13]
updated: 2026-12-08
---
# US-18 Chính sách phép năm và quỹ phép

**As a** HR công ty **I want** cấu hình chính sách phép và xem quỹ phép từng nhân viên **so that** số phép được tính đúng, đúng luật.

## Acceptance criteria
- AC1 — Given chính sách mặc định 12 ngày, +1 ngày mỗi 5 năm When nhân viên có thâm niên 6 năm Then quỹ phép năm là 13 ngày, cộng dồn theo tháng
- AC2 — Given hạn dùng phép tồn là 31/03 When sang ngày 01/04 Then phép tồn năm trước của mọi nhân viên về 0
- AC3 — Given tôi điều chỉnh quỹ phép thủ công When tôi lưu mà không nhập lý do Then hệ thống không cho lưu (negative)

## Business rules
BR-13

## UI & Screen Specification
### Wireframe / Layout
```
[Chính sách phép] Số ngày/năm [12] Thâm niên +[1] ngày mỗi [5] năm  Cộng dồn [x] Hạn phép tồn [31/03]
[Quỹ phép] | Nhân viên | Được hưởng | Tồn năm trước | Đã dùng | Còn lại |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Đơn vị phép: 0,5 ngày.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
