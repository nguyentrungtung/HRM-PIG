---
id: US-38
title: Kiểm kê tài sản
status: draft               # draft | ready | in-progress | done
epic: E8
use_case: UC-22
priority: Won't              # MoSCoW — giai đoạn 2
estimate:
rules: [BR-32]
updated: 2026-12-13
---
# US-38 Kiểm kê tài sản

> 2026-12-13 (người dùng, TASK-059): để giai đoạn 2 — bản đầu quản lý tài sản theo luồng đơn giản (US-37, US-39).

**As a** HR (hành chính) **I want** mở đợt kiểm kê, ghi kết quả và chốt **so that** số liệu tài sản khớp thực tế.

## Acceptance criteria
- AC1 — Given đợt kiểm kê phòng Kế toán có 10 tài sản When tôi ghi 9 Khớp, 1 Thiếu và chốt, xác nhận mất Then tài sản Thiếu chuyển trạng thái Mất
- AC2 — Given đợt kiểm kê đã chốt When tôi sửa kết quả Then hệ thống không cho (negative)

## Business rules
BR-32

## UI & Screen Specification
### Wireframe / Layout
```
[Đợt kiểm kê] Đơn vị [v] [Bắt đầu]
| Mã | Tên | Người giữ | Kết quả (Khớp/Thiếu/Sai tình trạng) | Ghi chú |
[+ Tài sản thừa] [Chốt đợt]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Đợt: đơn vị, ngày, người kiểm, trạng thái.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
