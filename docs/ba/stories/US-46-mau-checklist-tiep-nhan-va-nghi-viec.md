---
id: US-46
title: Mẫu checklist tiếp nhận và nghỉ việc
status: draft               # draft | ready | in-progress | done
epic: E11
use_case: UC-28
priority: Must              # MoSCoW
estimate:
rules: [BR-37]
updated: 2026-12-08
---
# US-46 Mẫu checklist tiếp nhận và nghỉ việc

**As a** HR công ty **I want** tạo mẫu checklist với việc, người phụ trách và hạn **so that** mỗi lần vào/nghỉ đều làm đủ việc.

## Acceptance criteria
- AC1 — Given mẫu "Tiếp nhận" có việc "Cấp laptop" (phụ trách: IT, hạn: ngày vào làm) When tôi tạo nhân viên mới ngày vào 01/04 Then checklist của nhân viên có việc "Cấp laptop" hạn 01/04 giao cho IT
- AC2 — Given tôi tạo việc không chọn người phụ trách When lưu mẫu Then hệ thống báo thiếu người phụ trách (negative)

## Business rules
BR-37

## UI & Screen Specification
### Wireframe / Layout
```
[Mẫu checklist] Loại [Tiếp nhận/Nghỉ việc]  [+ Việc]
| Việc | Người phụ trách | Hạn (± ngày so với ngày vào/nghỉ) |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Mẫu theo công ty.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
