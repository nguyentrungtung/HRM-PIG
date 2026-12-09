---
id: US-51
title: Xem nhật ký truy cập
status: draft               # draft | ready | in-progress | done
epic: E2
use_case: UC-31
priority: Should              # MoSCoW
estimate:
rules: [BR-20, BR-42]
updated: 2026-12-09
---
# US-51 Xem nhật ký truy cập

**As a** Kiểm toán **I want** lọc và xuất nhật ký ai đã xem/sửa dữ liệu cá nhân **so that** trả lời được khiếu nại và kiểm tra tuân thủ.

## Acceptance criteria
- AC1 — Given HR A đã xem CCCD của X ngày 05/03 When tôi lọc theo hồ sơ X tháng 3 Then thấy bản ghi "A — xem CCCD — 05/03" kèm IP
- AC2 — Given tôi là nhân viên thường When mở "Nhật ký truy cập" Then hệ thống từ chối (negative)
- AC3 — Given tôi xuất kết quả lọc ra Excel When tải xong Then việc xuất được ghi vào nhật ký

## Business rules
BR-20, BR-42

## UI & Screen Specification
### Wireframe / Layout
```
[Nhật ký truy cập]  Người thao tác ▾  Hồ sơ ▾  Hành động ▾  Từ __ đến __  [Lọc] [Xuất Excel]
Thời điểm | Người | Hồ sơ | Trường | Hành động | IP
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Chỉ đọc; không có nút sửa/xoá (BR-20).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
