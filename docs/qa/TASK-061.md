---
task: TASK-061
title: Tạm ứng mua sắm: đề nghị, chi, quyết toán, tạo tài sản từ khoản mua
change: 
updated: 2026-12-14
---
# Test cases — TASK-061 Tạm ứng mua sắm: đề nghị, chi, quyết toán, tạo tài sản từ khoản mua
<!-- 
Written BEFORE writing code (TDD Red-to-Green, kit-testcases).
Tiêu chuẩn Bộ 6 Ca Kiểm Thử (Core 6 Test Matrix):
- TC-01: Happy Path (Positive functional execution)
- TC-02: Boundary & Limits (BVA: min, max, empty, null, unicode)
- TC-03: Negative & Validation (Missing fields, invalid format, conflict 409)
- TC-04: Security & Access Control (Auth 401/403, IDOR/BOLA, token expiry)
- TC-05: State Transition & Business Rules (Invalid state transition, business rule violations)
- TC-06: Resilience & Concurrency (Idempotency, duplicate requests, timeouts)

Mỗi AC phải có ít nhất 1 dòng; mỗi dòng phải trỏ tới file test thật ("path/to/file::test_name") hoặc ghi "manual" kèm lý do.
-->

| ID | AC / scenario | Type | Level | Precondition / data | Steps / input | Expected | Automated in | Status |
|---|---|---|---|---|---|---|---|---|
| TC-01 | AC1 — Given tôi gửi đề nghị 2.000.000 đ danh mục "Văn phòng phẩm" mục đích "Mua giấy in quý 1" When người duyệt cuối duyệt Then khoản tạm ứng "Chờ chi" và HR công ty nhận email cần chi | positive | integration | Nhân viên có quản lý trực tiếp; HR có `ADVANCES:UPDATE` | POST `/companies/{id}/advances` → quản lý duyệt đơn liên kết | Khoản tạm ứng `PENDING_DISBURSEMENT` (có mã `TU-YYYY-0001`), HR nhận email cần chi | | todo |
| TC-02 | AC2 — Given khoản "Chờ chi" When HR ghi đã chi 2.000.000 đ chuyển khoản ngày 05/01 Then khoản "Đã chi", hạn quyết toán = 05/01 + số ngày cấu hình và người đề nghị nhận email | positive | integration | Khoản `PENDING_DISBURSEMENT`; hạn công ty = 15 (hoặc cấu hình mới) | POST `/advances/{id}/disburse` `{amount:2000000, disbursedDate:05/01, method:BANK_TRANSFER}` | Trạng thái `DISBURSED`, `settlementDueDate = 20/01`, người đề nghị nhận email đã chi | | todo |
| TC-03 | AC3 — Given số tiền 0 đ hoặc mục đích trống When tôi gửi Then báo lỗi tại trường đó, không tạo đề nghị (negative) | negative | integration + component | Nhân viên có `ADVANCES:CREATE` | POST `/companies/{id}/advances` với `requestedAmount=0` và với `purpose="  "` | 400 theo trường `requestedAmount` / `purpose`, không tạo bản ghi `adv_advance` hay `wf_request` | | todo |
| TC-04 | AC4 — Given khoản "Đã chi" When người đề nghị bấm huỷ Then hệ thống không cho (negative) | state | unit + integration | Khoản `DISBURSED` (và kiểm thêm huỷ hợp lệ khi `PENDING_APPROVAL`/`PENDING_DISBURSEMENT`) | POST `/advances/{id}/cancel` | 409 `ADVANCE_CANNOT_CANCEL`; huỷ khi `PENDING_APPROVAL` đóng cả `wf_request` | | todo |
| TC-05 | AC5 — Given luồng duyệt "Tạm ứng mua sắm" có điều kiện số tiền > 5.000.000 thêm bước Giám đốc When tôi đề nghị 8.000.000 đ Then đơn đi qua bước Giám đốc | positive | integration | Loại đơn `ADVANCE_PURCHASE` thêm bước 2 `EMPLOYEE` (Giám đốc) với điều kiện `amount > 5000000` | Gửi đề nghị `8.000.000` và đề nghị `3.000.000` | Đơn `8.000.000` qua cả bước 1 và bước 2; đơn `3.000.000` bỏ qua bước 2 | | todo |
| TC-06 | AC6 — Given người duyệt từ chối đơn When tôi mở khoản tạm ứng Then khoản ở trạng thái "Từ chối" kèm lý do | positive | integration | Khoản `PENDING_APPROVAL` | Người duyệt POST `/requests/{reqId}/reject` `{reason:"Vượt ngân sách"}` | Khoản chuyển `REJECTED`, `rejectionReason = "Vượt ngân sách"` | | todo |
| TC-07 | AC7 — Given đã nhận 2.000.000 đ When tôi nộp quyết toán 1.200.000 đ + 650.000 đ kèm ảnh hoá đơn Then khoản "Chờ xác nhận quyết toán", chênh lệch "Hoàn lại 150.000 đ" | positive | integration + component | Khoản `DISBURSED` `2.000.000` | Tải 2 chứng từ PNG/PDF → PUT `/advances/{id}/settlement` | Trạng thái `PENDING_CONFIRMATION`, `totalSpent=1850000`, `differenceAmount=150000` | | todo |
| TC-08 | AC8 — Given quyết toán hoàn lại 150.000 đ When HR xác nhận đã nhận lại tiền Then khoản "Đã quyết toán" và không sửa được nữa | positive + state | integration | Khoản `PENDING_CONFIRMATION` hoàn lại 150.000 | POST `/advances/{id}/settlement/confirm` → thử PUT `/settlement` sau đó | Trạng thái `SETTLED`, người đề nghị nhận email đã quyết toán; sửa tiếp trả 409 `ADVANCE_INVALID_STATE` | | todo |
| TC-09 | AC9 — Given đã nhận 2.000.000 đ, chi 2.300.000 đ When HR xác nhận và ghi đã chi bù 300.000 đ Then khoản "Đã quyết toán", chênh lệch "Chi bù 300.000 đ" | positive | integration | Khoản `PENDING_CONFIRMATION` chi 2.300.000 | POST `/advances/{id}/settlement/confirm` `{method:BANK_TRANSFER}` | Trạng thái `SETTLED`, `differenceAmount=-300000`, email đã quyết toán | | todo |
| TC-10 | AC10 — Given một dòng không có chứng từ và không có lý do When tôi nộp quyết toán Then báo lỗi ở dòng đó (negative) | negative | unit + integration | Khoản `DISBURSED` | PUT `/advances/{id}/settlement` có dòng thứ 2 thiếu cả `receiptAttachmentId` và `noReceiptReason` | 422 `ADVANCE_RECEIPT_OR_REASON_REQUIRED` (`line=2`); có lý do không chứng từ thì hợp lệ | | todo |
| TC-11 | AC11 — Given HR trả quyết toán về với lý do "Thiếu hoá đơn đỏ" When tôi mở khoản tạm ứng Then thấy lý do, sửa và nộp lại được | positive | integration + component | Khoản `PENDING_CONFIRMATION` | HR POST `/settlement/return` `{reason:"Thiếu hoá đơn đỏ"}` → nhân viên sửa dòng và nộp lại | Về `DISBURSED`, `returnReason="Thiếu hoá đơn đỏ"`, nhân viên nhận email trả về, nộp lại thành công | | todo |
| TC-12 | AC12 — Given dòng "Máy in Canon LBP 2900, 3.500.000 đ, 06/01" When HR bấm "Tạo tài sản" và lưu Then tài sản mới có tên, giá trị, ngày mua điền sẵn và liên kết với dòng đó | positive + negative | integration + component | Khoản có dòng thiết bị chưa có `assetId`; HR có `ADVANCES:UPDATE` + `ASSETS:CREATE` | Mở modal tạo tài sản (điền sẵn tên, giá trị, ngày mua), chọn loại → POST `/settlement-lines/{lineId}/asset` | 201, tạo tài sản mới có `sourceRef="advance-line:<lineId>"`, dòng ghi `assetId`/`assetCode`; tạo lần 2 cùng dòng → 409 | | todo |
| TC-13 | AC13 — Given HR mở "Tạm ứng chưa quyết toán" When lọc theo người đề nghị Then thấy số đã chi, hạn quyết toán và nhãn "Quá hạn" với khoản quá hạn | positive | integration + component | 1 khoản quá hạn (`settlementDueDate < today`), 1 khoản trong hạn | GET `/companies/{id}/advances?unsettledOnly=true&submitterEmployeeId=...` | Trả về đúng khoản chưa quyết toán của người đó, khoản quá hạn có `overdue=true` (nhãn "Quá hạn") | | todo |
| TC-14 | AC14 — Given nhân viên không phải người đề nghị và không có quyền Tạm ứng When gọi API xem khoản tạm ứng Then bị từ chối 403 (negative) | security | integration | Khoản của nhân viên A | Nhân viên B (không quyền / ngoài phạm vi), HR công ty khác gọi GET `/advances/{id}` | 403 (cùng công ty), 404 (công ty khác — RLS), 401 (chưa đăng nhập) | | todo |
| TC-15 | Biên & định dạng chứng từ: file > 10 MB, sai định dạng (.exe), ClamAV lỗi (fail-closed) | boundary + external | integration | Khoản `DISBURSED` | POST `/advances/{id}/receipts` với file 11 MB, file giả PNG, `VirusScannerPort` ném `DOC_VIRUS_SCAN_UNAVAILABLE` | 400 `DOC_FILE_TOO_LARGE` / `DOC_UNSUPPORTED_TYPE`, 503 `DOC_VIRUS_SCAN_UNAVAILABLE` | | todo |
| TC-16 | Cảnh báo còn khoản chưa quyết toán vẫn cho gửi mới | positive | integration + component | Nhân viên đang có 1 khoản `DISBURSED` | GET `/advances/unsettled-summary` + POST `/advances` | `unsettledCount=1`, UI hiện cảnh báo nhưng vẫn gửi đề nghị mới thành công | | todo |
| TC-17 | Cấu hình hạn quyết toán theo công ty + chặn gửi trực tiếp `ADVANCE_PURCHASE` qua `/requests` | positive + negative | integration | — | PUT `/advance-settings` `{settlementDays:30}`; POST `/requests` chọn `ADVANCE_PURCHASE` | Settings lưu `30` (version check 409); gửi thẳng qua `/requests` bị từ chối 422 | | todo |
| TC-18 | Luồng chuyển trạng thái thuần & tính chênh lệch | state | unit | — | Mọi cặp trạng thái × thao tác trong `AdvanceRules` | Chỉ hợp lệ theo BR-45 | | todo |
| TC-19 | Kiến trúc module & URL frontend | regression | unit | — | `ModularityTest`, `ArchitectureTest`, `paths.test.ts`, `layout.test.tsx` | `advance` chỉ phụ thuộc 8 module được khai trong `modules.md`; URL hợp lệ | | todo |
| TC-20 | Giao diện danh sách, chi tiết, nộp quyết toán, tạo tài sản và quyền thao tác | positive + security | component | MSW mock API | Render `AdvanceListPage`, `AdvanceDetailPage` với quyền Nhân viên vs HR | Đủ 4 trạng thái UI (empty/loading/error/success), khoá nút khi gửi, tạo tài sản điền sẵn | | todo |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** `requestedAmount >= 1`, `settlementDays` trong `1..365`, tối đa 50 dòng/quyết toán, file chứng từ `<= 10 MB`, độ dài `purpose <= 500`, `description <= 300`, `reason <= 500`.
- [x] **Validation (Negative):** Số tiền `0`/âm, mục đích trống (TC-03), dòng thiếu cả chứng từ và lý do (TC-10), file sai magic bytes (TC-15), gửi trực tiếp `ADVANCE_PURCHASE` ở `/requests` (TC-17).
- [x] **Security & Authorization:** 401 khi chưa đăng nhập, 403 người khác xem/huỷ/chi/trả về/xác nhận không đủ quyền, 404 công ty khác qua RLS (TC-14), tạo tài sản cần cả `ASSETS:CREATE` (TC-12).
- [x] **State & Business Rules:** Không huỷ sau khi đã chi (TC-04), không sửa sau `SETTLED` (TC-08), không tạo 2 tài sản từ 1 dòng (TC-12), ma trận trạng thái thuần (TC-18).
- [x] **Concurrency & Idempotency:** Khoá dòng `PESSIMISTIC_WRITE` + `@Version` chống duyệt/huỷ hoặc chi/xác nhận đồng thời; atomic upsert `adv_code_counter` sinh mã `TU-YYYY-NNNN` không trùng; xử lý `RequestDecided` idempotent.
- [x] **External Failures:** ClamAV tắt → từ chối tải chứng từ fail-closed `503` (TC-15); SMTP lỗi → outbox giữ sự kiện thử lại sau commit.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
