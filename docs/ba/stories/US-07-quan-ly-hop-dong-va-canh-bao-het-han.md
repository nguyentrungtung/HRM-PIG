---
id: US-07
title: Quản lý hợp đồng và cảnh báo hết hạn
status: draft               # draft | ready | in-progress | done
epic: E1
use_case: UC-04
priority: Must              # MoSCoW
estimate:
rules: [BR-06, BR-19]
updated: 2026-12-08
---
# US-07 Quản lý hợp đồng và cảnh báo hết hạn

**As a** HR công ty **I want** ghi hợp đồng và được cảnh báo trước khi hợp đồng hết hạn **so that** không để nhân viên làm việc khi hợp đồng đã hết hạn.

## Acceptance criteria
- AC1 — Given nhân viên X có hợp đồng xác định thời hạn hết hạn ngày 30/06 When tới ngày 31/05 Then hợp đồng có nhãn "Sắp hết hạn" và HR công ty nhận thông báo
- AC2 — Given X có hợp đồng hiệu lực tới 30/06 When tôi thêm hợp đồng bắt đầu 15/06 Then hệ thống từ chối vì chồng ngày (negative)
- AC3 — Given tôi chọn loại "xác định thời hạn" When tôi lưu mà không nhập ngày kết thúc Then báo lỗi tại trường ngày kết thúc (negative)

## Business rules
BR-06, BR-19

## UI & Screen Specification
### Wireframe / Layout
```
[Hợp đồng] [+ Thêm]
| Số HĐ | Loại | Từ | Đến | Trạng thái (Hiệu lực/Sắp hết hạn/Hết hạn/Chấm dứt) |
[Danh sách HĐ sắp hết hạn] lọc 30/60/90 ngày
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Hợp đồng: số (duy nhất trong công ty), loại, ngày bắt đầu, ngày kết thúc (bắt buộc với HĐ có thời hạn), file scan, ngày chấm dứt, lý do.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
