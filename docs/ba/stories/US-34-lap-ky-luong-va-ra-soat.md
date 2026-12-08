---
id: US-34
title: Lập kỳ lương và rà soát
status: draft               # draft | ready | in-progress | done
epic: E7
use_case: UC-20
priority: Must              # MoSCoW
estimate:
rules: [BR-26, BR-27, BR-28, BR-29]
updated: 2026-12-08
---
# US-34 Lập kỳ lương và rà soát

**As a** HR công ty **I want** lập kỳ lương tháng từ bảng công đã chốt, nhập thưởng/khấu trừ khác và tính lại **so that** có bảng lương đúng trước khi trình duyệt.

## Acceptance criteria
- AC1 — Given bảng công tháng 3 đã chốt When tôi lập kỳ lương tháng 3 Then mọi nhân viên của công ty có dòng lương tính theo bảng công thức hiện hành
- AC2 — Given bảng công tháng 4 chưa chốt When tôi lập kỳ lương tháng 4 Then hệ thống báo phải chốt bảng công trước (negative)
- AC3 — Given tôi nhập thưởng 1.000.000 cho X When bấm Tính lại Then thu nhập chịu thuế và thuế TNCN của X được tính lại

## Business rules
BR-26, BR-27, BR-28, BR-29

## UI & Screen Specification
### Wireframe / Layout
```
[Kỳ lương 03/2027] Trạng thái: Nháp  [Tính lại] [Nhập thưởng/khấu trừ (Excel)] [Trình duyệt]
| Mã | Họ tên | Công | Gross | BH | Thuế | Thực lĩnh |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Kỳ lương: công ty, tháng, trạng thái, phiên bản công thức, bảng BH/thuế dùng.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
