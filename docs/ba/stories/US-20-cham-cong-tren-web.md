---
id: US-20
title: Chấm công trên web
status: draft               # draft | ready | in-progress | done
epic: E4
use_case: UC-12
priority: Must              # MoSCoW
estimate:
rules: [BR-16, BR-17, BR-18]
updated: 2026-12-08
---
# US-20 Chấm công trên web

**As a** Nhân viên **I want** chấm công vào/ra trên web khi ở văn phòng **so that** không cần máy chấm công.

## Acceptance criteria
- AC1 — Given tôi ở mạng văn phòng chi nhánh Hà Nội When tôi bấm Chấm công lúc 07:58 Then hệ thống ghi lượt 07:58 và hiển thị "Đã chấm công 07:58"
- AC2 — Given tôi ở ngoài vùng cho phép When tôi bấm Chấm công Then hệ thống từ chối và hiển thị nút "Gửi đơn giải trình" (negative)
- AC3 — Given tôi đã chấm công trong tháng When tôi mở "Công của tôi" Then thấy lượt chấm và công từng ngày của mình

## Business rules
BR-16, BR-17, BR-18

## UI & Screen Specification
### Wireframe / Layout
```
[Chấm công]  Hôm nay: Ca Hành chính 08:00–17:00
       [ CHẤM CÔNG ]
Lượt hôm nay: 07:58 (vào)
[Công của tôi] lịch tháng, mỗi ngày: công, phút muộn/sớm
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Lượt chấm: nhân viên, thời điểm (giờ máy chủ), nguồn (web/file), IP, vị trí (nếu có).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
