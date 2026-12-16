---
id: US-47
title: Thực hiện checklist nghỉ việc và bàn giao tài sản
status: draft               # draft | ready | in-progress | done
epic: E11
use_case: UC-28
priority: Must              # MoSCoW
estimate:
rules: [BR-37, BR-31]
updated: 2026-12-16
---
# US-47 Thực hiện checklist nghỉ việc và bàn giao tài sản

**As a** HR công ty **I want** theo dõi checklist nghỉ việc, thu hồi tài sản rồi đóng hồ sơ **so that** không bỏ sót bàn giao khi nhân viên nghỉ.

## Acceptance criteria
- AC1 — Given X nghỉ việc 30/04 và đang giữ laptop "LT-001" When tôi khai báo ngày nghỉ Then checklist nghỉ việc của X có việc "Thu hồi LT-001"
- AC2 — Given checklist còn việc "Thu hồi LT-001" chưa xong When tôi đóng hồ sơ nghỉ việc Then hệ thống không cho (negative)
- AC3 — Given tôi bỏ qua việc kèm lý do "Mất, đã bồi thường" When đóng hồ sơ Then hồ sơ được đóng và lý do được lưu

## Business rules
BR-37, BR-31

## UI & Screen Specification
### Wireframe / Layout
```
[Checklist nghỉ việc — X]  tiến độ 3/5
| Việc | Phụ trách | Hạn | Trạng thái | [Hoàn thành] [Bỏ qua + lý do] |
[Đóng hồ sơ nghỉ việc]
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Hoàn thành việc thu hồi tài sản = thu hồi tài sản về kho / bỏ người giữ qua `AssetFacade` (US-39, luồng đơn giản theo `TASK-059`, không biên bản).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
