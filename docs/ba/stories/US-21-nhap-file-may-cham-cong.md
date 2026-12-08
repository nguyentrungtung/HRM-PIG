---
id: US-21
title: Nhập file máy chấm công
status: draft               # draft | ready | in-progress | done
epic: E4
use_case: UC-13
priority: Must              # MoSCoW
estimate:
rules: [BR-16, BR-17]
updated: 2026-12-08
---
# US-21 Nhập file máy chấm công

**As a** HR công ty **I want** nhập file Excel/CSV xuất từ máy chấm công **so that** dữ liệu máy chấm công vào bảng công không phải gõ tay.

## Acceptance criteria
- AC1 — Given đã khai báo cột "Mã CC" và "Thời gian" When tôi tải file 3.000 dòng hợp lệ Then hệ thống ghi 3.000 lượt chấm và báo kết quả
- AC2 — Given file có 10 dòng mã chấm công không khớp nhân viên When tôi tải lên Then các dòng khớp vẫn được ghi và 10 dòng hiện trong danh sách lỗi (negative)
- AC3 — Given file chứa lượt đã nhập trước đó When tôi tải lại Then không tạo lượt trùng

## Business rules
BR-16, BR-17

## UI & Screen Specification
### Wireframe / Layout
```
[Nhập file chấm công] [Khai báo cột]  [Chọn file .xlsx/.csv] [Tải lên]
Kết quả: Đã ghi 2.990 | Lỗi 10 [Xem]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Khai báo cột: cột mã chấm công, cột thời điểm (hoặc cột ngày + cột giờ), định dạng. Nhân viên có trường "Mã chấm công".

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
