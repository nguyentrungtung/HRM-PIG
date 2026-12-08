---
id: US-03
title: Khai báo trường tuỳ chỉnh cho hồ sơ
status: draft               # draft | ready | in-progress | done
epic: E1
use_case: UC-02
priority: Should              # MoSCoW
estimate:
rules: [BR-07]
updated: 2026-12-08
---
# US-03 Khai báo trường tuỳ chỉnh cho hồ sơ

**As a** HR công ty **I want** thêm trường riêng cho hồ sơ nhân sự của công ty **so that** lưu thông tin đặc thù mà không chờ sửa phần mềm.

## Acceptance criteria
- AC1 — Given tôi là HR công ty A When tôi thêm trường "Size áo" kiểu danh sách chọn (S, M, L) Then form hồ sơ của công ty A có trường "Size áo"
- AC2 — Given trường "Size áo" đánh dấu bắt buộc When tôi lưu hồ sơ bỏ trống trường này Then hệ thống báo lỗi tại trường "Size áo" (negative)
- AC3 — Given công ty B không khai báo "Size áo" When HR công ty B mở hồ sơ Then không thấy trường "Size áo" (negative)

## Business rules
BR-07

## UI & Screen Specification
### Wireframe / Layout
```
[Trường tuỳ chỉnh]  [+ Thêm trường]
| Tên trường | Kiểu (chữ/số/ngày/danh sách) | Bắt buộc | Thứ tự |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Trường tuỳ chỉnh: tên (duy nhất trong công ty), kiểu, các lựa chọn (với kiểu danh sách), bắt buộc (có/không).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
