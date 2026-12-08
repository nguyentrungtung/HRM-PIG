---
id: US-16
title: Nhắc đơn chờ duyệt quá hạn
status: draft               # draft | ready | in-progress | done
epic: E3
use_case: UC-09
priority: Should              # MoSCoW
estimate:
rules: [BR-19]
updated: 2026-12-08
---
# US-16 Nhắc đơn chờ duyệt quá hạn

**As a** Người duyệt **I want** được nhắc khi đơn chờ quá N giờ **so that** không để đơn quá 1 ngày.

## Acceptance criteria
- AC1 — Given công ty đặt N = 8 giờ When một đơn chờ ở bước của tôi quá 8 giờ Then tôi nhận nhắc qua email và trong ứng dụng
- AC2 — Given đơn đã được duyệt trước mốc 8 giờ When tới mốc 8 giờ Then không có nhắc nào được gửi (negative)

## Business rules
BR-19

## UI & Screen Specification
### Wireframe / Layout
```
(không có màn hình riêng) — cấu hình N trong [Cài đặt công ty > Đơn từ]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
N: số giờ, 1–72, mặc định 8.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
