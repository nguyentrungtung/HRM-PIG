---
id: US-53
title: Nhập dữ liệu đầu kỳ
status: draft               # draft | ready | in-progress | done
epic: E1
use_case: UC-33
priority: Must              # MoSCoW
estimate:
rules: [BR-08, BR-44]
updated: 2026-12-09
---
# US-53 Nhập dữ liệu đầu kỳ

**As a** HR công ty **I want** nhập hợp đồng đang hiệu lực, quỹ phép tồn, thông tin lương, tài sản đang cấp phát từ file Excel mẫu **so that** dùng được hệ thống ngay từ ngày đầu.

## Acceptance criteria
- AC1 — Given 200 nhân viên đã có hồ sơ When tôi tải file quỹ phép đầu kỳ hợp lệ 200 dòng Then 200 quỹ phép được ghi với điều chỉnh "Số dư đầu kỳ"
- AC2 — Given file hợp đồng có 1 dòng mã nhân viên không tồn tại When tôi tải lên Then không dòng nào được ghi và tôi nhận file lỗi chỉ đúng dòng đó (negative)
- AC3 — Given tôi đã nhập file thông tin lương When nhập lại cùng file Then không tạo bản ghi trùng

## Business rules
BR-08, BR-44

## UI & Screen Specification
### Wireframe / Layout
```
[Dữ liệu đầu kỳ]  Loại: Hợp đồng | Quỹ phép | Thông tin lương | Tài sản đang cấp phát  [Tải file mẫu] [Tải lên]
Kết quả: n dòng hợp lệ / m lỗi [Tải file lỗi]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Thông tin lương là dữ liệu nhạy cảm (BR-03): chỉ người có quyền nhạy cảm nhập; mỗi lần nhập ghi nhật ký.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
