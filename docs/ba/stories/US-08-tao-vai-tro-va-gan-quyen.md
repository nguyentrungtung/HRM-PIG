---
id: US-08
title: Tạo vai trò và gán quyền
status: draft               # draft | ready | in-progress | done
epic: E2
use_case: UC-05
priority: Must              # MoSCoW
estimate:
rules: [BR-01, BR-02, BR-03]
updated: 2026-12-11
---
# US-08 Tạo vai trò và gán quyền

**As a** Quản trị hệ thống **I want** tạo vai trò mới hoặc sửa vai trò mẫu, chọn quyền và phạm vi **so that** mỗi công ty phân quyền theo cách của mình mà vẫn đơn giản.

## Acceptance criteria
- AC1 — Given công ty đang làm việc có các vai trò mẫu When tôi tạo vai trò "Trưởng ca" với quyền duyệt đơn, phạm vi "đơn vị" và lưu Then vai trò "Trưởng ca" xuất hiện với đúng quyền đó (không có "Nhân bản" — TASK-057)
- AC2 — Given người dùng U có vai trò phạm vi "đơn vị: Kinh doanh" When U mở danh sách nhân sự Then chỉ thấy nhân viên của Kinh doanh và đơn vị con
- AC3 — Given vai trò "Trưởng ca" đang gán cho 4 người When tôi xoá vai trò Then hệ thống từ chối và liệt kê 4 người (negative)

## Business rules
BR-01, BR-02, BR-03

## UI & Screen Specification
### Wireframe / Layout
```
[Vai trò của công ty đang làm việc] [+ Thêm vai trò]   mỗi dòng: [Sửa] [Xoá]
Tên vai trò: ____   Phạm vi: (o) Bản thân ( ) Đơn vị ( ) Công ty ( ) Tập đoàn
| Nhóm chức năng | Xem | Tạo | Sửa | Xoá | Duyệt |
[x] Xem dữ liệu nhạy cảm
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Vai trò: tên (duy nhất), phạm vi, danh sách quyền. 4 vai trò mẫu tạo sẵn khi tạo công ty.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
