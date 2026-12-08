---
id: US-44
title: Lịch công ty và nhắc sự kiện
status: draft               # draft | ready | in-progress | done
epic: E10
use_case: UC-27
priority: Must              # MoSCoW
estimate:
rules: [BR-36]
updated: 2026-12-08
---
# US-44 Lịch công ty và nhắc sự kiện

**As a** HR công ty **I want** tạo sự kiện công ty, mời theo đơn vị và đặt nhắc **so that** mọi người không quên lịch trình chung.

## Acceptance criteria
- AC1 — Given tôi tạo sự kiện "Đào tạo PCCC" 14:00 ngày 15/03 mời phòng Kho, nhắc trước 30 phút When tới 13:30 ngày 15/03 Then nhân viên phòng Kho nhận nhắc qua email và trong ứng dụng
- AC2 — Given sự kiện "Giao ban" lặp hằng tuần thứ Hai When xem lịch tháng Then mọi thứ Hai có "Giao ban"
- AC3 — Given tôi là nhân viên không có quyền When tạo sự kiện công ty Then hệ thống không cho (negative)

## Business rules
BR-36

## UI & Screen Specification
### Wireframe / Layout
```
[Lịch]  [Ngày|Tuần|Tháng]  [+ Sự kiện]
[Sự kiện] Tiêu đề ___ Từ [__] Đến [__] Lặp [Không v] Mời [Đơn vị/Người] Nhắc trước [15] phút
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Sự kiện: tiêu đề, mô tả, thời gian, địa điểm/phòng, lặp, người tham dự, nhắc trước (phút), loại (công ty/cá nhân).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
