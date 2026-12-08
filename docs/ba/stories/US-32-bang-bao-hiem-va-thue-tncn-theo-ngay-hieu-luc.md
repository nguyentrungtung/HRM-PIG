---
id: US-32
title: Bảng bảo hiểm và thuế TNCN theo ngày hiệu lực
status: draft               # draft | ready | in-progress | done
epic: E7
use_case: UC-19
priority: Must              # MoSCoW
estimate:
rules: [BR-28]
updated: 2026-12-08
---
# US-32 Bảng bảo hiểm và thuế TNCN theo ngày hiệu lực

**As a** HR công ty **I want** cập nhật tỉ lệ bảo hiểm, mức trần, biểu thuế và giảm trừ gia cảnh với ngày hiệu lực **so that** luật đổi thì không phải sửa phần mềm.

## Acceptance criteria
- AC1 — Given bảng giảm trừ gia cảnh hiệu lực từ 01/01 và một bảng mới hiệu lực từ 01/07 When lập kỳ lương tháng 6 và tháng 7 Then tháng 6 dùng bảng cũ, tháng 7 dùng bảng mới
- AC2 — Given tôi nhập biểu thuế có hai bậc chồng khoảng thu nhập When lưu Then hệ thống báo bậc chồng nhau (negative)

## Business rules
BR-28

## UI & Screen Specification
### Wireframe / Layout
```
[Bảo hiểm & thuế]  Bảng [Biểu thuế TNCN v]  Hiệu lực từ [__]
| Bậc | Thu nhập tính thuế từ | đến | Thuế suất |
| Loại BH | Tỉ lệ NLĐ | Mức trần |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Không có số liệu luật viết cứng; HR nhập theo văn bản hiện hành.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
