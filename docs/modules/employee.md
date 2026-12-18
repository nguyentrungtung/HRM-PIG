---
title: Module employee — hồ sơ nhân sự
category: reference
status: draft
owner: backend
updated: 2026-12-16
---
# Module employee — hồ sơ nhân sự

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Tạo, sửa, xem hồ sơ nhân sự cơ bản; nhân viên xem hồ sơ của mình; nhập hồ sơ hàng loạt từ Excel; hợp đồng lao động và
nhắc hết hạn; trường tuỳ chỉnh; quá trình công tác (điều chuyển trong công ty, kiêm nhiệm). Đã làm: US-02 (AC1–AC9),
US-05 — TASK-017; US-06, US-07 — TASK-021; US-03, US-04 — TASK-018; nghỉ việc (US-50, BR-41) — TASK-023 (gộp TASK-058), TASK-078.
Chưa làm: nhập hợp đồng đầu kỳ (TASK-036); thông báo trong ứng dụng cho hợp đồng sắp hết hạn (TASK-030 nghe sự kiện
`ContractExpiring`); điều chuyển sang công ty khác (ngoài phạm vi TASK-018 Q1).

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/employee/` (`internal/{controller,service,repository,entity,dto}`) |
| Frontend | `frontend/src/features/employee/` — `/employees`, `/employees/new`, `/employees/imports`, `/employees/custom-fields`, `/employees/reidentify`, `/employees/:id` (tab Quá trình công tác, Hợp đồng), `/contracts/expiring`, `/me`; và `frontend/src/features/organization/` — `/directory` (danh bạ nội bộ toàn tập đoàn, US-28) |
| Migration | `V202612102000__employee.sql`, `V202612122200__attendance_punches_and_import.sql`, `V202612131000__employee_add_contracts.sql`, `V202612131100__employee_add_import_jobs.sql`, `V202612132300__employee_add_custom_fields.sql`, `V202612140900__employee_add_assignments.sql`, `V202612151010__employee_add_leaving.sql`, `V202612161100__enable_unaccent.sql`, `V202612162100__employee_pseudonymization.sql` |
| Test | `EmployeeIntegrationTest`, `EmployeeImportIntegrationTest`, `ContractIntegrationTest`, `EmployeeSheetParserTest`, `ContractRulesTest`, `CustomFieldIntegrationTest`, `AssignmentIntegrationTest`, `EmployeeLeavingIntegrationTest`, `ReidCipherTest`, `PseudonymizationIntegrationTest`, `ReidentificationIntegrationTest`, `DirectoryServiceTest`, `DirectoryAndOrgChartIntegrationTest`, `EmployeeLeaving.test.tsx`, `employee.test.tsx`, `employeeImport.test.tsx`, `contracts.test.tsx`, `customFields.test.tsx`, `assignments.test.tsx`, `reidentify.test.tsx`, `directory.test.tsx`; ca kiểm thử `docs/qa/TASK-017.md`, `docs/qa/TASK-021.md`, `docs/qa/TASK-018.md`, `docs/qa/TASK-042.md`, `docs/qa/TASK-073.md` |

## Dữ liệu
Bảng `emp_employee`, `emp_dependent`, `emp_education`, `emp_code_counter`, `emp_contract`, `emp_import_job`,
`emp_custom_field`, `emp_assignment`, `emp_privacy_settings`, `emp_reidentification` — chi tiết cột, ERD: [data-model](../architecture/data-model.md).
Mọi bảng có RLS theo `group_id`/`company_id` (ADR-0003).

| Ràng buộc | Cách làm | Lỗi trả về |
|---|---|---|
| Mã NV = tiền tố công ty + 5 chữ số, không sửa (BR-04) | `emp_code_counter` khoá dòng khi cấp số (`EmployeeKeys.nextCode`) | — |
| CCCD duy nhất toàn tập đoàn với hồ sơ đang làm việc (BR-04) | chỉ mục HMAC `national_id_hash`, unique có điều kiện `status = 'ACTIVE'` | 409 `NATIONAL_ID_EXISTS` |
| Email duy nhất trong tập đoàn | unique `(group_id, lower(email))` | 409 `EMAIL_EXISTS` |
| Mã chấm công duy nhất theo công ty (khi khác null) | partial unique `(company_id, lower(attendance_code))` | 409 `EMPLOYEE_ATTENDANCE_CODE_EXISTS` |
| Một tài khoản ↔ một hồ sơ | unique `account_id` | 409 `ACCOUNT_LINKED` |
| Đơn vị thuộc công ty của hồ sơ | `EmployeeGuard.checkUnit` | 422 `INVALID_UNIT` |
| Quản lý trực tiếp (`manager_id`, TASK-026 Q1): nhân viên **đang làm** của **cùng công ty**, không phải chính hồ sơ; bỏ trống = trưởng đơn vị duyệt. Kiểm khi tạo và khi điều chuyển | `EmployeeService.checkManager`, `PostRules.check` | 422 `EMPLOYEE_INVALID_MANAGER` |
| Không đổi công ty bằng sửa hồ sơ | `EmployeeService.update` | 422 `COMPANY_CHANGE` |
| Đơn vị, chức danh, quản lý trực tiếp chỉ đổi bằng **điều chuyển** (FR-05); sửa hồ sơ gửi giá trị khác → từ chối | `EmployeeService.checkSamePost` | 422 `EMPLOYEE_TRANSFER_REQUIRED` |
| Đổi ngày vào làm kéo theo ngày bắt đầu vị trí đầu tiên; phải trước lần điều chuyển đầu | `AssignmentService.followHireDate` | 422 `EMPLOYEE_TRANSFER_DATE` |
| Giá trị trường tuỳ chỉnh đúng kiểu, đủ trường bắt buộc (kiểm khi lưu form; nhập Excel không kiểm bắt buộc) | `CustomValues.check` | 422 `EMPLOYEE_CUSTOM_VALUE` + `errors[].field = customValues.<id>` |
| Sửa trên bản cũ | `version` khoá lạc quan (`StaleEdits.check`) | 409 |
| Ngày làm việc cuối không trước ngày vào làm; lý do bắt buộc ≤ 500 ký tự | `EmployeeService.recordLeaving`, `LeavingRequest` | 422 `EMPLOYEE_LEAVING_INVALID` / 400 |
| Ghi nhận, đổi hoặc huỷ nghỉ việc chỉ khi hồ sơ còn `ACTIVE` | `EmployeeService.forLeaving` | 409 `EMPLOYEE_LEAVING_NOT_CANCELLABLE` |
| Hồ sơ đã bút danh hoá không cho sửa hoặc ghi nhận nghỉ việc lại | `EmployeeService.update`, `forLeaving` | 409 `EMPLOYEE_PSEUDONYMIZED` |
| Cấu hình số năm bút danh hoá (`1..100`) và tra lại danh tính (`reason` ≥ 10 ký tự) | `PrivacySettingsController`, `ReidentificationService` | 400 / 403 / 404 |

Trường bắt buộc/tuỳ chọn và giới hạn độ dài: BR-07, chi tiết trong `EmployeeRequest` và TASK-017 §2 (Q4).

## Dữ liệu nhạy cảm (BR-03, ADR-0013)
- CCCD, MST, số BHXH, STK, MST người phụ thuộc: mã hoá AES-256-GCM trong ứng dụng (`shared/crypto/FieldCipher`,
  `EncryptedStringConverter`); khoá `APP_FIELD_ENC_KEY`, chỉ mục HMAC `APP_FIELD_HMAC_KEY`.
- Người không có quyền xem đầy đủ nhận dạng che: che ít nhất một nửa ký tự, tối đa hiện 4 số cuối (`EmployeeMapper.mask`).
- Thấy đầy đủ khi: có `SENSITIVE:VIEW` trong công ty của hồ sơ, **hoặc** là chủ hồ sơ (tài khoản đã liên kết).
- **Sửa hồ sơ cần quyền xem đầy đủ** — người chỉ thấy dạng che không được ghi đè giá trị nhạy cảm (403).

## API
Hợp đồng: tag `employee` trong [openapi.yaml](../api/openapi.yaml).

| Endpoint | Quyền |
|---|---|
| `GET /api/v1/employees` (lọc `companyId`, `unitId` gồm con, `status`, `q` theo tên/mã; phân trang) | chỉ trả các dòng thoả `EMPLOYEES:VIEW` trong công ty **và** phạm vi dữ liệu |
| `POST /api/v1/employees` | `EMPLOYEES:CREATE` trong công ty + đơn vị nằm trong phạm vi |
| `GET /api/v1/employees/{id}` | `EMPLOYEES:VIEW` + phạm vi; ngoài phạm vi → 403 |
| `PUT /api/v1/employees/{id}` | `EMPLOYEES:UPDATE` + phạm vi (cả đơn vị cũ và mới) + quyền xem nhạy cảm |
| `GET /api/v1/employees/me` | chỉ cần đăng nhập; chưa liên kết hồ sơ → 404 `PROFILE_NOT_LINKED` |
| `GET /api/v1/employees/custom-fields?companyId=` | `EMPLOYEES:VIEW` trong công ty |
| `POST /api/v1/employees/custom-fields`, `PUT`/`DELETE /api/v1/employees/custom-fields/{id}` | `EMPLOYEES:UPDATE` trong công ty |
| `GET /api/v1/employees/me/custom-fields`, `GET /api/v1/employees/me/assignments` | chỉ cần đăng nhập (hồ sơ của mình) |
| `GET /api/v1/employees/{id}/assignments` | `EMPLOYEES:VIEW` + phạm vi |
| `POST /api/v1/employees/{id}/transfers`, `POST /api/v1/employees/{id}/concurrent-posts`, `PUT`/`DELETE /api/v1/assignments/{id}` | `EMPLOYEES:UPDATE` trên hồ sơ **và** đơn vị đích |
| `GET /api/v1/directory` (`q`, `companyId`, `unitId`, `includeSubunits`, `page`, `size`) | mọi người dùng đã đăng nhập (`isAuthenticated()`, BR-25, TASK-042); đọc toàn tập đoàn qua `TenantContext.wholeGroup` trong `REQUIRES_NEW` `readOnly = true`, chỉ trả `DirectoryEntry` công khai (không có `leavingOn` hay trường nhạy cảm), ẩn `TERMINATED` và `hireDate > hôm nay` (giờ VN), tìm tiếng Việt không dấu (`unaccent`), hỗ trợ `CONCURRENT` không trùng dòng |
| `GET/PUT /api/v1/companies/{companyId}/privacy-settings` | `PRIVACY:VIEW` (đọc) / `PRIVACY:UPDATE` (sửa `1..100` năm, chặn `SYSTEM_ADMIN`) |
| `POST /api/v1/employees/reidentify` (`{ pseudonym, reason }`) | chỉ `PRIVACY:VIEW` và **không** phải `SYSTEM_ADMIN` (`403` cho HR, `ADMIN` công ty, `SYSTEM_ADMIN`); trả `Cache-Control: no-store`, `ttlSeconds = 300`, ghi `audit_log` |

Quyền và phạm vi lấy từ `CallerAccess` của module identity, **luôn theo từng công ty** (không dùng tập quyền gộp).
Quản trị hệ thống thấy mọi hồ sơ.

## Nhập hồ sơ từ Excel (US-06, BR-08, NFR-06)
- File mẫu `GET /api/v1/employees/import-template`: sheet "Hồ sơ" (cột theo `ImportColumn`, cột bắt buộc có dấu `*`, ô định
  dạng Văn bản để giữ số 0 đầu) + sheet "Hướng dẫn". Đơn vị ghi theo **mã đơn vị**, quản lý theo **mã NV**; mã NV tự sinh.
  Không có người phụ thuộc/học vấn (nhiều dòng) — nhập sau trên form.
- `POST /api/v1/employees/imports?companyId=` (multipart, ≤ 10 MB, ≤ 5.000 dòng): cần `EMPLOYEES:CREATE`. Sai hàng tiêu đề →
  422 `EMPLOYEE_IMPORT_COLUMNS` + `missingColumns` ngay; file hỏng/rỗng/quá cỡ → 422 `EMPLOYEE_IMPORT_FILE`. Hợp lệ → 202 +
  bản ghi `emp_import_job` (QUEUED); sau commit `EmployeeImportRunner` (`@Async`) chạy **với SecurityContext của người tải
  lên** (quyền và RLS đều đọc từ đó).
- Runner: pha 1 kiểm mọi dòng — cùng `EmployeeRequest` + Bean Validation như form (`EmployeeRowMapper`), mã đơn vị/quản lý,
  phạm vi dữ liệu, trùng trong file (CCCD, email, mã chấm công), trùng với dữ liệu đã có (CCCD/email toàn tập đoàn — tra
  trong transaction riêng ngữ cảnh toàn tập đoàn; mã chấm công trong công ty). Có lỗi → FAILED, `errors` = JSON
  `{row, column, message}` (dòng Excel, tiêu đề là dòng 1). Pha 2 tạo **tất cả trong một transaction** qua
  `EmployeeService.create` (mã NV, mã hoá, liên kết tài khoản, nhật ký như form), `processedRows` cập nhật mỗi 100 dòng bằng
  transaction riêng; lỗi bất kỳ → rollback toàn bộ, FAILED.
- `GET /api/v1/employees/imports/{id}` (người tải lên hoặc người có `EMPLOYEES:CREATE` trong công ty; khác → 404), báo cáo
  lỗi `.xlsx` ở `…/{id}/errors`. Khởi động lại máy chủ: job QUEUED/RUNNING → FAILED "bị gián đoạn" (HR tải lại file).

## Hợp đồng lao động (US-07, BR-06, BR-19)
- Bảng `emp_contract` (RLS theo công ty). Loại `PROBATION`/`FIXED_TERM` bắt buộc ngày kết thúc > ngày bắt đầu,
  `INDEFINITE` không có (400, lỗi trường `endDate`; DB cũng có check). Số HĐ duy nhất trong công ty → 409
  `EMPLOYEE_CONTRACT_NUMBER_EXISTS`.
- **Không chồng ngày** giữa các HĐ của một nhân viên: khoảng [bắt đầu, kết thúc | ngày chấm dứt | ∞] (`ContractRules`) → 409
  `EMPLOYEE_CONTRACT_OVERLAP`. Kiểm dưới khoá dòng hồ sơ (`EmployeeRepository.findLockedById`, `SELECT … FOR UPDATE`) để hai
  yêu cầu song song không cùng lọt.
- Trạng thái **tính khi đọc** (không lưu): `ACTIVE`, `EXPIRING` (≤ 30 ngày tới ngày kết thúc), `EXPIRED`, `TERMINATED`.
- File scan: id một giấy tờ của **chính nhân viên đó** ở module document (`DocumentFacade.belongsTo`) → khác 422
  `EMPLOYEE_CONTRACT_SCAN`.
- Chấm dứt: `POST /api/v1/contracts/{id}/termination` (ngày trong thời hạn + lý do); HĐ đã chấm dứt không sửa được (422
  `EMPLOYEE_CONTRACT_TERMINATION`).
- Quyền: xem `EMPLOYEES:VIEW`, thêm/sửa/chấm dứt `EMPLOYEES:UPDATE`, đều theo phạm vi dữ liệu của hồ sơ (`EmployeeGuard`).
  Nhân viên xem hợp đồng của mình ở "Hồ sơ của tôi" qua `GET /api/v1/employees/me/contracts` — chỉ xem, không cần vai trò
  (FR-06, BR-21), đọc bằng transaction riêng ngữ cảnh toàn tập đoàn như `/employees/me`.
- Nhắc hết hạn: `ContractExpiryService` chạy hằng ngày (`app.employee.contract-expiry-cron`, mặc định 08:00) với ngữ cảnh toàn
  tập đoàn; HĐ đang chạy hết hạn trong 30 ngày và chưa nhắc → phát sự kiện công khai `ContractExpiring`, đặt
  `expiry_notified_at`, sau commit gửi email tới HR công ty (`IdentityFacade.companyEmployeeHrEmails`: `EMPLOYEES:UPDATE`
  phạm vi công ty/tập đoàn). Sửa ngày kết thúc → xoá dấu đã nhắc. Danh sách `GET /api/v1/contracts/expiring?companyId=&days=`.

## Trường tuỳ chỉnh (US-03, FR-04, TASK-018 Q4)
- Định nghĩa theo công ty (`emp_custom_field`): tên (duy nhất trong công ty, không phân biệt hoa thường, giữa các trường
  đang hiện), kiểu `TEXT` / `NUMBER` / `DATE` / `SELECT` (một giá trị), bắt buộc, thứ tự. Tối đa 30 trường đang hiện.
- Kiểu **khoá** sau khi tạo; lựa chọn của SELECT chỉ thêm, không xoá. Xoá = **ẩn** (`active = false`): giá trị đã nhập vẫn
  giữ trong hồ sơ, không hiện nữa; tên lại dùng được.
- Giá trị nằm ở cột `emp_employee.custom_values` (JSON `{fieldId: text}` trong cột `text`, không phải `jsonb`: dự án dùng
  Jackson 3, Hibernate chưa có mapper JSON cho nó — `JsonText` tự chuyển). Ngày lưu `yyyy-MM-dd`, số lưu dạng chữ.
- Gửi `customValues: null` (hoặc bỏ) = giữ nguyên, không kiểm; gửi map = thay toàn bộ giá trị các trường đang hiện (khoá
  thiếu = xoá), giá trị của trường đã ẩn giữ nguyên. Trường bắt buộc kiểm ở **lần lưu form tiếp theo**, không ép hồ sơ cũ.
- Nhập Excel không có cột trường tuỳ chỉnh và không kiểm trường bắt buộc (`EmployeeService.createImported`).

## Quá trình công tác (US-04, FR-05, TASK-018 Q1–Q3)
- `emp_assignment`: dòng `PRIMARY` nối tiếp nhau không hở từ ngày vào làm (dòng đầu tạo cùng hồ sơ; migration tạo dòng đầu
  cho hồ sơ cũ); dòng `CONCURRENT` ghi nhận kiêm nhiệm. Trạng thái tính khi đọc: `PENDING` (chưa tới ngày), `CURRENT`, `ENDED`.
- **Điều chuyển** chỉ trong cùng công ty: ngày hiệu lực phải **sau** ngày bắt đầu vị trí hiện tại (`TRANSFER_DATE`); ngày
  ≤ hôm nay áp dụng ngay vào hồ sơ (đơn vị, chức danh, quản lý), ngày tương lai để `PENDING`. Mỗi lúc chỉ **một** điều
  chuyển chờ (409 `TRANSFER_PENDING`); huỷ được khi chưa tới ngày → vị trí trước mở lại (`end_date = null`).
- Job `TransferScheduler` 00:05 hằng ngày (`app.employee.transfer-cron`) áp các dòng `PRIMARY` đã tới ngày mà hồ sơ chưa
  khớp; chạy lại không đổi gì. Nhật ký ghi `UPDATE EMPLOYEE` với người thực hiện "system".
- **Kiêm nhiệm** chỉ ghi nhận: không đổi đơn vị, phạm vi dữ liệu hay người duyệt (Q3). Từ ngày ≥ ngày vào làm; sửa được
  ngày kết thúc (`PUT /assignments/{id}`); huỷ khi chưa bắt đầu.
- Đơn vị đích phải thuộc công ty của hồ sơ (422 `ASSIGNMENT_COMPANY`) và nằm trong phạm vi dữ liệu của người thao tác (403;
  phạm vi "bản thân" không mở đơn vị đích). Sửa/huỷ một dòng cần phạm vi tới cả đơn vị của dòng đó.
- "Hôm nay" và job tính theo giờ Việt Nam (`WorkDay`, cron `zone = Asia/Ho_Chi_Minh`), không theo đồng hồ UTC của máy chủ.
- Dòng chính đầu tiên đi theo ngày vào làm: không huỷ được và không tính là "điều chuyển chờ" (kể cả khi ngày vào làm ở
  tương lai). Đổi ngày vào làm không được làm kiêm nhiệm bắt đầu trước ngày đó. Chỉ nhân viên đang làm nhận vị trí mới.
- Đơn vị có trong quá trình công tác của bất kỳ ai không xoá được (`EmployeeMembershipCounter` đếm cả lịch sử → 409
  `UNIT_HAS_EMPLOYEES`).

## Nghỉ việc (US-50, BR-41, TASK-023)
- HR có `EMPLOYEES:UPDATE` (trong phạm vi dữ liệu) ghi nhận `PUT /employees/{id}/leaving {lastDay, reason}` → cột
  `leaving_on`, `leaving_reason`; đổi ngày bằng cùng lệnh; huỷ `DELETE /employees/{id}/leaving`. Hồ sơ vẫn `ACTIVE` tới hết
  ngày làm việc cuối.
- Job `LeavingScheduler` 00:05 giờ VN (`app.employee.leaving-cron`): hồ sơ `ACTIVE` có `leaving_on < hôm nay` → `TERMINATED`
  (nhật ký `UPDATE STATUS`, người làm "system"); chạy lại không đổi gì. Hồ sơ đã nghỉ giải phóng CCCD (unique có điều kiện `ACTIVE`).
- Hồ sơ có tài khoản: cùng transaction gọi `IdentityFacade.scheduleDeactivation` — identity tự chặn đăng nhập từ hôm sau và
  khoá tài khoản bằng job riêng ([identity](identity.md)). Khi tạo tài khoản hoặc liên kết tài khoản sau khi đã ghi nhận nghỉ việc
  (`EmployeeLeavingLookupImpl`, `AccountLinker`), nếu hồ sơ đã nghỉ (`TERMINATED` hoặc quá `leaving_on`) thì từ chối
  (422 `IDENTITY_EMPLOYEE_LEFT` / 409 `EMPLOYEE_LEAVING_NOT_CANCELLABLE`, hoặc `deactivateForLeaving` nếu có race bất đồng bộ);
  nếu có `leaving_on` dự kiến thì tự đồng bộ đặt `deactivate_after` (`TASK-078`).
- Tạo/nhập hồ sơ (`createRecord`) phát sự kiện `EmployeeHired`; ghi nhận/đổi nghỉ việc (`recordLeaving`) phát `EmployeeLeavingRecorded`; huỷ nghỉ (`cancelLeaving`) phát `EmployeeLeavingCancelled`; job `LeavingScheduler` khi chuyển `TERMINATED` phát `EmployeeTerminated` qua `ApplicationEventPublisher` để module `onboarding` tự sinh/cập nhật/huỷ checklist đồng bộ trong cùng transaction (AC1, AC3 `TASK-072`), trong khi `LeavingScheduler` vẫn khoá trạng thái & tài khoản đúng hạn theo BR-41.
- Danh sách và chi tiết hồ sơ trả `leavingOn` (chi tiết thêm `leavingReason`); UI: khối "Nghỉ việc sau ngày …" / "Đã nghỉ việc
  từ sau ngày …" ở đầu chi tiết hồ sơ, cột "Ngày nghỉ việc" ở danh sách.

## Bút danh hoá & tra lại danh tính (US-52, UC-32, BR-43, ADR-0015, TASK-073)
- **Mã hoá tách khoá (`ReidCipher`):** Dùng AES-256-GCM với khoá `APP_REID_KEY` + `APP_REID_KEY_VERSION` (mặc định `1`) và `APP_REID_PREVIOUS_KEYS` (`version:base64,...`) chỉ dùng giải mã dữ liệu cũ khi xoay khoá; fail-fast khi khởi động nếu thiếu/sai 32 byte.
- **Job bút danh hoá hằng tuần (`PseudonymizationScheduler`):** Chạy Chủ nhật `03:00` giờ VN (`app.employee.pseudonymize-cron`) qua `TransactionTemplate` + `pg_advisory_xact_lock` trong `TenantContext.wholeGroup`. Với từng công ty, đọc `emp_privacy_settings.pseudonymize_after_years` (mặc định `10`), chọn `TERMINATED` có `leaving_on < today.minusYears(years)` và `pseudonymized_at IS NULL`. Sinh mã `PSN-<12 hex>`, đóng gói JSON toàn bộ PII (kể cả `date_of_birth`, `dependents`, `emergencyContact`, `accountId`) vào `emp_reidentification.payload_enc`, thay thế các trường định danh trên `emp_employee` bằng mã `PSN` (đặt `date_of_birth = null` ở DB, `account_id = null`, xoá `emp_dependent`), giữ nguyên `code`, `hire_date`, `leaving_on`, hợp đồng, quá trình công tác, bảng công, phiếu lương; ghi `audit_log` (`UPDATE`, actor `system`).
- **Tương thích OpenAPI & UI:** Khi `pseudonymizedAt != null` và `date_of_birth IS NULL`, DTO trả giữ chỗ `"1900-01-01"` kèm `pseudonym`, `pseudonymizedAt` để không phá `oasdiff` trên `Employee.dateOfBirth`; UI hiển thị `"—"`, nhãn `"Đã bút danh hoá"` trong bộ lọc "Đã nghỉ việc", và khoá nút Sửa. Không có nút chạy tay job.
- **Tra lại danh tính (`ReidentificationController`):** `POST /api/v1/employees/reidentify` đòi hỏi lý do `10..500` ký tự sau `trim()`, ghi `AuditAction.VIEW_SENSITIVE` (`REIDENTIFY`, `pseudonym=...`, `reason=...`), trả `Cache-Control: no-store` và `ttlSeconds = 300`; màn hình `/employees/reidentify` tự xoá dữ liệu sau 5 phút và không có nút xuất file.

## Nhật ký (BR-20)
Ghi qua `AuditFacade` (module [audit](audit.md)), cùng transaction với thao tác:
- mở hồ sơ hiện đầy đủ trường nhạy cảm (kể cả `/me`) → `VIEW_SENSITIVE`;
- tạo → `CREATE`; sửa → `UPDATE` kèm **tên** các trường đã đổi (`Changes`, `EmployeeField`), không lưu giá trị.
- ghi nhận/đổi/huỷ nghỉ việc → `UPDATE LEAVING`; job chuyển đã nghỉ → `UPDATE STATUS` (người làm "system").
- hợp đồng (`entity_type = CONTRACT`): tạo → `CREATE`, sửa/chấm dứt → `UPDATE` kèm tên trường (`EmploymentContract.Field`).
- quá trình công tác (`entity_type = ASSIGNMENT`): tạo → `CREATE` (`PRIMARY`/`CONCURRENT`); đổi ngày kết thúc → `UPDATE
  END_DATE`; huỷ → `UPDATE CANCELLED` (nhật ký chưa có hành động DELETE). Điều chuyển có hiệu lực còn ghi `UPDATE` trên
  hồ sơ (`UNIT`, `JOB_TITLE`, `MANAGER`). Sửa giá trị trường tuỳ chỉnh ghi trường `CUSTOM_VALUES`.
  Mỗi dòng nhập từ Excel ghi `CREATE` như tạo bằng form.

## Liên kết tài khoản ↔ hồ sơ (`AccountLinker`)
- Khi lưu hồ sơ **chưa liên kết**: tìm tài khoản cùng email (`IdentityFacade.accountIdByEmail`) và gắn; từ chối (409 `EMPLOYEE_LEAVING_NOT_CANCELLABLE`) nếu hồ sơ đã nghỉ, và đồng bộ `scheduleDeactivation` nếu hồ sơ có `leaving_on` (`TASK-078`).
- Khi tạo tài khoản: sự kiện `AccountCreated` (outbox, sau commit) → gắn hồ sơ cùng email ở mọi công ty của tập đoàn; chạy
  transaction riêng (`REQUIRES_NEW`) để ngữ cảnh RLS toàn tập đoàn có hiệu lực; xung đột version thử lại 3 lần. Nếu hồ sơ có `leaving_on` → gọi `scheduleDeactivation`; nếu đã nghỉ (race) → khoá ngay qua `deactivateForLeaving`.
- **Đã liên kết thì không bao giờ chuyển** khi sửa email — tránh chiếm hồ sơ người khác.

## Liên quan module khác
- organization: tiền tố mã (`employeeCodePrefix`), kiểm đơn vị; module này cài `UnitMembershipCounter`
  (`EmployeeMembershipCounter`) để chặn xoá đơn vị còn nhân viên đang làm (US-01 AC6).
- identity: `CallerAccess`, `IdentityFacade` (kể cả `scheduleDeactivation` khi nghỉ việc), sự kiện `AccountCreated`.
- organization: module này cài SPI `UnitHeadDirectory` (`EmployeeUnitHeadDirectoryImpl`, tách riêng khỏi delegator mỏng `EmployeeFacadeImpl` cùng `EmployeeLookupService` và `EmployeeReportingQueryService` theo `ADR-0010` Luật 3, `TASK-094`) — kiểm người được chọn làm trưởng đơn vị
  (đang làm, cùng công ty) và trả tên trưởng đơn vị cho danh sách đơn vị (TASK-026).
- workflow: `EmployeeFacade.profile(id)` / `profileByAccount(accountId)` → `EmployeeProfile` (công ty, đơn vị, tên,
  tài khoản, quản lý trực tiếp, đang làm) để xác định người duyệt ([workflow](workflow.md)).
- organization: `OrganizationFacade.unitIdsByCode(companyId)` để nhập Excel đổi mã đơn vị ra id;
  `unitNames(ids)` lấy tên đơn vị cho quá trình công tác.
- document: `DocumentFacade.belongsTo(documentId, employeeId)` kiểm file scan hợp đồng.
- attendance: `EmployeeFacade.attendanceCodeMap(companyId)` trả về map `lower(code) -> employeeId` (ưu tiên `attendance_code`, fallback `code`) để ghép lượt chấm từ máy chấm công ([attendance](attendance.md)).
- calendar: `EmployeeFacade.activeProfiles(companyId)`, `activeBirthdays(companyId)` (không lộ năm sinh), và `contractsEndingBetween(companyId, from, to)` ([calendar](calendar.md)).
- onboarding: nghe các sự kiện `EmployeeHired`, `EmployeeLeavingRecorded`, `EmployeeLeavingCancelled`, `EmployeeTerminated` và đọc `EmployeeFacade` (`employee` không phụ thuộc `onboarding`, xem [onboarding](onboarding.md)).

## Điểm dễ sai
- Kiểm quyền theo công ty của **hồ sơ**, không theo công ty "đang chọn" của người dùng (LESSONS 2026-12-10).
- Vai trò phạm vi GROUP không tự mang quyền sang công ty chưa được giao quyền.
- Đọc chéo công ty phải chạy transaction mới; RLS đặt lúc lấy connection.
- Job `@Async` mất SecurityContext nếu không truyền: quyền và RLS sẽ thành "không ai" — luôn đặt rồi xoá trong `try/finally`.
- Nhập 5.000 dòng trong một transaction: `entityManager.flush()` rồi `clear()` mỗi 100 dòng, nếu không mỗi flush quét lại toàn
  bộ hồ sơ đã tạo. Phải `flush()` trước `clear()`: bản ghi audit và `event_publication` đang chờ ghi sẽ bị bỏ mất.
- File Excel đọc kiểu luồng (SAX, `XSSFReader`), không dựng cả workbook: trước khi mở, đếm dung lượng giải nén từng entry
  (≤ 64 MB, tổng ≤ 160 MB) để chặn zip bomb; dừng khi quá 5.000 dòng dữ liệu hoặc 100.000 dòng bất kỳ. Ô công thức lấy giá trị
  đã lưu sẵn, không tính lại. Đừng thêm lớp trùng tên đầy đủ với lớp `src/main` trong `src/test` — nó che lớp thật khi test.
- Lượt nhập đã xong giữ 30 ngày (`purgeOld`, 03:30 hằng ngày, `app.employee.import-purge-cron`). Khởi động lại máy chủ đánh
  FAILED mọi lượt còn QUEUED/RUNNING — chỉ đúng khi chạy một instance (xem TASK-021 §Risks).

- Bảng `emp_assignment` không có liên kết JPA tới `Employee`: truy vấn job dùng join theo `employeeId` (`findDuePrimaries`).
  So sánh `manager_id` có thể null phải viết rõ cả hai vế null — `<>` với null cho kết quả null.
- MSW trong test frontend: handler `/employees/:id` cũng khớp `/employees/custom-fields` — khai báo handler cụ thể trước.

## Còn mở
- Màn hình tra cứu nhật ký → TASK-025. Xoay khoá mã hoá (`FieldCipher` mới đọc `key_version` hiện tại) → task sau.

## Nguồn
US-02, US-03, US-04, US-05, US-06, US-07, US-52, UC-32, FR-04, FR-05, FR-64, FR-65, FR-66, BR-03, BR-04, BR-06, BR-07, BR-08, BR-19, BR-20, BR-21, BR-43, NFR-06 (`docs/ba/`) · ADR-0003, ADR-0013, ADR-0015 ·
TASK-017, TASK-018, TASK-021, TASK-023, TASK-073.
