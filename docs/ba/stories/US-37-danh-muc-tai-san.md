---
id: US-37
title: Danh mục tài sản
status: draft               # draft | ready | in-progress | done
epic: E8
use_case: UC-22
priority: Must              # MoSCoW
estimate:
rules: [BR-31]
updated: 2026-12-13
---
# US-37 Danh mục tài sản và in tem mã

**As a** HR (hành chính) **I want** quản lý danh mục tài sản, máy móc của công ty và in tem mã để dán lên từng tài sản
**so that** biết tài sản nào ở đâu, tình trạng ra sao, và quét tem là mở được tài sản trên hệ thống.

> 2026-12-13 (người dùng, TASK-059): luồng tài sản làm đơn giản — danh mục + in tem QR + người giữ/vị trí. Bỏ biên bản và
> xác nhận của nhân viên (US-39 viết lại), kiểm kê (US-38) để giai đoạn 2.

## Acceptance criteria
- AC1 — Given tôi thêm laptop loại "Laptop" (tiền tố "LT") serial "SN123" để trống mã When lưu Then tài sản có mã tự sinh "LT-0001" và trạng thái Trong kho
- AC2 — Given đã có mã "LT-0001" trong công ty When tôi thêm hoặc sửa tài sản thành mã "LT-0001" Then hệ thống báo trùng mã (negative)
- AC3 — Given "LT-0001" đang có người giữ When tôi thanh lý Then hệ thống từ chối, yêu cầu thu hồi trước (negative)
- AC4 — Given tôi chọn 30 tài sản When bấm "In tem" Then hệ thống tạo trang in khổ A4 gồm 30 tem, mỗi tem có QR, mã và tên ngắn
- AC5 — Given tôi đã đăng nhập và có quyền xem tài sản When quét QR trên tem bằng điện thoại Then mở trang chi tiết tài sản đó
- AC6 — Given người quét QR không có quyền xem tài sản của công ty đó When mở đường dẫn trong QR Then hệ thống không hiện thông tin tài sản (negative)

## Business rules
BR-31

## UI & Screen Specification
### Wireframe / Layout
```
[Tài sản] [+ Thêm] [In tem (đã chọn n)]  lọc Loại | Trạng thái | Đơn vị | Người giữ | tìm mã/tên/serial
| [ ] | Mã | Tên | Loại | Serial | Trạng thái | Người giữ / Vị trí |

[Chi tiết LT-0001]  thông tin · ảnh · [Giao cho…] [Thu hồi] [In tem] · Lịch sử người giữ
[Loại tài sản] tên, tiền tố mã (cấu hình theo công ty)
[Trang in] lưới tem A4 (mặc định 3 × 8 = 24 tem/tờ), tem: QR | mã | tên ngắn | tên công ty
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
Tài sản: mã, tên, loại, serial, giá trị, ngày mua, nhà cung cấp, trạng thái, người giữ hoặc vị trí (đơn vị + ghi chú), ảnh, ghi chú,
khoản mua nguồn (dòng quyết toán tạm ứng — US-55, nếu có). Loại tài sản: tên, tiền tố mã, theo công ty.
QR chỉ chứa đường dẫn trang tài sản (không chứa dữ liệu tài sản). Nhập Excel danh mục tài sản đầu kỳ thuộc US-53 (BR-44), không ở đây.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
