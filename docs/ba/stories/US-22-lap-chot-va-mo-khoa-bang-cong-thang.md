---
id: US-22
title: Lập, chốt và mở khoá bảng công tháng
status: draft               # draft | ready | in-progress | done
epic: E4
use_case: UC-14
priority: Must              # MoSCoW
estimate:
rules: [BR-15, BR-16, BR-17]
updated: 2026-12-08
---
# US-22 Lập, chốt và mở khoá bảng công tháng

**As a** HR công ty **I want** lập bảng công tháng, chốt và mở khoá khi cần **so that** có bảng công đúng làm đầu vào lương.

## Acceptance criteria
- AC1 — Given tháng 3/2027 có 31 ngày, 8 ngày nghỉ tuần, không ngày lễ When tôi lập bảng công Then công chuẩn tháng là 23
- AC2 — Given ngày 05/03 nhân viên X có giờ vào nhưng không có giờ ra và không có đơn giải trình When lập bảng công Then ngày 05/03 của X là 0 công và được đánh dấu "thiếu dữ liệu"
- AC3 — Given bảng công tháng 3 đã chốt When tôi mở khoá mà không nhập lý do Then hệ thống không cho mở khoá (negative)
- AC4 — Given bảng công tháng 3 đã chốt When nhân viên chấm công bổ sung cho ngày 05/03 Then hệ thống từ chối (negative)

## Business rules
BR-15, BR-16, BR-17

## UI & Screen Specification
### Wireframe / Layout
```
[Bảng công] Công ty [v] Kỳ [03/2027 v]  [Lập/Tính lại] [Chốt] [Mở khoá] [Xuất Excel]
| Mã | Họ tên | 1 | 2 | ... | 31 | Tổng công | Phép | Muộn (phút) |
Lọc: [x] chỉ ngày thiếu dữ liệu
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Trạng thái bảng công: Đang lập → Đã chốt → (Mở khoá → Đang lập). Ký hiệu ô: công, P (phép), L (lễ), ! (thiếu dữ liệu).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
