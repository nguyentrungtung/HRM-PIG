---
id: US-11
title: Cấu hình loại đơn
status: draft               # draft | ready | in-progress | done
epic: E3
use_case: UC-07
priority: Must              # MoSCoW
estimate:
rules: [BR-09]
updated: 2026-12-08
---
# US-11 Cấu hình loại đơn

**As a** HR công ty **I want** dùng bộ loại đơn mẫu và tạo loại đơn mới với trường tự chọn **so that** mọi loại đề nghị trong công ty đều đi qua hệ thống.

## Acceptance criteria
- AC1 — Given công ty mới tạo When tôi mở Loại đơn Then thấy bộ mẫu: nghỉ phép năm, nghỉ không lương, nghỉ chế độ, đi muộn/về sớm, giải trình chấm công, làm thêm giờ, công tác
- AC2 — Given tôi tạo loại đơn "Đề nghị cấp thiết bị" với trường "Mô tả" (chữ, bắt buộc) và "Đính kèm" (file) When tôi kích hoạt Then nhân viên công ty thấy loại đơn này khi tạo đơn
- AC3 — Given loại đơn "Công tác" đã có đơn phát sinh When tôi xoá Then hệ thống chỉ cho ngừng dùng (negative)

## Business rules
BR-09

## UI & Screen Specification
### Wireframe / Layout
```
[Loại đơn] [+ Tạo]
Tên ____  | Trường: [+ Thêm] | Tên | Kiểu | Bắt buộc |
Tab: Luồng phê duyệt
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Kiểu trường: chữ, số, ngày, khoảng ngày, danh sách chọn, file đính kèm.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
