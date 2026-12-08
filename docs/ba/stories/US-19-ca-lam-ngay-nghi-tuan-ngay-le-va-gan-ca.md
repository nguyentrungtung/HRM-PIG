---
id: US-19
title: Ca làm, ngày nghỉ tuần, ngày lễ và gán ca
status: draft               # draft | ready | in-progress | done
epic: E4
use_case: UC-11
priority: Must              # MoSCoW
estimate:
rules: [BR-14, BR-15]
updated: 2026-12-08
---
# US-19 Ca làm, ngày nghỉ tuần, ngày lễ và gán ca

**As a** HR công ty **I want** khai báo ca, ngày nghỉ, ngày lễ và gán ca **so that** hệ thống có đủ dữ liệu tính công.

## Acceptance criteria
- AC1 — Given ca "Đêm" 22:00–06:00 When nhân viên chấm vào 21:58 ngày 05/03 và ra 06:03 ngày 06/03 Then cả hai lượt thuộc ngày công 05/03
- AC2 — Given phòng Kho gán ca "Hành chính" và nhân viên X ở phòng Kho được gán riêng ca "Đêm" từ 01/03 When tính công ngày 02/03 của X Then dùng ca "Đêm"
- AC3 — Given X đã gán ca "Đêm" 01/03–31/03 When tôi gán thêm cho X ca "Hành chính" 15/03–20/03 Then hệ thống báo chồng ngày (negative)

## Business rules
BR-14, BR-15

## UI & Screen Specification
### Wireframe / Layout
```
[Ca làm] | Tên | Vào | Ra | Nghỉ giữa ca | Dung sai muộn/sớm |
[Lịch] Nghỉ tuần [x]T7 [x]CN   Ngày lễ năm [2027 v] [+]
[Gán ca] Đối tượng [Đơn vị/Nhân viên] Ca [v] Từ [__] Đến [__]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Ca: tên, giờ vào, giờ ra, phút nghỉ giữa ca, dung sai muộn/sớm (phút, 0–120).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
