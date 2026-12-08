---
id: US-31
title: Chạy thử công thức lương
status: draft               # draft | ready | in-progress | done
epic: E7
use_case: UC-19
priority: Must              # MoSCoW
estimate:
rules: [BR-26]
updated: 2026-12-08
---
# US-31 Chạy thử công thức lương

**As a** HR công ty **I want** chạy thử bảng công thức cho một nhân viên trước khi áp dụng **so that** bắt lỗi công thức trước khi trả lương thật.

## Acceptance criteria
- AC1 — Given nhân viên X có lương cơ bản 10.000.000, công chuẩn 23, công thực tế 20 When tôi chạy thử khoản "Lương theo công" Then kết quả hiển thị 8.695.652 kèm các biến đầu vào
- AC2 — Given kết quả chạy thử When tôi rời màn hình Then không có kỳ lương hay phiếu lương nào được tạo (negative)

## Business rules
BR-26

## UI & Screen Specification
### Wireframe / Layout
```
[Chạy thử] Nhân viên [v] Kỳ [v] [Chạy]
| Khoản | Công thức | Biến đầu vào | Kết quả |
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Làm tròn theo hàm round trong công thức; mặc định làm tròn tới đồng.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
