---
id: US-43
title: Công văn đi: trình ký và cấp số
status: draft               # draft | ready | in-progress | done
epic: E9
use_case: UC-26
priority: Must              # MoSCoW
estimate:
rules: [BR-35, BR-10]
updated: 2026-12-08
---
# US-43 Công văn đi: trình ký và cấp số

**As a** Người soạn công văn **I want** trình ký công văn đi và nhận số tự động khi được duyệt **so that** số công văn đi đúng quy định, không trùng.

## Acceptance criteria
- AC1 — Given sổ công văn đi 2027 đang ở số 41 When dự thảo của tôi được duyệt xong Then công văn nhận số 42
- AC2 — Given hai công văn được duyệt gần như cùng lúc When cấp số Then hai công văn nhận 42 và 43, không trùng
- AC3 — Given dự thảo bị từ chối When xử lý Then không cấp số và dự thảo về trạng thái sửa (negative)

## Business rules
BR-35, BR-10

## UI & Screen Specification
### Wireframe / Layout
```
[Công văn đi] [+ Dự thảo]
| Số đi | Ngày | Trích yếu | Nơi nhận | Trạng thái (Dự thảo/Chờ duyệt/Đã cấp số/Đã phát hành) |
[Phát hành] đính kèm bản scan đã ký
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Số chỉ cấp sau khi duyệt.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
