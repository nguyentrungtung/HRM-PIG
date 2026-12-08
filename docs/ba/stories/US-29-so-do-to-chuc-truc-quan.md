---
id: US-29
title: Sơ đồ tổ chức trực quan
status: draft               # draft | ready | in-progress | done
epic: E6
use_case: UC-18
priority: Should              # MoSCoW
estimate:
rules: [BR-25]
updated: 2026-12-08
---
# US-29 Sơ đồ tổ chức trực quan

**As a** Người dùng **I want** xem sơ đồ tổ chức dạng cây với trưởng đơn vị **so that** hiểu ai quản lý ai.

## Acceptance criteria
- AC1 — Given cây tổ chức đã dựng When tôi mở Sơ đồ tổ chức Then thấy các đơn vị dạng cây, mỗi nút có tên đơn vị, trưởng đơn vị và số nhân sự
- AC2 — Given đơn vị chưa có trưởng đơn vị When hiển thị Then nút ghi "Chưa có trưởng đơn vị" (negative)

## Business rules
BR-25

## UI & Screen Specification
### Wireframe / Layout
```
        [Công ty A — GĐ: ...]
      /            \
[CN Hà Nội]      [CN HCM]
   |  bấm nút → danh sách thành viên
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Dữ liệu từ cây tổ chức (US-01).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
