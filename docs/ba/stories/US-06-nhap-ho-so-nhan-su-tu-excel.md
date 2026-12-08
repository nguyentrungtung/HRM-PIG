---
id: US-06
title: Nhập hồ sơ nhân sự từ Excel
status: draft               # draft | ready | in-progress | done
epic: E1
use_case: UC-03
priority: Must              # MoSCoW
estimate:
rules: [BR-04, BR-07, BR-08]
updated: 2026-12-08
---
# US-06 Nhập hồ sơ nhân sự từ Excel

**As a** HR công ty **I want** nhập hàng loạt hồ sơ từ file Excel mẫu **so that** số hoá 100% hồ sơ nhanh khi đưa hệ thống vào dùng.

## Acceptance criteria
- AC1 — Given file mẫu có 1.200 dòng đều hợp lệ When tôi tải lên Then hệ thống tạo 1.200 hồ sơ và báo "Đã nhập 1.200 dòng"
- AC2 — Given file có dòng 15 thiếu CCCD và dòng 40 trùng email When tôi tải lên Then không hồ sơ nào được tạo và báo cáo lỗi liệt kê dòng 15 cột CCCD, dòng 40 cột Email (negative)
- AC3 — Given file sai cột so với mẫu When tôi tải lên Then hệ thống từ chối ngay và chỉ ra cột thiếu (negative)

## Business rules
BR-04, BR-07, BR-08

## UI & Screen Specification
### Wireframe / Layout
```
[Nhập hồ sơ] [Tải file mẫu]  [Chọn file .xlsx] [Tải lên]
Tiến độ: ████░░ 60%
[Báo cáo lỗi] | Dòng | Cột | Lý do |  [Tải báo cáo lỗi]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
File .xlsx theo mẫu; ≤ 5.000 dòng; chạy nền (NFR-06).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
