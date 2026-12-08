---
id: US-48
title: Bảng tổng quan HR
status: draft               # draft | ready | in-progress | done
epic: E11
use_case: UC-29
priority: Should              # MoSCoW
estimate:
rules: [BR-38]
updated: 2026-12-08
---
# US-48 Bảng tổng quan HR

**As a** HR / Lãnh đạo / Quản lý **I want** xem nhanh các chỉ số nhân sự trong phạm vi quyền **so that** nắm tình hình và việc cần xử lý.

## Acceptance criteria
- AC1 — Given tôi là HR công ty A When mở Tổng quan Then thấy tổng nhân sự, vào/nghỉ tháng, cơ cấu, HĐ và giấy tờ sắp hết hạn, sinh nhật tháng, đơn chờ duyệt của công ty A
- AC2 — Given tôi là Quản lý phòng Kinh doanh When mở Tổng quan Then chỉ số chỉ tính trên phòng Kinh doanh (negative)

## Business rules
BR-38

## UI & Screen Specification
### Wireframe / Layout
```
[Tổng quan]  [Tổng NS] [Vào tháng] [Nghỉ tháng] [Tỉ lệ nghỉ]
[Biểu đồ cơ cấu] [HĐ sắp hết hạn] [Sinh nhật tháng] [Đơn chờ duyệt]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Bấm chỉ số → danh sách chi tiết.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
