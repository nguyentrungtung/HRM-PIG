---
id: US-39
title: Cấp phát và thu hồi tài sản có biên bản
status: draft               # draft | ready | in-progress | done
epic: E8
use_case: UC-23
priority: Must              # MoSCoW
estimate:
rules: [BR-31]
updated: 2026-12-08
---
# US-39 Cấp phát và thu hồi tài sản có biên bản

**As a** HR (hành chính) **I want** cấp phát, thu hồi tài sản cho nhân viên có biên bản và xác nhận **so that** biết ai đang giữ tài sản nào.

## Acceptance criteria
- AC1 — Given laptop "LT-001" Trong kho When tôi cấp phát cho X Then có biên bản cấp phát, tài sản Đang cấp phát, X nhận yêu cầu xác nhận
- AC2 — Given X bấm xác nhận đã nhận When tôi xem biên bản Then biên bản ghi X đã xác nhận và thời điểm
- AC3 — Given "LT-001" đang cấp cho X When tôi cấp phát cho Y Then hệ thống từ chối (negative)
- AC4 — Given tôi thu hồi "LT-001" với tình trạng Hỏng When lưu Then tài sản chuyển Hỏng và có biên bản thu hồi

## Business rules
BR-31

## UI & Screen Specification
### Wireframe / Layout
```
[Cấp phát] Tài sản [v] Nhân viên [v] Tình trạng [v] Ghi chú ___ [Tạo biên bản]
[Tài sản của tôi] | Mã | Tên | Ngày nhận | [Xác nhận đã nhận] |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Biên bản: loại (cấp phát/thu hồi), tài sản, nhân viên, người giao, ngày, tình trạng, xác nhận của nhân viên.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
