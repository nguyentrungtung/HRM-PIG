---
id: US-37
title: Danh mục tài sản
status: draft               # draft | ready | in-progress | done
epic: E8
use_case: UC-22
priority: Must              # MoSCoW
estimate:
rules: [BR-31]
updated: 2026-12-08
---
# US-37 Danh mục tài sản

**As a** HR (hành chính) **I want** quản lý danh mục tài sản công ty **so that** biết tài sản nào ở đâu, tình trạng ra sao.

## Acceptance criteria
- AC1 — Given tôi thêm laptop mã "LT-001" serial "SN123" When lưu Then tài sản ở trạng thái Trong kho
- AC2 — Given đã có mã "LT-001" trong công ty When tôi thêm tài sản mã "LT-001" Then hệ thống báo trùng mã (negative)
- AC3 — Given "LT-001" Đang cấp phát When tôi thanh lý Then hệ thống từ chối, yêu cầu thu hồi trước (negative)

## Business rules
BR-31

## UI & Screen Specification
### Wireframe / Layout
```
[Tài sản] [+ Thêm] [Nhập Excel]  lọc Loại | Trạng thái | Đơn vị
| Mã | Tên | Loại | Serial | Trạng thái | Người giữ |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Tài sản: mã, tên, loại, serial, giá trị, ngày mua, nhà cung cấp, tình trạng, ảnh, ghi chú.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
