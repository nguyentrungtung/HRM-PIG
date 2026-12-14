---
task: TASK-060
title: Tài sản: danh mục, in tem QR, người giữ và lịch sử
change: 
updated: 2026-12-13
---
# Test cases — TASK-060 Tài sản: danh mục, in tem QR, người giữ và lịch sử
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
| TC-01 | AC1 — Given tôi thêm laptop loại "Laptop" (tiền tố "LT") serial "SN123" để trống mã When lưu Then tài sản có mã "LT-0001" và trạng thái Trong kho | positive | integration | Loại "Laptop" tiền tố LT, chưa có tài sản | POST /assets không có code | 201, code=LT-0001, status IN_STOCK; tài sản thứ hai LT-0002 | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::createsWithGeneratedCode | pass |
| TC-02 | AC2 — Given đã có mã "LT-0001" trong công ty When tôi thêm hoặc sửa tài sản thành mã "LT-0001" Then hệ thống báo trùng mã (negative) | negative | integration | Đã có LT-0001 | POST /assets code="lt-0001"; PUT tài sản khác code=LT-0001 | 409 ASSET_CODE_TAKEN (không phân biệt hoa thường) | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::rejectsDuplicateCode | pass |
| TC-03 | AC3 — Given "LT-0001" đang có người giữ When tôi thanh lý Then hệ thống từ chối, yêu cầu thu hồi trước (negative) | state | unit + integration | LT-0001 IN_USE, có người giữ | POST /assets/{id}/status DISPOSED | 409 ASSET_HELD; IN_STOCK/BROKEN → DISPOSED được — cũng kiểm ở `backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::rejectsDisposeWhileHeld` | backend/src/test/java/vn/hrmpig/asset/internal/service/AssetRulesTest.java::disposeRequiresNoHolder | pass |
| TC-04 | AC4 — Given tôi chọn 30 tài sản When bấm "In tem" Then trang in A4 có 30 tem, mỗi tem có QR, mã và tên ngắn | positive | component | 30 tài sản đã chọn | Mở /assets/labels?ids=… (30 id) | 30 tem, mỗi tem có QR (URL /assets/{id}), mã, tên ngắn; 24 tem/trang A4 | frontend/src/features/asset/__tests__/asset.test.tsx::printsOneLabelPerSelectedAsset | pass |
| TC-05 | AC5 — Given tôi có quyền xem tài sản When mở đường dẫn trong QR của "LT-0001" Then thấy trang chi tiết "LT-0001" | positive | integration + component | HR có ASSETS:VIEW cùng công ty | GET /assets/{id}; mở /assets/{id} | 200 + trang chi tiết LT-0001 — cũng kiểm ở `frontend/src/features/asset/__tests__/asset.test.tsx::rendersAssetDetail` | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::showsAssetToViewer | pass |
| TC-06 | AC6 — Given người dùng không có quyền xem tài sản của công ty đó When mở đường dẫn trong QR Then hệ thống không hiện thông tin tài sản (negative) | security | integration + component | Nhân viên không có ASSETS:VIEW; HR công ty khác | GET /assets/{id} | 403 (cùng công ty) / 404 (công ty khác, RLS); trang hiện "Không có quyền xem tài sản" — cũng kiểm ở `frontend/src/features/asset/__tests__/asset.test.tsx::showsNoAccessOnForbidden` | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::hidesAssetWithoutPermission | pass |
| TC-07 | AC7 — Given "LT-0001" Trong kho When tôi giao cho nhân viên X Then tài sản Đang dùng, người giữ là X và lịch sử có dòng giao (ngày, người thao tác) | positive | integration | LT-0001 IN_STOCK, nhân viên X cùng công ty | POST /assets/{id}/assignment {employeeId:X} | IN_USE, holder=X, event ASSIGNED (ngày, actor) | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::assignsToEmployeeAndLogsEvent | pass |
| TC-08 | AC8 — Given "LT-0001" đang do X giữ When tôi giao cho Y mà chưa thu hồi Then hệ thống từ chối (negative) | state | unit + integration | LT-0001 do X giữ | POST assignment {employeeId:Y} | 409 ASSET_NOT_IN_STOCK — cũng kiểm ở `backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::rejectsAssignWhileHeld` | backend/src/test/java/vn/hrmpig/asset/internal/service/AssetRulesTest.java::assignRequiresInStock | pass |
| TC-09 | AC9 — Given tôi thu hồi "LT-0001" với tình trạng Hỏng When lưu Then tài sản Hỏng, không còn người giữ và lịch sử có dòng thu hồi | state | integration | LT-0001 do X giữ | POST /assets/{id}/return {condition:BROKEN} | BROKEN, holder=null, event RETURNED condition BROKEN | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::returnsAsBroken | pass |
| TC-10 | AC10 — Given máy chiếu "MC-0002" When tôi đặt vị trí "Phòng họp tầng 3" thuộc đơn vị Văn phòng Then tài sản Đang dùng tại vị trí đó | positive | integration | MC-0002 IN_STOCK, đơn vị Văn phòng | POST assignment {unitId, locationNote:"Phòng họp tầng 3"} | IN_USE, location unit + note, không holder | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::placesAtLocation | pass |
| TC-11 | AC11 — Given X đang giữ 2 tài sản When X mở "Tài sản của tôi" Then thấy đúng 2 tài sản đó, chỉ xem | positive | integration + component | X giữ 2 tài sản, Y giữ 1 | X gọi GET /assets/mine | đúng 2 tài sản, không có nút sửa — cũng kiểm ở `frontend/src/features/asset/__tests__/asset.test.tsx::myAssetsIsReadOnly` | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::listsOnlyMyAssets | pass |
| TC-12 | AC12 — Given HR công ty A When gọi API danh sách tài sản Then không thấy tài sản của công ty B (negative, RLS) | security | integration | Tài sản ở công ty A và B | HR công ty A gọi GET /assets | chỉ tài sản công ty A | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::isolatesCompanies | pass |
| TC-13 | Biên: mã ≤ 40 ký tự, tiền tố 2–6 chữ hoa/số; giá trị ≥ 0; tên trống | boundary | integration | — | POST /assets với tên trống, giá trị âm; POST /asset-types tiền tố "l" | 400 lỗi theo trường | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::validatesFields | pass |
| TC-14 | Hai HR tạo tài sản cùng loại cùng lúc | concurrency | integration | Loại LT | 2 POST song song không có code | hai mã khác nhau LT-0001, LT-0002 (khoá dòng loại) | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::generatesUniqueCodesConcurrently | pass |
| TC-15 | Lịch sử chỉ thêm | state | integration | Có event | UPDATE/DELETE ast_asset_event bằng SQL | bị trigger chặn | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::eventsAreAppendOnly | pass |
| TC-16 | Ảnh tài sản qua AttachmentFacade | positive/negative | integration | — | PUT /assets/<built-in function id>/photo ảnh PNG; file .exe đổi đuôi; file nhiễm virus | 200 + GET ảnh; 400 FILE_TYPE; 422 virus | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::storesPhotoThroughAttachments | pass |
| TC-17 | Chuyển trạng thái | state | unit | — | mọi cặp trạng thái × hành động | chỉ cặp hợp lệ của BR-31 qua | backend/src/test/java/vn/hrmpig/asset/internal/service/AssetRulesTest.java::transitionsFollowBr31 | pass |
| TC-18 | Kiến trúc module | regression | unit | — | ModularityTest / ArchitectureTest | `asset` chỉ phụ thuộc shared, audit, organization, identity, employee, document | backend/src/test/java/vn/hrmpig/ArchitectureTest.java | pass |
| TC-19 | Tìm kiếm theo chữ: `\`, `%`, `_` là ký tự thường, không phải ký tự đại diện | negative/regression | integration | 2 tài sản, 1 có tên "100% mới", serial `C:\SN_1` | GET /assets?q=`\` · `100%` · `_1` · `c:\sn` | 200, đúng 1 kết quả mỗi lần (không lỗi 500) | backend/src/test/java/vn/hrmpig/asset/AssetIntegrationTest.java::searchesWithLiteralText | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [x] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [x] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [x] **Concurrency & Idempotency:** (TC-14 khoá dòng loại; version cho sửa đồng thời) Duplicate submission handling, concurrency lock / optimistic lock.
- [x] **External Failures:** (TC-16: ClamAV không chạy → từ chối, fail-closed như giấy tờ) Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
