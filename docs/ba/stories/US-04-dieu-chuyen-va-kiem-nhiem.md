---
id: US-04
title: Điều chuyển và kiêm nhiệm
status: draft               # draft | ready | in-progress | done
epic: E1
use_case: UC-02
priority: Must              # MoSCoW
estimate:
rules: [BR-05]
updated: 2026-12-08
---
# US-04 Điều chuyển và kiêm nhiệm

**As a** HR công ty **I want** điều chuyển nhân viên và gán kiêm nhiệm có ngày hiệu lực **so that** biết nhân viên thuộc đâu tại mọi thời điểm.

## Acceptance criteria
- AC1 — Given nhân viên X thuộc phòng Kế toán When tôi điều chuyển X sang phòng Kinh doanh hiệu lực 01/02 Then từ 01/02 X thuộc Kinh doanh và quá trình công tác vẫn giữ dòng Kế toán
- AC2 — Given X thuộc công ty A When tôi gán kiêm nhiệm cho X ở một đơn vị của công ty B Then hệ thống từ chối vì kiêm nhiệm chỉ trong cùng công ty (negative)

## Business rules
BR-05

## UI & Screen Specification
### Wireframe / Layout
```
[Quá trình công tác]  [Điều chuyển] [Kiêm nhiệm]
| Từ ngày | Đến ngày | Công ty | Đơn vị | Chức danh | Loại (chính/kiêm nhiệm) |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Bản ghi công tác: từ ngày (bắt buộc), đến ngày, công ty, đơn vị, chức danh, loại.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
