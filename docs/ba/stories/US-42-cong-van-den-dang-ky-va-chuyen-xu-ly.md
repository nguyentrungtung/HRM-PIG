---
id: US-42
title: Công văn đến: đăng ký và chuyển xử lý
status: draft               # draft | ready | in-progress | done
epic: E9
use_case: UC-25
priority: Must              # MoSCoW
estimate:
rules: [BR-34]
updated: 2026-12-08
---
# US-42 Công văn đến: đăng ký và chuyển xử lý

**As a** Văn thư (HR) **I want** đăng ký công văn đến và chuyển người xử lý **so that** công văn không thất lạc, xử lý đúng hạn.

## Acceptance criteria
- AC1 — Given sổ công văn đến 2027 đang ở số 15 When tôi đăng ký công văn mới Then công văn nhận số đến 16
- AC2 — Given công văn số 16 When lãnh đạo chuyển cho X kèm ý kiến và hạn 20/03 Then X nhận thông báo và công văn ở Đang xử lý
- AC3 — Given quá 20/03 mà X chưa hoàn thành When hệ thống quét Then X nhận nhắc quá hạn (negative)

## Business rules
BR-34

## UI & Screen Specification
### Wireframe / Layout
```
[Công văn đến] [+ Đăng ký]  tìm số/trích yếu/nơi gửi
| Số đến | Ngày đến | Số/ký hiệu gốc | Nơi gửi | Trích yếu | Người xử lý | Hạn | Trạng thái |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Sổ: tên, năm, số hiện tại.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
