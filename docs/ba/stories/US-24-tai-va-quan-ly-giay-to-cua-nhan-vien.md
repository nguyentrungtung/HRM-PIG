---
id: US-24
title: Tải và quản lý giấy tờ của nhân viên
status: draft               # draft | ready | in-progress | done
epic: E6
use_case: UC-16
priority: Must              # MoSCoW
estimate:
rules: [BR-22, BR-23, BR-20]
updated: 2026-12-08
---
# US-24 Tải và quản lý giấy tờ của nhân viên

**As a** HR công ty **I want** tải giấy tờ, hợp đồng scan lên hồ sơ nhân viên theo loại **so that** mọi giấy tờ nhân viên có bản số hoá tra cứu được.

## Acceptance criteria
- AC1 — Given tôi là HR có quyền với hồ sơ X When tôi tải file PDF 3 MB loại "Bằng cấp" Then file hiện trong tab Giấy tờ của X, xem trước được trên web
- AC2 — Given tôi chọn file lớn hơn 200 MB When tôi tải lên Then hệ thống báo vượt 200 MB và không lưu (negative)
- AC3 — Given loại "CCCD scan" đánh dấu nhạy cảm và tôi là Quản lý không có quyền xem dữ liệu nhạy cảm When tôi mở tab Giấy tờ của nhân viên đơn vị mình Then không xem/tải được file CCCD (negative)

## Business rules
BR-22, BR-23, BR-20

## UI & Screen Specification
### Wireframe / Layout
```
[Hồ sơ > Giấy tờ]  [+ Tải lên]  lọc Loại
| Loại | Tên file | Ngày cấp | Hết hạn | Người tải | [Xem] [Tải] [Xoá] |
[Kéo thả file vào đây] Loại [v] Ngày cấp [__] Hết hạn [__]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Giấy tờ: nhân viên, loại (danh mục), file, ngày cấp, ngày hết hạn, ghi chú, người tải, thời điểm.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
