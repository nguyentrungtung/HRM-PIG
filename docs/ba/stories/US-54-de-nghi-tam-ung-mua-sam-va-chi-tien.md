---
id: US-54
title: Đề nghị tạm ứng mua sắm và chi tiền
status: draft               # draft | ready | in-progress | done
epic: E12
use_case: 
priority: Must              # MoSCoW
estimate:
rules: [BR-45]
updated: 2026-12-13
---
# US-54 Đề nghị tạm ứng mua sắm và chi tiền

**As a** nhân viên hành chính **I want** đề nghị tạm ứng tiền trước khi đi mua văn phòng phẩm, đồ sinh hoạt, giấy tờ hay đồ dùng
cho công ty, và HR công ty ghi nhận đã chi **so that** không phải bỏ tiền túi và công ty biết ai đang giữ bao nhiêu tiền ứng.

## Acceptance criteria
- AC1 — Given tôi gửi đề nghị tạm ứng 2.000.000 đ, danh mục "Văn phòng phẩm", mục đích "Mua giấy in quý 1" When người duyệt cuối duyệt Then khoản tạm ứng ở trạng thái "Chờ chi" và HR công ty nhận email báo cần chi
- AC2 — Given khoản tạm ứng "Chờ chi" When HR ghi đã chi 2.000.000 đ bằng chuyển khoản ngày 05/01 Then khoản tạm ứng chuyển "Đã chi", hạn quyết toán = ngày chi + số ngày cấu hình của công ty và tôi nhận email báo đã chi
- AC3 — Given tôi nhập số tiền 0 đ hoặc bỏ trống mục đích When tôi gửi Then hệ thống báo lỗi tại trường đó và không tạo đề nghị (negative)
- AC4 — Given khoản tạm ứng đã "Đã chi" When tôi bấm huỷ Then hệ thống không cho, chỉ huỷ được trước khi chi (negative)
- AC5 — Given luồng duyệt của loại đơn "Tạm ứng mua sắm" có điều kiện "số tiền > 5.000.000 thì thêm bước Giám đốc" When tôi đề nghị 8.000.000 đ Then đơn đi qua bước Giám đốc
- AC6 — Given HR mở "Tạm ứng chưa quyết toán" When lọc theo người đề nghị Then thấy số đã chi, hạn quyết toán và nhãn "Quá hạn" với khoản quá hạn

## Business rules
BR-45

## UI & Screen Specification
### Wireframe / Layout
```
[Tạm ứng mua sắm]  [+ Đề nghị tạm ứng]   lọc Trạng thái | Danh mục | Người đề nghị | Khoảng ngày
| Mã | Người đề nghị | Danh mục | Mục đích | Số đề nghị | Đã chi | Hạn quyết toán | Trạng thái |

[Đề nghị tạm ứng]  Số tiền ___ đ  Danh mục [v]  Mục đích ___  Ngày cần tiền [__]  Ghi chú ___  [Gửi duyệt]
[Chi tiết]  ... luồng duyệt (từ đơn) ...  [Ghi đã chi: số tiền, ngày, hình thức tiền mặt/chuyển khoản]  [Huỷ]
```

### UI States Checklist
- [x] **Empty State:** chưa có khoản tạm ứng → dòng hướng dẫn + nút "Đề nghị tạm ứng".
- [x] **Loading State:** skeleton cho danh sách; nút khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã gửi"/"Đã ghi chi" và cập nhật danh sách tại chỗ.

## Data notes
Khoản tạm ứng: mã (tự sinh theo công ty), người đề nghị, công ty, danh mục, mục đích, số tiền đề nghị, ngày cần tiền, đơn duyệt
(liên kết đơn của module đơn từ), số đã chi, ngày chi, hình thức chi, người chi, hạn quyết toán, trạng thái. Tiền: VND, số nguyên.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
