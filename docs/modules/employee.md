---
title: Module employee — hồ sơ nhân sự
category: reference
status: draft
owner: backend
updated: 2026-12-13
---
# Module employee — hồ sơ nhân sự

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Tạo, sửa, xem hồ sơ nhân sự cơ bản; nhân viên xem hồ sơ của mình; nhập hồ sơ hàng loạt từ Excel; hợp đồng lao động và
nhắc hết hạn. Đã làm: US-02 (AC1–AC9), US-05 — TASK-017; US-06, US-07 — TASK-021.
Chưa làm: trường tuỳ chỉnh, điều chuyển/kiêm nhiệm (TASK-018); nhập hợp đồng đầu kỳ (TASK-036); thông báo trong ứng dụng
cho hợp đồng sắp hết hạn (TASK-030 nghe sự kiện `ContractExpiring`).

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/employee/` (`internal/{controller,service,repository,entity,dto}`) |
| Frontend | `frontend/src/features/employee/` — `/employees`, `/employees/new`, `/employees/imports`, `/employees/:id` (tab Hợp đồng), `/contracts/expiring`, `/me` |
| Migration | `V202612102000__employee.sql`, `V202612122200__attendance_punches_and_import.sql`, `V202612131000__employee_add_contracts.sql`, `V202612131100__employee_add_import_jobs.sql` |
| Test | `EmployeeIntegrationTest`, `EmployeeImportIntegrationTest`, `ContractIntegrationTest`, `EmployeeSheetParserTest`, `ContractRulesTest`, `employee.test.tsx`, `employeeImport.test.tsx`, `contracts.test.tsx`; ca kiểm thử `docs/qa/TASK-017.md`, `docs/qa/TASK-021.md` |

## Dữ liệu
Bảng `emp_employee`, `emp_dependent`, `emp_education`, `emp_code_counter`, `emp_contract`, `emp_import_job` — chi tiết cột, ERD: [data-model](../architecture/data-model.md).
Mọi bảng có RLS theo `group_id`/`company_id` (ADR-0003).

| Ràng buộc | Cách làm | Lỗi trả về |
|---|---|---|
| Mã NV = tiền tố công ty + 5 chữ số, không sửa (BR-04) | `emp_code_counter` khoá dòng khi cấp số (`EmployeeKeys.nextCode`) | — |
| CCCD duy nhất toàn tập đoàn với hồ sơ đang làm việc (BR-04) | chỉ mục HMAC `national_id_hash`, unique có điều kiện `status = 'ACTIVE'` | 409 `NATIONAL_ID_EXISTS` |
| Email duy nhất trong tập đoàn | unique `(group_id, lower(email))` | 409 `EMAIL_EXISTS` |
| Mã chấm công duy nhất theo công ty (khi khác null) | partial unique `(company_id, lower(attendance_code))` | 409 `EMPLOYEE_ATTENDANCE_CODE_EXISTS` |
| Một tài khoản ↔ một hồ sơ | unique `account_id` | 409 `ACCOUNT_LINKED` |
| Đơn vị thuộc công ty của hồ sơ | `EmployeeGuard.checkUnit` | 422 `INVALID_UNIT` |
| Quản lý trực tiếp (`manager_id`, TASK-026 Q1): nhân viên **đang làm** của **cùng công ty**, không phải chính hồ sơ; bỏ trống = trưởng đơn vị duyệt. Chỉ kiểm khi tạo hoặc khi đổi quản lý | `EmployeeService.checkManager` | 422 `EMPLOYEE_INVALID_MANAGER` |
| Không đổi công ty bằng sửa hồ sơ (đó là điều chuyển) | `EmployeeService.update` | 422 `COMPANY_CHANGE` |
| Sửa trên bản cũ | `version` khoá lạc quan (`StaleEdits.check`) | 409 |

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

## Nhật ký (BR-20)
Ghi qua `AuditFacade` (module [audit](audit.md)), cùng transaction với thao tác:
- mở hồ sơ hiện đầy đủ trường nhạy cảm (kể cả `/me`) → `VIEW_SENSITIVE`;
- tạo → `CREATE`; sửa → `UPDATE` kèm **tên** các trường đã đổi (`Changes`, `EmployeeField`), không lưu giá trị.
- hợp đồng (`entity_type = CONTRACT`): tạo → `CREATE`, sửa/chấm dứt → `UPDATE` kèm tên trường (`EmploymentContract.Field`).
  Mỗi dòng nhập từ Excel ghi `CREATE` như tạo bằng form.

## Liên kết tài khoản ↔ hồ sơ (`AccountLinker`)
- Khi lưu hồ sơ **chưa liên kết**: tìm tài khoản cùng email (`IdentityFacade.accountIdByEmail`) và gắn.
- Khi tạo tài khoản: sự kiện `AccountCreated` (outbox, sau commit) → gắn hồ sơ cùng email ở mọi công ty của tập đoàn; chạy
  transaction riêng (`REQUIRES_NEW`) để ngữ cảnh RLS toàn tập đoàn có hiệu lực; xung đột version thử lại 3 lần.
- **Đã liên kết thì không bao giờ chuyển** khi sửa email — tránh chiếm hồ sơ người khác.

## Liên quan module khác
- organization: tiền tố mã (`employeeCodePrefix`), kiểm đơn vị; module này cài `UnitMembershipCounter`
  (`EmployeeMembershipCounter`) để chặn xoá đơn vị còn nhân viên đang làm (US-01 AC6).
- identity: `CallerAccess`, `IdentityFacade`, sự kiện `AccountCreated`.
- organization: module này cài SPI `UnitHeadDirectory` (`EmployeeFacadeImpl`) — kiểm người được chọn làm trưởng đơn vị
  (đang làm, cùng công ty) và trả tên trưởng đơn vị cho danh sách đơn vị (TASK-026).
- workflow: `EmployeeFacade.profile(id)` / `profileByAccount(accountId)` → `EmployeeProfile` (công ty, đơn vị, tên,
  tài khoản, quản lý trực tiếp, đang làm) để xác định người duyệt ([workflow](workflow.md)).
- organization: `OrganizationFacade.unitIdsByCode(companyId)` để nhập Excel đổi mã đơn vị ra id.
- document: `DocumentFacade.belongsTo(documentId, employeeId)` kiểm file scan hợp đồng.
- attendance: `EmployeeFacade.attendanceCodeMap(companyId)` trả về map `lower(code) -> employeeId` (ưu tiên `attendance_code`, fallback `code`) để ghép lượt chấm từ máy chấm công ([attendance](attendance.md)).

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

## Còn mở
- Màn hình tra cứu nhật ký → TASK-025. Xoay khoá mã hoá (`FieldCipher` mới đọc `key_version` hiện tại) → task sau.

## Nguồn
US-02, US-05, US-06, US-07, BR-03, BR-04, BR-06, BR-07, BR-08, BR-19, BR-20, BR-21, NFR-06 (`docs/ba/`) · ADR-0003, ADR-0013 ·
TASK-017, TASK-021.
