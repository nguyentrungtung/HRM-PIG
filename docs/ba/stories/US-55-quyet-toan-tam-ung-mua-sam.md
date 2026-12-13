---
id: US-55
title: Quyết toán tạm ứng mua sắm
status: draft               # draft | ready | in-progress | done
epic: E12
use_case: 
priority: Must              # MoSCoW
estimate:
rules: [BR-45, BR-31]
updated: 2026-12-13
---
# US-55 Quyết toán tạm ứng mua sắm

**As a** nhân viên đã nhận tạm ứng **I want** nộp quyết toán các khoản đã mua kèm ảnh hoá đơn, chứng từ **so that** khoản ứng được
đóng, phần thừa được hoàn lại hoặc phần thiếu được công ty chi bù, và đồ mua là máy móc thì vào danh mục tài sản.

## Acceptance criteria
- AC1 — Given tôi đã nhận 2.000.000 đ When tôi nộp quyết toán 2 khoản 1.200.000 đ và 650.000 đ kèm ảnh hoá đơn Then khoản tạm ứng "Chờ xác nhận quyết toán" với chênh lệch "Hoàn lại 150.000 đ"
- AC2 — Given quyết toán chênh lệch hoàn lại 150.000 đ When HR xác nhận quyết toán và đã nhận lại tiền Then khoản tạm ứng "Đã quyết toán" và không sửa được nữa
- AC3 — Given tôi đã nhận 2.000.000 đ và chi 2.300.000 đ When HR xác nhận quyết toán và ghi đã chi bù 300.000 đ Then khoản tạm ứng "Đã quyết toán" với chênh lệch "Chi bù 300.000 đ"
- AC4 — Given một khoản trong quyết toán không có ảnh chứng từ và không ghi lý do When tôi nộp Then hệ thống báo lỗi ở dòng đó (negative)
- AC5 — Given HR trả quyết toán về kèm lý do "Thiếu hoá đơn đỏ" When tôi mở khoản tạm ứng Then thấy lý do và sửa, nộp lại được
- AC6 — Given dòng quyết toán "Máy in Canon LBP 2900, 3.500.000 đ, ngày 06/01" When HR bấm "Tạo tài sản" ở dòng đó Then form thêm tài sản điền sẵn tên, giá trị, ngày mua và tài sản lưu xong được liên kết với dòng quyết toán
- AC7 — Given khoản tạm ứng "Đã quyết toán" When tôi sửa một dòng Then hệ thống không cho (negative)

## Business rules
BR-45, BR-31

## UI & Screen Specification
### Wireframe / Layout
```
[Quyết toán — TU-2027-0012]  Đã nhận 2.000.000 đ
| Nội dung | Ngày | Số tiền | Chứng từ (ảnh/PDF) | Lý do không có chứng từ | [Tạo tài sản] |
[+ Thêm dòng]          Tổng 1.850.000 đ  →  Hoàn lại 150.000 đ
[Nộp quyết toán]   (HR) [Trả về + lý do] [Xác nhận quyết toán: đã nhận hoàn / đã chi bù]
```

### UI States Checklist
- [x] **Empty State:** chưa có dòng → hướng dẫn "Thêm khoản đã mua".
- [x] **Loading State:** thanh tiến độ khi tải ảnh chứng từ; nút khoá khi đang gửi.
- [x] **Error State:** lỗi theo từng dòng/trường; banner cho lỗi 4xx/5xx.
- [x] **Success State:** toast "Đã nộp quyết toán"/"Đã xác nhận" và cập nhật trạng thái tại chỗ.

## Data notes
Dòng quyết toán: nội dung, ngày mua, số tiền (VND), file chứng từ (ảnh/PDF, quét virus như giấy tờ nhân viên), lý do không có chứng từ,
tài sản tạo từ dòng (nếu có). Quyết toán: tổng chi, chênh lệch (hoàn lại / chi bù), người xác nhận, thời điểm, lý do trả về.

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
