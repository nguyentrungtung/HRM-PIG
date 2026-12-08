---
id: US-01
title: Dựng cây cơ cấu tổ chức
status: draft               # draft | ready | in-progress | done
epic: E1
use_case: UC-01
priority: Must              # MoSCoW
estimate:
rules: [BR-01]
updated: 2026-12-08
---
# US-01 Dựng cây cơ cấu tổ chức

**As a** Quản trị hệ thống **I want** tạo, sửa, di chuyển công ty, chi nhánh, phòng ban dạng cây **so that** hồ sơ và phân quyền bám đúng tổ chức thực tế.

## Acceptance criteria
- AC1 — Given tôi có quyền quản lý tổ chức When tôi thêm phòng ban "Kế toán" dưới chi nhánh "Hà Nội" với mã chưa dùng Then cây hiển thị "Kế toán" là con của "Hà Nội"
- AC2 — Given công ty đã có đơn vị mã "KT" When tôi tạo đơn vị khác mã "KT" trong cùng công ty Then hệ thống báo "Mã đơn vị đã tồn tại" và không lưu (negative)
- AC3 — Given phòng "Kế toán" còn 3 nhân viên When tôi xoá phòng Then hệ thống từ chối và báo còn 3 nhân viên (negative)

## Business rules
BR-01

## UI & Screen Specification
### Wireframe / Layout
```
[Cây tổ chức]                 | [Chi tiết đơn vị]
- Tập đoàn                    | Tên, Mã, Loại, Trưởng đơn vị
  - Công ty A  [+]             | [Lưu] [Huỷ]
    - CN Hà Nội [+]            |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Đơn vị: tên (bắt buộc, ≤ 200 ký tự), mã (bắt buộc, duy nhất trong công ty), loại (công ty/chi nhánh/phòng ban), đơn vị cha, trưởng đơn vị (nhân viên).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
