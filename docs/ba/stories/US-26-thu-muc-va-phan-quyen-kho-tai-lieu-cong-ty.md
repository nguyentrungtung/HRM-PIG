---
id: US-26
title: Thư mục và phân quyền kho tài liệu công ty
status: draft               # draft | ready | in-progress | done
epic: E6
use_case: UC-17
priority: Must              # MoSCoW
estimate:
rules: [BR-24]
updated: 2026-12-08
---
# US-26 Thư mục và phân quyền kho tài liệu công ty

**As a** HR công ty **I want** tạo thư mục tài liệu và đặt ai được xem, tải lên, quản lý **so that** tài liệu nội bộ đến đúng người.

## Acceptance criteria
- AC1 — Given thư mục "Quy chế" đặt quyền Xem cho toàn công ty When nhân viên mở kho tài liệu Then thấy thư mục "Quy chế" và các tài liệu trong đó
- AC2 — Given thư mục "Ban giám đốc" chỉ cấp quyền cho vai trò Lãnh đạo When nhân viên mở đường dẫn tài liệu trong thư mục đó Then hệ thống trả "Không có quyền" (negative)
- AC3 — Given thư mục con không đặt quyền riêng When đổi quyền thư mục cha Then thư mục con áp dụng quyền mới

## Business rules
BR-24

## UI & Screen Specification
### Wireframe / Layout
```
[Kho tài liệu]  Cây thư mục | Danh sách tài liệu   [+ Thư mục] [Tải lên] [Phân quyền]
[Phân quyền] | Vai trò/Đơn vị | Xem | Tải lên | Quản lý |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Thư mục: tên, thư mục cha, công ty, quyền riêng (có/không).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
