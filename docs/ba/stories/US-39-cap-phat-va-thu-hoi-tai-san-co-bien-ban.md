---
id: US-39
title: Giao và thu hồi tài sản (người giữ, lịch sử)
status: draft               # draft | ready | in-progress | done
epic: E8
use_case: UC-23
priority: Must              # MoSCoW
estimate:
rules: [BR-31]
updated: 2026-12-13
---
# US-39 Giao và thu hồi tài sản (người giữ, lịch sử)

**As a** HR (hành chính) **I want** ghi tài sản đang do ai giữ hoặc đặt ở đâu và thu hồi khi cần **so that** biết ai đang giữ tài sản nào
và tra lại được lịch sử.

> 2026-12-13 (người dùng, TASK-059): luồng đơn giản — không biên bản, nhân viên không cần bấm xác nhận. Trước đây story này là
> "Cấp phát và thu hồi tài sản có biên bản".

## Acceptance criteria
- AC1 — Given laptop "LT-0001" Trong kho When tôi giao cho nhân viên X kèm ghi chú Then tài sản chuyển Đang dùng, người giữ là X và lịch sử có dòng giao (ngày, người thao tác)
- AC2 — Given "LT-0001" đang do X giữ When tôi giao cho Y mà chưa thu hồi Then hệ thống từ chối (negative)
- AC3 — Given tôi thu hồi "LT-0001" với tình trạng Hỏng When lưu Then tài sản chuyển Hỏng, không còn người giữ và lịch sử có dòng thu hồi
- AC4 — Given máy chiếu "MC-0002" không giao cho ai When tôi đặt vị trí "Phòng họp tầng 3" thuộc đơn vị Văn phòng Then tài sản Đang dùng tại vị trí đó
- AC5 — Given X đang giữ 2 tài sản When X mở "Tài sản của tôi" Then thấy đúng 2 tài sản đó, chỉ xem

## Business rules
BR-31

## UI & Screen Specification
### Wireframe / Layout
```
[Giao tài sản] Người giữ (nhân viên) [v]  hoặc  Vị trí: Đơn vị [v] + ghi chú ___   Ngày [__]  Ghi chú ___  [Lưu]
[Thu hồi] Tình trạng [Tốt / Hỏng / Mất]  Ngày [__]  Ghi chú ___  [Lưu]
[Lịch sử] | Ngày | Hành động | Người giữ / Vị trí | Tình trạng | Người thao tác | Ghi chú |
[Tài sản của tôi] | Mã | Tên | Ngày nhận |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu" và cập nhật danh sách tại chỗ.

## Data notes
Lịch sử tài sản: tài sản, hành động (giao / thu hồi / đổi trạng thái / thanh lý), người giữ hoặc vị trí, tình trạng, ngày, người thao tác,
ghi chú. Chỉ thêm, không sửa, không xoá.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
