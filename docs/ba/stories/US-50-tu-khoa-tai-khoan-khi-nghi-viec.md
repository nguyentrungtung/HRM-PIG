---
id: US-50
title: Tự khoá tài khoản khi nghỉ việc
status: draft               # draft | ready | in-progress | done
epic: E2
use_case: UC-30
priority: Must              # MoSCoW
estimate:
rules: [BR-41]
updated: 2026-12-09
---
# US-50 Tự khoá tài khoản khi nghỉ việc

**As a** HR công ty **I want** tài khoản của nhân viên nghỉ việc tự khoá đúng ngày **so that** người đã nghỉ không còn truy cập dữ liệu công ty.

## Acceptance criteria
- AC1 — Given X có ngày nghỉ việc 30/04 When hết ngày 30/04 Then tài khoản X bị khoá và mọi phiên của X hết hiệu lực
- AC2 — Given tài khoản X đã khoá do nghỉ việc When X đăng nhập Then hệ thống báo tài khoản không còn hiệu lực (negative)
- AC3 — Given HR huỷ quyết định nghỉ việc của X trước 30/04 When hết ngày 30/04 Then tài khoản X không bị khoá

## Business rules
BR-41

## UI & Screen Specification
### Wireframe / Layout
```
(không có màn hình riêng — trạng thái "Đã khoá (nghỉ việc)" hiện trong danh sách tài khoản)
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Phiếu lương cũ: HR xuất PDF gửi cho người đã nghỉ khi được yêu cầu.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
