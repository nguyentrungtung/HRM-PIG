---
id: US-27
title: Phiên bản và thùng rác tài liệu
status: draft               # draft | ready | in-progress | done
epic: E6
use_case: UC-17
priority: Must              # MoSCoW
estimate:
rules: [BR-22, BR-24]
updated: 2026-12-08
---
# US-27 Phiên bản và thùng rác tài liệu

**As a** Người có quyền Tải lên **I want** tải bản sửa đổi và khôi phục bản cũ khi cần **so that** không mất tài liệu khi cập nhật nhầm.

## Acceptance criteria
- AC1 — Given thư mục có "Quy che luong.pdf" bản 1 When tôi tải lên file cùng tên Then tài liệu thành bản 2 và bản 1 vẫn xem được trong Lịch sử phiên bản
- AC2 — Given tôi xoá tài liệu When trong vòng 30 ngày tôi mở Thùng rác và khôi phục Then tài liệu về lại thư mục cũ
- AC3 — Given tôi tải file .exe When tải lên Then hệ thống từ chối vì sai định dạng (negative)

## Business rules
BR-22, BR-24

## UI & Screen Specification
### Wireframe / Layout
```
[Tài liệu] Quy che luong.pdf  v2  [Xem] [Tải] [Lịch sử phiên bản]
| Phiên bản | Người tải | Thời điểm | [Xem] [Khôi phục] |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Phiên bản: số, file, người tải, thời điểm.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
