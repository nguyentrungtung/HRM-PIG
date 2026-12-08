---
id: US-41
title: Phòng họp cần duyệt
status: draft               # draft | ready | in-progress | done
epic: E9
use_case: UC-24
priority: Should              # MoSCoW
estimate:
rules: [BR-33, BR-10, BR-11]
updated: 2026-12-08
---
# US-41 Phòng họp cần duyệt

**As a** Người quản lý phòng **I want** duyệt lượt đặt các phòng đặc biệt **so that** phòng quan trọng được dùng đúng mục đích.

## Acceptance criteria
- AC1 — Given phòng "VIP" có cờ cần duyệt When nhân viên đặt 14:00–15:00 Then lượt đặt ở Chờ duyệt, giữ chỗ, và người duyệt nhận thông báo
- AC2 — Given lượt đặt đang chờ duyệt giữ 14:00–15:00 When người khác đặt 14:30–15:30 Then bị từ chối vì trùng (negative)
- AC3 — Given người duyệt từ chối When xử lý Then khung giờ được giải phóng và người đặt nhận lý do

## Business rules
BR-33, BR-10, BR-11

## UI & Screen Specification
### Wireframe / Layout
```
[Chờ tôi duyệt] có lượt đặt phòng giống đơn từ
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Dùng luồng duyệt của M1 (loại đơn hệ thống "Đặt phòng").

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
