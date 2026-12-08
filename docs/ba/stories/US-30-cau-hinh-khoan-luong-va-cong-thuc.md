---
id: US-30
title: Cấu hình khoản lương và công thức
status: draft               # draft | ready | in-progress | done
epic: E7
use_case: UC-19
priority: Must              # MoSCoW
estimate:
rules: [BR-26, BR-27]
updated: 2026-12-08
---
# US-30 Cấu hình khoản lương và công thức

**As a** HR công ty **I want** khai báo các khoản lương bằng công thức trên biến có sẵn **so that** đổi cách tính lương không cần sửa phần mềm.

## Acceptance criteria
- AC1 — Given biến "luong_co_ban", "cong_thuc_te", "cong_chuan" When tôi tạo khoản "Lương theo công" = luong_co_ban / cong_chuan * cong_thuc_te và lưu Then bảng công thức có phiên bản mới chứa khoản đó
- AC2 — Given khoản A = B + 1 và khoản B = A * 2 When tôi lưu Then hệ thống báo tham chiếu vòng giữa A và B và không lưu (negative)
- AC3 — Given tôi dùng biến "thuong_tet" chưa tồn tại When tôi lưu Then hệ thống báo biến không tồn tại tại vị trí lỗi (negative)

## Business rules
BR-26, BR-27

## UI & Screen Specification
### Wireframe / Layout
```
[Bảng công thức lương] Phiên bản 3 (đang dùng) [Lịch sử]
| Thứ tự | Khoản | Loại | Công thức |
[Trình soạn công thức] gợi ý biến | phép toán + − × ÷ min max round if
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Khoản: mã (duy nhất), tên, loại (chịu thuế / không chịu thuế / khấu trừ), công thức, thứ tự hiển thị trên phiếu lương.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
