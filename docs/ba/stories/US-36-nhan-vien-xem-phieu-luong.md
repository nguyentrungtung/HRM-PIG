---
id: US-36
title: Nhân viên xem phiếu lương
status: draft               # draft | ready | in-progress | done
epic: E7
use_case: UC-21
priority: Must              # MoSCoW
estimate:
rules: [BR-30]
updated: 2026-12-08
---
# US-36 Nhân viên xem phiếu lương

**As a** Nhân viên **I want** xem phiếu lương của mình trong ứng dụng **so that** hiểu rõ thu nhập và khấu trừ.

## Acceptance criteria
- AC1 — Given kỳ lương tháng 3 đã chốt When tôi mở Phiếu lương Then thấy chi tiết từng khoản, công, bảo hiểm, thuế, thực lĩnh tháng 3
- AC2 — Given kỳ lương tháng 4 chưa chốt When tôi mở Phiếu lương Then không thấy tháng 4 (negative)
- AC3 — Given kỳ lương chốt When hệ thống gửi email Then email chỉ báo đã có phiếu lương, không chứa số tiền (negative)

## Business rules
BR-30

## UI & Screen Specification
### Wireframe / Layout
```
[Phiếu lương] Kỳ [03/2027 v]  [Tải PDF]
| Khoản | Số tiền |
Thực lĩnh: ...
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Chỉ phiếu của chính mình.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
