---
id: US-28
title: Danh bạ nội bộ
status: draft               # draft | ready | in-progress | done
epic: E6
use_case: UC-18
priority: Must              # MoSCoW
estimate:
rules: [BR-25]
updated: 2026-12-08
---
# US-28 Danh bạ nội bộ

**As a** Người dùng **I want** tìm thông tin liên hệ công việc của đồng nghiệp **so that** liên hệ nhanh không phải hỏi HR.

## Acceptance criteria
- AC1 — Given đồng nghiệp Nguyễn Văn A đang làm việc When tôi tìm "Văn A" Then thấy thẻ có chức danh, đơn vị, email và số điện thoại công việc
- AC2 — Given thẻ danh bạ của A When tôi xem Then không thấy CCCD, địa chỉ nhà hay lương (negative)
- AC3 — Given B đã nghỉ việc When tôi tìm B Then B không xuất hiện (negative)

## Business rules
BR-25

## UI & Screen Specification
### Wireframe / Layout
```
[Danh bạ]  Tìm ____  lọc Công ty | Đơn vị
[Ảnh] Họ tên — Chức danh — Đơn vị  ✉ email  ☎ SĐT công việc
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Chỉ trường của BR-25.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
