---
id: US-23
title: Báo cáo nhân sự hợp nhất
status: draft               # draft | ready | in-progress | done
epic: E5
use_case: UC-15
priority: Must              # MoSCoW
estimate:
rules: [BR-01, BR-02]
updated: 2026-12-08
---
# US-23 Báo cáo nhân sự hợp nhất

**As a** Lãnh đạo tập đoàn **I want** xem số liệu nhân sự theo từng công ty và tổng tập đoàn **so that** ra quyết định dựa trên số liệu chung.

## Acceptance criteria
- AC1 — Given tôi có phạm vi toàn tập đoàn When tôi mở báo cáo hợp nhất tháng 3 Then thấy số nhân sự đầu kỳ, vào, nghỉ, cuối kỳ của từng công ty và dòng tổng
- AC2 — Given tôi chỉ có phạm vi công ty A When tôi mở báo cáo hợp nhất Then chỉ thấy số liệu công ty A, không có dòng tổng tập đoàn (negative)

## Business rules
BR-01, BR-02

## UI & Screen Specification
### Wireframe / Layout
```
[Báo cáo hợp nhất] Kỳ [03/2027 v]  [Xuất Excel]
| Công ty | Đầu kỳ | Vào | Nghỉ | Cuối kỳ | HĐ sắp hết hạn |
| Tổng tập đoàn | ... |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Số liệu tính tại thời điểm xem; không cần thời gian thực.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
