---
task: TASK-028
title: Gửi đơn và theo dõi trạng thái + Duyệt hoặc từ chối đơn
change: 
updated: 2026-12-11
---
# Test cases — TASK-028 Gửi đơn và theo dõi trạng thái + Duyệt hoặc từ chối đơn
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
| TC-01 | AC1 — còn 8 ngày phép, gửi đơn nghỉ phép năm 2 ngày → Chờ duyệt, bước 1 có người duyệt, phát RequestSubmitted | positive | integration | nhân viên có quản lý trực tiếp; quỹ phép mặc định 12, đã dùng 4 | POST /companies/{id}/requests ANNUAL_LEAVE days=2 | 201, status PENDING, bước 1 PENDING kèm người duyệt, sự kiện RequestSubmitted có tài khoản người duyệt | backend/src/test/java/vn/hrmpig/workflow/RequestSubmitIntegrationTest.java::submitsLeaveWithinBalance | todo |
| TC-02 | AC2 — còn 1 ngày phép, gửi 2 ngày → 422 "Còn 1 ngày phép" | negative | integration | đã dùng 11/12 | POST days=2 | 422 WORKFLOW_LEAVE_EXCEEDED, thông điệp có số còn lại, không tạo đơn | backend/src/test/java/vn/hrmpig/workflow/RequestSubmitIntegrationTest.java::refusesLeaveOverBalance | todo |
| TC-03 | AC2 biên — đúng bằng số còn lại thì gửi được; nghỉ không lương không giới hạn | boundary | integration | còn 2 ngày | POST days=2 phép năm; days=30 nghỉ không lương | cả hai 201 | backend/src/test/java/vn/hrmpig/workflow/RequestSubmitIntegrationTest.java::leaveBoundaryAndUnpaid | todo |
| TC-04 | AC3 — kỳ công đã chốt → 422, báo liên hệ HR | negative | unit | PeriodLockPort giả báo đã khoá tháng 3 | gửi đơn có ngày trong tháng 3 | 422 WORKFLOW_PERIOD_LOCKED, không lưu đơn | backend/src/test/java/vn/hrmpig/workflow/internal/service/RequestSubmitServiceTest.java::refusesLockedPeriod | todo |
| TC-05 | Kiểm giá trị trường: thiếu trường bắt buộc, sai kiểu số / ngày, ngày đến trước ngày đi, lựa chọn ngoài danh sách, số ngày không bội số 0,5, loại đơn ngừng dùng | negative | integration | loại đơn có đủ kiểu trường | POST từng giá trị sai | 400 / 422 chỉ rõ trường | backend/src/test/java/vn/hrmpig/workflow/RequestSubmitIntegrationTest.java::validatesFieldValues | todo |
| TC-06 | Không xác định được người duyệt (bước UNASSIGNED) → không gửi được | negative | integration | công ty không có HR có quyền duyệt | POST | 422 WORKFLOW_NO_APPROVER | backend/src/test/java/vn/hrmpig/workflow/RequestSubmitIntegrationTest.java::refusesWhenNoApprover | todo |
| TC-07 | Bước điều kiện bị bỏ qua: số ngày ≤ 3 chỉ qua bước 1; mọi bước bị bỏ qua thì duyệt ngay | state | unit | luồng 2 bước, bước 2 điều kiện days > 3 | gửi days=2 / điều kiện loại hết bước | bước 2 SKIPPED, đơn PENDING; trường hợp mọi bước bỏ qua đơn APPROVED | backend/src/test/java/vn/hrmpig/workflow/internal/service/RequestSubmitServiceTest.java::skipsConditionalSteps | todo |
| TC-08 | Ảnh chụp luồng: đổi quản lý hoặc đổi cấu hình loại đơn sau khi gửi không đổi người duyệt và nhãn trường của đơn | state | integration | đơn đang chờ | PUT loại đơn, đổi managerId; GET đơn | luồng và giá trị giữ như lúc gửi | backend/src/test/java/vn/hrmpig/workflow/RequestSubmitIntegrationTest.java::keepsSnapshotAfterConfigChange | todo |
| TC-09 | AC4 — người gửi huỷ đơn chưa duyệt xong → Đã huỷ, biến mất khỏi hộp chờ duyệt | positive | integration | đơn PENDING | POST /requests/{id}/cancel; GET pending-approval của người duyệt | 200 CANCELLED; hộp chờ không còn đơn | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::submitterCancelsOpenRequest | todo |
| TC-10 | Huỷ: người khác huỷ → 403; đơn đã duyệt / từ chối / huỷ rồi → 409 | negative | integration | đơn APPROVED và đơn của người khác | POST cancel | 403; 409 | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::refusesInvalidCancel | todo |
| TC-11 | AC5 — duyệt bước cuối phép năm 2 ngày → APPROVED, quỹ phép giảm 2, phát RequestDecided | positive | integration | đơn ở bước cuối giao cho người duyệt | POST /requests/{id}/approve | 200 APPROVED; quỹ còn lại giảm 2; sự kiện RequestDecided tới người gửi | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::finalApprovalDeductsLeave | todo |
| TC-12 | Duyệt nhiều bước: duyệt bước 1 thì đơn IN_REVIEW và bước 2 PENDING, chưa trừ phép | state | integration | luồng 2 bước | duyệt bước 1 | IN_REVIEW; quỹ phép chưa đổi | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::approvesStepByStep | todo |
| TC-13 | Nghỉ không lương và loại khác được duyệt không trừ phép | state | integration | đơn UNPAID_LEAVE | duyệt | APPROVED; quỹ phép không đổi | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::nonAnnualLeaveDoesNotDeduct | todo |
| TC-14 | HR công ty: một người trong danh sách duyệt là đủ | positive | integration | bước COMPANY_HR có hai người | một người duyệt | bước APPROVED; người thứ hai không còn thấy đơn | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::oneCompanyHrIsEnough | todo |
| TC-15 | AC6 — từ chối không có lý do (trống hoặc chỉ khoảng trắng, hoặc > 500 ký tự) bị chặn | negative | integration | đơn đang chờ | POST reject reason rỗng / 501 ký tự | 400, đơn vẫn chờ | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::rejectNeedsReason | todo |
| TC-16 | Từ chối có lý do → REJECTED, người gửi nhận RequestDecided, không trừ phép | positive | integration | đơn đang chờ | POST reject reason hợp lệ | 200 REJECTED; quỹ phép không đổi | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::rejectsWithReason | todo |
| TC-17 | AC7 — đơn không giao cho tôi → 403 "Không có quyền" (kể cả người có REQUESTS:APPROVE ở công ty khác) | security | integration | đơn giao người A; tài khoản B cùng công ty; tài khoản C công ty khác | B và C gọi approve / reject | B 403; C 404 (RLS) | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::strangerCannotDecide | todo |
| TC-18 | Duyệt hoặc từ chối đơn đã có quyết định → 409; không đổi gì | state | integration | đơn APPROVED | approve lần hai | 409; không trừ phép lần hai | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::decidedRequestIsFinal | todo |
| TC-19 | Hai người cùng duyệt / duyệt trong lúc người gửi huỷ: chỉ một thao tác thắng, phép chỉ trừ một lần | concurrency | integration | đơn bước cuối, hai người duyệt đồng thời | hai luồng cùng approve | một 200, một 409; quỹ phép giảm đúng một lần | backend/src/test/java/vn/hrmpig/workflow/RequestDecisionIntegrationTest.java::concurrentDecisionsDeductOnce | todo |
| TC-20 | Gửi đơn thiếu quyền REQUESTS:CREATE hoặc người gọi không phải nhân viên đang làm của công ty → 403 / 422 | security | integration | tài khoản không có quyền; nhân viên đã nghỉ việc | POST | 403; 422 WORKFLOW_INVALID_EMPLOYEE | backend/src/test/java/vn/hrmpig/workflow/RequestSubmitIntegrationTest.java::submitNeedsRightAndEmployee | todo |
| TC-21 | Đọc đơn: người gửi, người được giao, REQUESTS:VIEW thấy; người khác cùng công ty 403; công ty khác 404 | security | integration | 3 vai trò + 1 công ty khác | GET /requests/{id} | 200 / 200 / 200 / 403 / 404 | backend/src/test/java/vn/hrmpig/workflow/RequestQueryIntegrationTest.java::readAccessIsScoped | todo |
| TC-22 | Danh sách "Đơn của tôi" lọc theo trạng thái, phân trang 20, chỉ đơn của mình | positive | integration | 25 đơn nhiều trạng thái | GET mine?status=&page= | đúng trang, tổng, thứ tự mới nhất trước | backend/src/test/java/vn/hrmpig/workflow/RequestQueryIntegrationTest.java::listsMineWithPaging | todo |
| TC-23 | Hộp "Chờ tôi duyệt": chỉ bước đang PENDING giao cho tôi, kèm quỹ phép còn lại của người gửi | positive | integration | đơn bước 1 và bước 2 của nhiều người | GET pending-approval | chỉ đơn đang tới lượt tôi; có số phép còn lại | backend/src/test/java/vn/hrmpig/workflow/RequestQueryIntegrationTest.java::pendingApprovalsAreMine | todo |
| TC-24 | Tách dữ liệu công ty: đơn công ty khác không thấy, không duyệt được | security | integration | hai công ty | gọi mọi endpoint chéo công ty | 404 / rỗng | backend/src/test/java/vn/hrmpig/workflow/RequestQueryIntegrationTest.java::companyIsolation | todo |
| TC-25 | Quỹ phép mặc định: chưa có dòng thì 12 ngày; trừ lần đầu tạo dòng; tách theo năm | unit | unit | LeaveBalanceDefault | remaining / deduct nhiều năm | 12 − đã dùng; năm khác độc lập | backend/src/test/java/vn/hrmpig/workflow/internal/service/LeaveBalanceDefaultTest.java::defaultsToTwelveDays | todo |
| TC-26 | UI: tạo đơn — form dựng từ trường loại đơn, hiện luồng dự kiến, gửi thành công có toast | positive | component | MSW: loại đơn, route-preview, POST | chọn loại, điền, Gửi | gửi đúng body; toast; chuyển tới chi tiết | frontend/src/features/workflow/__tests__/requests.test.tsx::creates a request from the type fields | todo |
| TC-27 | UI: gửi đơn bị 422 vượt quỹ phép hiện "Còn N ngày phép" ngay trên form | negative | component | MSW trả 422 WORKFLOW_LEAVE_EXCEEDED | Gửi | banner / lỗi trường hiện thông điệp, không chuyển trang | frontend/src/features/workflow/__tests__/requests.test.tsx::shows the remaining leave when over balance | todo |
| TC-28 | UI: Đơn của tôi — lọc trạng thái, Huỷ có xác nhận, danh sách cập nhật tại chỗ | positive | component | MSW | lọc, bấm Huỷ, xác nhận | gọi cancel; đơn thành Đã huỷ | frontend/src/features/workflow/__tests__/requests.test.tsx::lists my requests and cancels | todo |
| TC-29 | UI: Chi tiết đơn — dòng thời gian Gửi → Bước 1 (Đã duyệt) → Bước 2 (Đang chờ) | positive | component | MSW đơn IN_REVIEW | mở /requests/:id | hiển thị đúng trạng thái từng bước và người duyệt | frontend/src/features/workflow/__tests__/requests.test.tsx::shows the approval timeline | todo |
| TC-30 | UI: Chờ tôi duyệt — Duyệt; Từ chối bắt buộc nhập lý do | positive | component | MSW | bấm Duyệt; bấm Từ chối để trống rồi nhập lý do | Duyệt gọi approve; Từ chối chặn khi trống, gửi khi có lý do | frontend/src/features/workflow/__tests__/requests.test.tsx::approves and rejects with a reason | todo |
| TC-31 | UI: nhân viên không có quyền duyệt không thấy mục "Chờ tôi duyệt" | security | component | quyền chỉ REQUESTS:CREATE | mở layout | không có mục menu | frontend/src/features/workflow/__tests__/requests.test.tsx::hides approvals menu without approve right | todo |
| TC-32 | Dữ liệu mẫu dev có đơn nghỉ phép chờ "quanly" duyệt | positive | integration | DB trống, seed bật | chạy seed | có đơn PENDING giao đúng người | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedIntegrationTest.java::seededRequestWaitsForManager | todo |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** số ngày 0 / 0,5 / bằng quỹ còn lại / vượt 0,5; lý do 500 và 501 ký tự; 30 trường, 10 bước.
- [ ] **Validation (Negative):** thiếu trường bắt buộc, sai kiểu, ngày đảo ngược, lựa chọn ngoài danh sách.
- [ ] **Security & Authorization:** 401, 403, đơn của người khác, đơn công ty khác (RLS).
- [ ] **State & Business Rules:** duyệt đơn đã quyết, huỷ đơn đã duyệt, kỳ công đã chốt, vượt quỹ phép.
- [ ] **Concurrency & Idempotency:** hai người duyệt đồng thời, duyệt khi đang huỷ, bấm hai lần.
- [ ] **External Failures:** n/a — chưa gọi dịch vụ ngoài; sự kiện outbox thử lại theo ADR-0005.

## Run
`.agent/scripts/kit-run test` (backend: `RequestSubmitIntegrationTest`, `RequestSubmitServiceTest`, `RequestDecisionIntegrationTest`, `RequestQueryIntegrationTest`, `LeaveBalanceDefaultTest`, `DevSeedIntegrationTest`; frontend: `requests.test.tsx`).
