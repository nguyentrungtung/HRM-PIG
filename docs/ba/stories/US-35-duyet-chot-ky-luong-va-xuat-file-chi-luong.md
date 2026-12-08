---
id: US-35
title: Duyệt, chốt kỳ lương và xuất file chi lương
status: draft               # draft | ready | in-progress | done
epic: E7
use_case: UC-20
priority: Must              # MoSCoW
estimate:
rules: [BR-29, BR-10, BR-11]
updated: 2026-12-08
---
# US-35 Duyệt, chốt kỳ lương và xuất file chi lương

**As a** HR / Người duyệt kỳ lương **I want** trình duyệt, chốt kỳ lương và xuất file chi cho ngân hàng **so that** trả lương có kiểm soát.

## Acceptance criteria
- AC1 — Given kỳ lương ở Chờ duyệt When người duyệt cuối cùng duyệt Then kỳ ở Đã duyệt và HR được báo
- AC2 — Given kỳ lương Đã duyệt When HR chốt Then kỳ khoá, phiếu lương phát hành và nút "Xuất file chi lương" bật
- AC3 — Given kỳ lương đã chốt When HR mở lại không nhập lý do Then hệ thống không cho (negative)
- AC4 — Given người duyệt từ chối kèm lý do When xử lý Then kỳ về Nháp và HR thấy lý do (negative)

## Business rules
BR-29, BR-10, BR-11

## UI & Screen Specification
### Wireframe / Layout
```
[Kỳ lương 03/2027] Đã duyệt  [Chốt] [Xuất file chi lương] [Mở lại]
Dòng thời gian: Nháp → Chờ duyệt → Đã duyệt → Đã chốt
```

### UI States Checklist
- [x] **Empty State:** chưa có dữ liệu → dòng hướng dẫn + nút hành động chính.
- [x] **Loading State:** skeleton cho danh sách; nút hành động bị khoá khi đang gửi; tải file có thanh tiến độ.
- [x] **Error State:** lỗi theo từng trường; banner cho lỗi 4xx/5xx kèm thông điệp từ hệ thống.
- [x] **Success State:** toast "Đã lưu"/"Đã gửi" và cập nhật danh sách tại chỗ.

## Data notes
File chi lương: Excel gồm họ tên, số tài khoản, ngân hàng, số tiền thực lĩnh (mẫu cột cấu hình theo ngân hàng: kit-sa).

## INVEST check
- [x] Independent  - [x] Negotiable  - [x] Valuable  - [x] Estimable  - [x] Small  - [x] Testable
