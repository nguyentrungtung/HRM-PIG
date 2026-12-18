---
title: Application data model
status: draft
owner: kit-sa (TASK-004); chi tiết từng bảng: kit-datamodel theo từng task
updated: 2026-12-14
---
# Application data model
<!-- Owned by kit-datamodel / solution architect. Living: matches the migrations. ID strategy & multitenancy → ADRs. -->

## Decisions
| Topic | Decision | ADR |
|---|---|---|
| ID strategy | `id uuid` UUIDv7 sinh ở ứng dụng; mã nghiệp vụ là cột riêng, duy nhất theo công ty | ADR-0008 |
| Multitenancy | Mọi bảng nghiệp vụ có `group_id uuid not null`, `company_id uuid not null` (trừ bảng cấp tập đoàn); RLS bật; index bắt đầu bằng `company_id` | ADR-0003 |
| Soft delete / audit | Không xoá cứng dữ liệu nhân sự: `status` (vd. đang làm/nghỉ việc), `deleted_at` chỉ cho tài liệu (thùng rác 30 ngày, BR-24); mọi bảng có `created_at`, `created_by`, `updated_at`, `updated_by`, `version` (khoá lạc quan); nhật ký truy cập ở `audit_log` (append-only, ≥ 2 năm) | — |
| Thời gian & tiền | `timestamptz` (UTC); ngày nghiệp vụ `date` theo Asia/Ho_Chi_Minh; tiền `numeric(18,0)` VND, tính trung gian `numeric(18,4)` | — |
| Dữ liệu nhạy cảm | CCCD, số tài khoản, MST, số BHXH, lương: mã hoá ở tầng ứng dụng (AES-GCM), lưu `bytea` + cột băm (HMAC) để kiểm trùng CCCD (BR-04) | kit-appsec chốt |
| Migration | Flyway, mỗi module tự quản bảng có tiền tố của mình; thay đổi phá vỡ theo expand → migrate → contract | — |
| Cấu hình dạng cây | Luồng duyệt, trường tuỳ chỉnh, bảng công thức lương: `jsonb` có `schema_version`; kiểm bằng JSON Schema ở ứng dụng | ADR-0007 |

## Ownership
| Table (tiền tố) | Module (owner) | Aggregate root | Read by (via API/events) |
|---|---|---|---|
| org_group, org_company, org_unit | organization | Company, Unit | mọi module qua `OrganizationFacade` |
| iam_account, iam_role, iam_role_permission, iam_role_assignment, iam_known_device | identity | Account, Role | mọi module qua `CurrentUser`/`AccessPolicy` |
| doc_file, doc_type, doc_folder, doc_document, doc_version, doc_attachment | document | Document, Folder | employee, correspondence qua `DocumentFacade`; asset qua `AttachmentFacade` |
| emp_employee, emp_custom_field, emp_assignment, emp_contract, emp_privacy_settings, emp_reidentification | employee | Employee | workflow, leave, attendance, payroll, asset, calendar, reporting |
| wf_request_type, wf_request_field, wf_route_step, wf_request, wf_request_step, wf_request_approver, wf_delegation | workflow | RequestType, Request, Delegation | leave, attendance, notification |
| lv_policy, lv_balance, lv_adjustment | leave | LeaveBalance | attendance, reporting |
| att_shift, att_shift_assignment, att_holiday, att_punch, att_timesheet, att_timesheet_day | attendance | Timesheet | payroll |
| pay_formula_set, pay_tax_table, pay_overtime_rate, pay_employee_salary, pay_run, pay_payslip, pay_bank_export_template | payroll | PayrollRun | notification (sự kiện) |
| ast_asset_type, ast_asset, ast_asset_event (TASK-060); ast_stocktake, ast_stocktake_line (giai đoạn 2) | asset | Asset, Stocktake | onboarding, advance qua `AssetFacade` |
| onb_template, onb_checklist, onb_item | onboarding | Checklist | — |
| cal_event, cal_attendee, cal_room, cal_booking | calendar | Event, Booking | notification |
| cor_register, cor_letter, cor_assignment | correspondence | Letter | notification |
| ntf_notification, ntf_announcement, ntf_announcement_attachment | notification | Notification, Announcement | — |
| audit_log | audit | — (append-only) | reporting (tra cứu nhật ký) |
| event_publication | Spring Modulith (outbox) | — | — |

## ERD — mô hình logic
Mô hình nghiệp vụ đầy đủ: `docs/ba/data-model.md`. ERD vật lý từng module được vẽ trong task đầu tiên chạm module đó (kit-datamodel), cùng migration.

### organization (TASK-013, `V202612100900__organization.sql`)
```mermaid
erDiagram
    org_group ||--o{ org_company : "có"
    org_company ||--o{ org_unit : "có"
    org_unit |o--o{ org_unit : "cha của"
    org_group {
        uuid id PK
        varchar code
        varchar name
    }
    org_company {
        uuid id PK
        uuid group_id FK
        varchar code
        varchar name
        varchar employee_code_prefix
        smallint_array weekly_days_off
        int approval_reminder_hours
        varchar status
    }
    org_unit {
        uuid id PK
        uuid group_id FK
        uuid company_id FK
        uuid parent_id FK
        varchar code
        varchar name
        varchar type
        text unit_path
    }
```
Tách dữ liệu (ADR-0003): ứng dụng kết nối bằng `hrm_app` (không phải chủ bảng); mỗi lần lấy kết nối đặt `app.group_id`,
`app.company_ids`, `app.all_companies`. Chính sách RLS `app_company_visible(group_id, company_id)` trên `org_company` (cột `id`)
và `org_unit`; không có ngữ cảnh → không thấy dòng nào. `org_group`, `iam_account` không bật RLS (cấp trên tenant).
Lớp 1: Hibernate filter `tenantGroup` / `tenantCompany` tự bật cho mọi phiên, áp dụng cả khi tải theo id.

### employee + audit (TASK-017, TASK-025, `V202612101900__audit_log.sql`, `V202612161200__audit_log_ip_and_actions.sql`, `V202612102000__employee.sql`)
```mermaid
erDiagram
    org_company ||--o{ emp_employee : "có"
    org_unit ||--o{ emp_employee : "thuộc"
    iam_account |o--o| emp_employee : "liên kết (cùng email)"
    emp_employee |o--o{ emp_employee : "quản lý trực tiếp (manager_id, TASK-026)"
    emp_employee ||--o{ emp_dependent : "có"
    emp_employee ||--o{ emp_education : "có"
    org_company ||--|| emp_code_counter : "đếm mã"
    emp_employee ||--o{ emp_contract : "hợp đồng (TASK-021)"
    org_company ||--o{ emp_import_job : "lượt nhập Excel (TASK-021)"
    org_company ||--o{ emp_custom_field : "trường tuỳ chỉnh (TASK-018)"
    emp_employee ||--o{ emp_assignment : "quá trình công tác (TASK-018)"
    org_unit ||--o{ emp_assignment : "tại đơn vị"
    org_company ||--o{ audit_log : "ghi"
    emp_employee {
        uuid id PK
        uuid group_id FK
        uuid company_id FK
        uuid unit_id FK
        varchar code
        varchar full_name
        date date_of_birth
        bytea national_id "AES-256-GCM"
        varchar national_id_hash "HMAC"
        varchar email
        bytea tax_code "AES-256-GCM"
        bytea social_insurance_no "AES-256-GCM"
        bytea bank_account "AES-256-GCM"
        varchar status
        uuid account_id FK
        uuid manager_id FK "TASK-026"
        text custom_values "JSON fieldId→text, TASK-018"
        date leaving_on "TASK-023"
        varchar leaving_reason "TASK-023"
    }
    emp_custom_field {
        uuid id PK
        uuid company_id FK
        varchar name
        varchar type "TEXT|NUMBER|DATE|SELECT"
        text options "JSON array"
        boolean required
        int position
        boolean active
    }
    emp_assignment {
        uuid id PK
        uuid company_id FK
        uuid employee_id FK
        varchar kind "PRIMARY|CONCURRENT"
        uuid unit_id FK
        varchar job_title
        uuid manager_id FK
        date start_date
        date end_date
    }
    emp_dependent {
        uuid employee_id FK
        int position
        varchar full_name
        bytea tax_code "AES-256-GCM"
    }
    emp_education {
        uuid employee_id FK
        int position
        varchar level
        varchar school
    }
    emp_code_counter {
        uuid company_id PK
        bigint last_value
    }
    emp_contract {
        uuid id PK
        uuid company_id FK
        uuid employee_id FK
        varchar number
        varchar type
        date start_date
        date end_date
        uuid scan_document_id
        date terminated_on
        timestamptz expiry_notified_at
    }
    emp_import_job {
        uuid id PK
        uuid company_id FK
        varchar status
        int total_rows
        int processed_rows
        int created_rows
        text errors
        timestamptz finished_at
    }
    audit_log {
        uuid id PK
        uuid group_id FK
        uuid company_id FK "nullable khi cấp tập đoàn"
        uuid actor_id "nullable khi SYSTEM"
        varchar actor_email
        varchar ip_address "TASK-025"
        varchar action "VIEW_SENSITIVE|CREATE|UPDATE|DELETE|VIEW|EXPORT"
        varchar entity_type
        uuid entity_id
        text_array fields
        timestamptz occurred_at
    }
```
Trường nhạy cảm (BR-03) mã hoá ở tầng ứng dụng (ADR-0013): `bytea` = `key_version (1 byte) ‖ IV (12) ‖ bản mã + tag`, khoá
`APP_FIELD_ENC_KEY`; `national_id_hash` = HMAC-SHA256 (khoá `APP_FIELD_HMAC_KEY`) để kiểm trùng CCCD toàn tập đoàn mà không giải mã.
RLS: `emp_employee`, `emp_code_counter`, `emp_contract`, `emp_import_job`, `emp_custom_field`, `emp_assignment` theo `app_company_visible`; `audit_log` theo `p_audit_log_tenant` (cho phép `app.all_companies = 'true'` đọc/ghi `company_id IS NULL`); `emp_dependent`/`emp_education` theo hồ sơ cha.
`emp_contract`: số hợp đồng unique `(company_id, lower(number))`; `end_date` bắt buộc với PROBATION/FIXED_TERM, để trống với INDEFINITE (check); luật không chồng ngày
kiểm ở ứng dụng (khoá hàng `emp_employee`). `scan_document_id` trỏ giấy tờ module document, không có khoá ngoại (khác module).
`emp_custom_field` (TASK-018): tên unique `(company_id, lower(name))` giữa các trường `active`; xoá = `active = false`.
`emp_employee.custom_values` và `emp_custom_field.options` là JSON trong cột **`text`** (không dùng `jsonb`: Jackson 3, chưa
có mapper JSON của Hibernate cho nó; không truy vấn theo giá trị trường tuỳ chỉnh).
`emp_assignment` (TASK-018): dòng `PRIMARY` nối tiếp nhau từ `hire_date`, unique `(employee_id, start_date)` khi `PRIMARY`;
dòng có `start_date` > hôm nay là điều chuyển chờ (tối đa một, kiểm ở ứng dụng dưới khoá hàng `emp_employee`). Migration tạo
dòng đầu cho mọi hồ sơ có sẵn.
`audit_log` chỉ thêm: `hrm_app` có `INSERT, SELECT`, không có `UPDATE/DELETE/TRUNCATE` (BR-20); chỉ ghi tên trường, không ghi giá trị.

### workflow (TASK-026, `V202612112130__workflow_create_request_types.sql`)
```mermaid
erDiagram
    org_company ||--o{ wf_request_type : "có"
    wf_request_type ||--o{ wf_request_field : "trường (position)"
    wf_request_type ||--o{ wf_route_step : "bước duyệt (position)"
    wf_request_type {
        uuid id PK
        uuid group_id FK
        uuid company_id FK
        varchar template_code "BR-09, null = HR tự tạo"
        varchar name "duy nhất trong công ty, lower()"
        varchar description
        varchar status "ACTIVE | INACTIVE"
        bigint version
    }
    wf_request_field {
        uuid request_type_id PK
        int position PK
        uuid field_id "id ổn định, điều kiện trỏ tới"
        varchar label
        varchar type "TEXT | NUMBER | DATE | DATE_RANGE | SELECT | FILE"
        boolean required
        text_array options
        varchar system_key "trường hệ thống của loại mẫu"
    }
    wf_route_step {
        uuid request_type_id PK
        int position PK
        varchar approver_kind
        uuid approver_employee_id "bước EMPLOYEE"
        uuid condition_field_id
        varchar condition_operator
        varchar condition_value
    }
```
`org_unit.head_employee_id` (TASK-026) trỏ tới `emp_employee` nhưng **không** có khoá ngoại (khác module): organization kiểm qua
SPI `UnitHeadDirectory`. `wf_route_step.approver_employee_id` cũng vậy (kiểm qua `EmployeeFacade` khi lưu). RLS: `wf_request_type`
theo `app_company_visible`; `wf_request_field`, `wf_route_step` theo loại đơn cha.

### workflow — đơn từ & quỹ phép tạm (TASK-028, `V202612112300__workflow_create_requests.sql`)
- `wf_request`: bản chụp loại đơn (`type_name`, `template_code`), người gửi (`submitter_*`), `status` (`PENDING | IN_REVIEW | APPROVED | REJECTED | CANCELLED`), `current_step`, `from_date`, `to_date`, `days`, `version`.
- `wf_request_value`: giá trị trường đã gửi `(request_id, position, field_id, label, type, value)`.
- `wf_request_step`: các bước đã chốt `(request_id, position, kind, state, note, company_hr, decided_by_*, decided_at, reason)`.
- `wf_request_approver`: tài khoản được giao ở từng bước `(request_id, position, account_id, employee_id, name)`, chỉ mục `(account_id)` cho hộp "Chờ tôi duyệt".
- `wf_leave_balance`: quỹ phép năm tối thiểu sau `LeaveBalancePort` `(company_id, employee_id, year, entitled, used)`, chỉ mục duy nhất `(employee_id, year)`. RLS theo `app_company_visible` / đơn cha.

### leave — chính sách phép & quỹ phép (TASK-032, `V202612121000__leave_policy_and_balances.sql`)
- `lv_policy`: chính sách phép năm theo công ty `(company_id)` unique, gồm `base_days`, `seniority_bonus_days`, `seniority_step_years`, `accrue_monthly`, `carry_over_expiry_month`, `carry_over_expiry_day`, `@Version`.
- `lv_balance`: sổ quỹ phép từng nhân viên theo năm `(employee_id, year)` unique (`carried_over`, `carried_over_used`, `adjusted`, `used`); chép lại dữ liệu đã có từ `wf_leave_balance`.
- `lv_adjustment`: lịch sử điều chỉnh quỹ phép append-only (`employee_id`, `year`, `delta_days <> 0`, `reason`), kèm chỉ mục duy nhất một phần `uq_lv_adjustment_opening` trên `(employee_id, year) where reason = 'Số dư đầu kỳ'` (`V202612161010__leave_opening_unique.sql`, `TASK-067`). RLS theo `app_company_visible` trên cả 3 bảng.

### attendance — ca làm, ngày lễ & gán ca (TASK-032, `V202612121030__attendance_schedules.sql`)
- `att_shift`: ca làm theo công ty `(company_id, lower(name))` unique, `start_time <> end_time`, `break_minutes`, `late_grace_minutes`, `early_leave_grace_minutes` (0–120).
- `att_holiday`: ngày lễ theo công ty `(company_id, holiday_date)` unique.
- `att_shift_assignment`: gán ca cho `UNIT` hoặc `EMPLOYEE` trên `[from_date, to_date]` (`to_date` null = vô thời hạn), ràng buộc `EXCLUDE USING gist` trên `unit_id`/`employee_id` và `daterange` chống chồng ngày. RLS theo `app_company_visible` trên cả 3 bảng.

### attendance — chấm công web & nhập file máy chấm công (TASK-034, `V202612122200__attendance_punches_and_import.sql`)
- `emp_employee.attendance_code`: `varchar(50)` nullable, partial unique `(company_id, lower(attendance_code)) where attendance_code is not null`.
- `att_location`: vùng chấm công theo đơn vị `(unit_id)` unique, `allowed_cidrs text[]`, `latitude`, `longitude`, `radius_meters` (`10..10000`).
- `att_import_mapping`: mẫu khai báo cột máy chấm công `(company_id, lower(name))` unique, `time_mode` (`SINGLE` | `SPLIT`), `header_row >= 1`.
- `att_import_batch`: nhật ký từng lần nhập file (`mapping_id`, `file_name`, `total_rows`, `inserted_count`, `skipped_duplicates`, `error_count`).
- `att_punch`: lượt chấm công (`employee_id`, `punched_at`, `work_date`, `source` `WEB` | `FILE`, `client_ip`, `latitude`, `longitude`, `import_batch_id`), unique `(company_id, employee_id, punched_at)` chống trùng lượt. RLS theo `app_company_visible` trên cả 4 bảng `att_*`.

### advance — tạm ứng mua sắm (TASK-061, `V202612141720__advance_module.sql`)
- `adv_settings`: cấu hình hạn quyết toán theo công ty (`settlement_days` `1..365`, mặc định `15`), unique `(company_id)`, RLS `app_company_visible`.
- `adv_code_counter`: `(company_id, year, group_id, last_value)` cấp mã `TU-YYYY-NNNN` không trùng, RLS `app_company_visible`.
- `adv_advance`: khoản tạm ứng (`code` unique/công ty, `workflow_request_id` unique, `category`, `requested_amount > 0`, `status`, `disbursed_amount`, `disbursed_date`, `settlement_due_date`, `total_spent`, `difference_amount`, `@Version`, RLS `app_company_visible`).
- `adv_settlement_line`: dòng chi tiêu quyết toán (`advance_id`, `position`, `description`, `purchase_date`, `amount > 0`, `receipt_attachment_id`, `no_receipt_reason`, `asset_id` unique, `asset_code`), RLS qua `adv_advance`.
- `adv_receipt`: chứng từ tải lên cho khoản tạm ứng (`advance_id`, `attachment_id` unique, `original_name`, `content_type`, `size_bytes`), RLS qua `adv_advance`.

### identity — thiết bị đã biết, khoá khi nghỉ việc (TASK-023, `V202612151000__iam_known_device.sql`, `V202612151020__iam_account_deactivation.sql`)
- `iam_known_device`: trình duyệt tài khoản đã đăng nhập (`account_id` FK `on delete cascade`, `token_hash` SHA-256 của cookie
  `HRM_DEVICE`, `user_agent` ≤ 512, `last_seen_at`), unique `(account_id, token_hash)`. Không RLS (như `iam_account`).
- `iam_account.deactivate_after` (date, null) = ngày làm việc cuối của nhân viên; `iam_account.disabled_reason` (`LEFT` | null),
  index một phần cho job khoá.
- `emp_employee.leaving_on` (date, null), `leaving_reason` (varchar 500, null) — `V202612151010__employee_add_leaving.sql`.
- Phiên (Redis, Spring Session indexed, namespace `hrm:session`): thuộc tính `hrm.ip`, `hrm.userAgent` và chỉ mục principal = id tài khoản.

## Data dictionary
Theo từng module, điền cùng migration. Cột chung mọi bảng nghiệp vụ:
| Table.column | Type | Null | Constraint / index | Meaning | PII |
|---|---|---|---|---|---|
| *.id | uuid | no | PK, UUIDv7 | Khoá | no |
| *.group_id | uuid | no | RLS policy | Tập đoàn | no |
| *.company_id | uuid | no | RLS policy; index đầu | Công ty | no |
| *.created_at / updated_at | timestamptz | no | — | Thời điểm tạo/sửa | no |
| *.created_by / updated_by | uuid | yes | — | Tài khoản thao tác | no |
| *.version | bigint | no | khoá lạc quan | Chống ghi đè đồng thời | no |
| org_company.(group_id, lower(code)) | uuid, varchar(20) | no | unique `uq_org_company_code` | Mã công ty trong tập đoàn | no |
| org_company.(group_id, employee_code_prefix) | uuid, varchar(10) | no | unique; check `^[A-Z0-9]{1,10}$` | Tiền tố mã nhân viên | no |
| org_company.weekly_days_off | smallint[] | no | 1–7 phần tử, ⊂ {1..7} (ISO, 1 = Thứ Hai); mặc định ứng dụng {6,7} | Ngày nghỉ hằng tuần | no |
| org_company.approval_reminder_hours | int | no | 1–168; mặc định ứng dụng 24 | Nhắc duyệt sau N giờ | no |
| org_unit.(company_id, lower(code)) | uuid, varchar(20) | no | unique `uq_org_unit_code` | Mã đơn vị trong công ty (US-01 AC5) | no |
| org_unit.parent_id | uuid | yes | FK org_unit; index | Đơn vị cha (null = cấp cao nhất) | no |
| org_unit.unit_path | text | no | trigger tính khi insert; index `(company_id, unit_path text_pattern_ops)` | Materialized path `/<gốc>/…/<id>/` — phạm vi đơn vị (ADR-0003) | no |
| iam_account.system_admin | boolean | no | mặc định false | Quản trị hệ thống: thấy cả tập đoàn đến khi có vai trò (TASK-015) | no |
| iam_account.deactivate_after | date | yes | index một phần `status = 'ACTIVE'` | Ngày cuối được dùng tài khoản = ngày làm việc cuối (BR-41, TASK-023) | no |
| iam_account.disabled_reason | varchar(20) | yes | check `LEFT` | Lý do khoá: `LEFT` = nghỉ việc; null = quản trị khoá | no |
| iam_known_device.token_hash | varchar(64) | no | unique `(account_id, token_hash)` | SHA-256 của cookie `HRM_DEVICE` (BR-40) | no |
| iam_known_device.user_agent | varchar(512) | no | — | Trình duyệt lần cuối thấy | yes (thiết bị) |
| emp_employee.leaving_on / leaving_reason | date, varchar(500) | yes | index một phần `status = 'ACTIVE'` | Ngày làm việc cuối và lý do nghỉ việc (BR-41, TASK-058) | yes |
| emp_employee.(company_id, code) | uuid, varchar(20) | no | unique `uq_emp_employee_code` | Mã NV = tiền tố công ty + 5 chữ số (BR-04, TASK-017 Q1) | no |
| emp_employee.national_id | bytea | no | AES-256-GCM | Số CCCD (BR-03) | yes (nhạy cảm) |
| emp_employee.national_id_hash | varchar(64) | no | unique `uq_emp_employee_national_id` where `status = 'ACTIVE'` | Kiểm trùng CCCD toàn tập đoàn (BR-04) | yes (băm) |
| emp_employee.(group_id, lower(email)) | uuid, varchar(254) | no | unique `uq_emp_employee_email` | Email hồ sơ; liên kết tài khoản cùng email | yes |
| emp_employee.tax_code / social_insurance_no / bank_account | bytea | yes | AES-256-GCM | MST, số BHXH, STK (BR-03) | yes (nhạy cảm) |
| emp_employee.account_id | uuid | yes | FK iam_account; unique | Tài khoản đăng nhập của nhân viên (US-05) | no |
| emp_employee.(date_of_birth, hire_date) | date | no | check ngày sinh < ngày vào làm | BR-07 | yes |
| emp_dependent.tax_code | bytea | yes | AES-256-GCM | MST người phụ thuộc | yes (nhạy cảm) |
| emp_code_counter.last_value | bigint | no | upsert khoá dòng | Số cuối đã cấp của công ty | no |
| audit_log.fields | text[] | no | — | Tên trường đã xem/sửa, không có giá trị (BR-20) | no |
| `cal_booking.(room_id, during)` | uuid, tstzrange | no | `EXCLUDE USING gist (room_id WITH =, during WITH &&) WHERE status <> 'cancelled'` | Chống đặt trùng (BR-33) | no |
| `cor_letter.(register_id, year, number)` | uuid, int, int | yes (dự thảo) | unique | Số công văn (BR-35) | no |

### Văn bản định dạng (TASK-062, `V202612141500__formatted_text_columns.sql`)
- Nới `emp_contract.note`, `ast_asset.note`, `wf_request_type.description`, `wf_request_value.value` lên `varchar(5000)` để chứa HTML đã lọc từ `HtmlSanitizer`. Dữ liệu văn bản thuần cũ giữ nguyên và hiển thị bình thường.

### Uỷ quyền duyệt, nhắc đơn & module thông báo (TASK-030)
- `V202612161400__workflow_delegation_and_reminder.sql`: thêm `wf_delegation` (`daterange(from_date, to_date, '[]')` + GiST exclusion chống chồng chéo ngày cho cùng `delegator_account_id` khi `status = 'ACTIVE'`, RLS `app_company_visible`), thêm `opened_at`/`reminded_at` trên `wf_request_step`, thêm `delegated_from_account_id`/`delegated_from_name` trên `wf_request_approver`.
- `V202612161410__notification_module.sql`: tạo `ntf_announcement` (RLS `app_company_visible`), `ntf_announcement_attachment` (`announcement_id, attachment_id`), và `ntf_notification` (kèm `read_at`, `email_sent_at`, index unread & announcement read count, RLS).

### calendar — lịch công ty, cá nhân & nhắc sự kiện (TASK-069)
- `V202612161600__calendar_module.sql`: tạo `cal_event` (`scope`: `COMPANY|PERSONAL`, `audience_type`: `COMPANY|TARGETED|SELF`, `recurrence_rule`, `recurrence_until`, `remind_minutes_before`, `last_reminded_occurrence_at`, `@Version`, RLS `app_company_visible` + index theo công ty/thời gian/nhắc nhở) và `cal_attendee` (`event_id` cascade, `target_type`: `UNIT|EMPLOYEE`, `target_id`, RLS qua `cal_event`).
- `V202612161610__iam_add_calendar_permission.sql`: bổ sung quyền `CALENDAR` cho các vai trò mẫu đã có.
- `V202612161620__notification_add_event_reminder_kind.sql`: thêm giá trị `EVENT_REMINDER` vào `ntf_notification.kind`.

### calendar — phòng họp & đặt phòng có duyệt (TASK-070)
- `V202612162300__calendar_meeting_rooms.sql`: tạo `cal_room` (`name` duy nhất theo `(company_id, lower(name))`, `capacity` 1–1000, `equipment`, `location`, `requires_approval`, `active`, `@Version`, RLS), `cal_booking` (`room_id`, `title`, `description`, `booker_account_id`, `booker_employee_id`, `start_at`/`end_at` (`end_at > start_at`), `status`: `PENDING|CONFIRMED|REJECTED|CANCELLED`, `request_id` (duy nhất khi có), `event_id` → `cal_event` `on delete set null`, `rejection_reason`, `@Version`, RLS) với **exclusion constraint** `ex_cal_booking_room_overlap` `EXCLUDE USING gist (room_id WITH =, tstzrange(start_at, end_at, '[)') WITH &&) WHERE status IN ('PENDING','CONFIRMED')` (BR-33: lượt chờ duyệt cũng giữ chỗ; hai lượt liền kề không trùng), `cal_booking_attendee` (`booking_id` cascade, `employee_id`, RLS); thêm `cal_event.booking_id` (duy nhất khi có) đánh dấu sự kiện lịch sinh từ lượt đặt.
- `V202612162310__workflow_add_meeting_room_template.sql`: cho phép `MEETING_ROOM_BOOKING` trong `wf_request_type.template_code` (giữ cả `OUTGOING_LETTER` của TASK-071 để thứ tự merge nào cũng đúng).

### onboarding — mẫu và checklist tiếp nhận, nghỉ việc (`TASK-072`, `V202612161510__onboarding_module.sql`)
```mermaid
erDiagram
    onb_template ||--o{ onb_checklist : "sinh từ (tuỳ chọn)"
    onb_checklist ||--|{ onb_item : "chứa"
    onb_template {
        uuid id PK
        uuid company_id
        varchar kind "ONBOARDING | OFFBOARDING"
        varchar name
        boolean active
        boolean is_default
        uuid asset_return_role_id
        jsonb items
        bigint version
    }
    onb_checklist {
        uuid id PK
        uuid company_id
        uuid employee_id FK
        uuid template_id FK
        varchar kind "ONBOARDING | OFFBOARDING"
        date reference_date
        varchar status "OPEN | CLOSED | CANCELLED"
        timestamptz closed_at
        uuid closed_by_account_id
    }
    onb_item {
        uuid id PK
        uuid checklist_id FK
        int position
        varchar source_kind "TEMPLATE | ASSET_RETURN | MANUAL"
        varchar title
        varchar assignee_kind "ROLE | EMPLOYEE"
        uuid assignee_role_id
        uuid assignee_employee_id
        uuid asset_id
        varchar asset_code
        date due_date
        varchar status "PENDING | DONE | SKIPPED"
        varchar skip_reason
    }
```
- `uq_onb_template_name` `(company_id, kind, lower(name))`; `uq_onb_template_default` `(company_id, kind) where is_default and active`.
- `uq_onb_checklist_active` `(employee_id, kind) where status <> 'CANCELLED'`; `uq_onb_item_checklist_asset` `(checklist_id, asset_id) where asset_id is not null`.
- Ràng buộc kiểm tra trên `onb_item`: `ck_onb_item_assignee`, `ck_onb_item_skip_reason` (bắt buộc có `skip_reason` khi `SKIPPED`), `ck_onb_item_asset`. Cả 3 bảng bật RLS `app_company_visible`.
- Quyền: `V202612161500__iam_add_onboarding_permission.sql` thêm `ONBOARDING` cho các vai trò mẫu hiện có.

### payroll — công thức AST, bảng BH/thuế, hệ số OT, hồ sơ lương, kỳ lương & phiếu lương (`TASK-074`, `TASK-075`, `TASK-076`)
- `pay_formula_set` (`V202612161700__payroll_formula_and_tax.sql`): `(company_id, version_number)` unique; partial unique index một phiên bản `active = true` mỗi công ty; `items jsonb` chứa từng khoản lương và cây AST JSON. RLS `app_company_visible`.
- `pay_tax_table` (`V202612161700__payroll_formula_and_tax.sql`): `(company_id, table_type, effective_from)` unique với `table_type` ∈ {`INSURANCE`, `PIT_BRACKET`, `FAMILY_DEDUCTION`}, `payload jsonb`, `@Version`. RLS `app_company_visible`.
- `pay_overtime_rate` (`V202612161700__payroll_formula_and_tax.sql`): `(company_id)` unique lưu `weekday_rate`, `weekly_off_rate`, `holiday_rate` (`100..1000`%), `@Version`. RLS `app_company_visible`.
- `pay_employee_salary` (`V202612171000__payroll_employee_salary.sql`): `UNIQUE (company_id, employee_id, effective_from)`, index `(company_id, employee_id, effective_from desc)`, `@Version`. Các cột nhạy cảm (`base_salary`, `insurance_salary`, `taxable_allowance`, `non_taxable_allowance`, `allowance_detail`, `bank_account`) lưu dạng `bytea` mã hoá AES-256-GCM (`ADR-0013`); `dependents_count` (`0..50`), `bank_name`, `bank_branch`, `note`. RLS `app_company_visible`.
- `pay_run` (`V202612171100__payroll_runs_and_payslips.sql`): `UNIQUE (company_id, month)`, index `(company_id, month desc)` và partial index `(workflow_request_id) where workflow_request_id is not null`. Lưu `status` (`DRAFT`/`PENDING_APPROVAL`/`APPROVED`/`CLOSED`), `calc_status` (`PENDING`/`CALCULATING`/`READY`/`FAILED`), `calc_generation`, `total_employees`/`processed_employees`, `timesheet_id`/`timesheet_version`, `formula_set_id`/`formula_version`, `config_snapshot jsonb`, tổng hợp công ty (`total_gross`, `total_insurance`, `total_pit`, `total_net` kiểu `bigint`), `last_rejection_reason`, `last_reopen_reason`, `reopen_count`, `@Version`. RLS `app_company_visible`.
- `pay_payslip` (`V202612171100__payroll_runs_and_payslips.sql`): `UNIQUE (pay_run_id, employee_id)`, index `(pay_run_id, employee_code)` và `(company_id, employee_id)`. Toàn bộ cột tiền lương, số tài khoản và payload chi tiết (`bonus_amount`, `other_deduction_amount`, `gross_amount`, `insurance_amount`, `taxable_income_amount`, `pit_amount`, `net_amount`, `bank_account`, `detail_payload`) lưu dạng `bytea` mã hoá AES-256-GCM (`ADR-0013`); `work_units`, `paid_units`, `standard_units` (`numeric(6,2)`), `missing_salary_profile`, `adjustment_note`, `@Version`. RLS `app_company_visible`.
- `pay_bank_export_template` (`V202612171100__payroll_runs_and_payslips.sql`): unique index `(company_id, lower(name))`, partial unique index `(company_id) where is_default = true`, `columns jsonb`, `transfer_note_pattern`, `@Version`. RLS `app_company_visible`. Migration cùng mở rộng CHECK `ck_wf_request_type_template_code` (+ `PAYROLL_RUN`) và `ntf_notification_kind_check` (+ `PAYSLIP_PUBLISHED`).

### employee, document & attendance — bút danh hoá, thời hạn giấy tờ & xoá vị trí chấm công (`TASK-073`)
- `V202612162100__employee_pseudonymization.sql`:
  - `emp_privacy_settings` (`company_id` unique, `pseudonymize_after_years int default 10 check (1..100)`, `@Version`, RLS `app_company_visible`).
  - `emp_reidentification` (`id`, `group_id`, `company_id`, `pseudonym` unique theo công ty, `employee_id` unique, `payload_enc bytea` mã hoá AES-256-GCM bằng `APP_REID_KEY`, `key_version`, `created_at`, RLS `app_company_visible`).
  - `emp_employee`: thêm `pseudonym`, `pseudonymized_at`; cho phép `date_of_birth` null (`ck_emp_employee_dob_before_hire` kiểm khi `date_of_birth is not null`); nới `phone`, `emergency_phone` lên `varchar(40)` để chứa mã `PSN`.
- `V202612162110__document_mandatory_and_attendance_location_purge.sql`:
  - `doc_type.mandatory` (`boolean not null default false`), mặc định `true` cho `CONTRACT_SCAN` và `DECISION`.
  - Partial index `ix_att_punch_location_present` trên `att_punch (company_id, work_date) where client_ip is not null or latitude is not null or longitude is not null` phục vụ job xoá vị trí chấm công sau 12 tháng chốt kỳ công.

### correspondence — sổ công văn, công văn đến và công văn đi (`TASK-071`, `V202612162020__correspondence_module.sql`)
```mermaid
erDiagram
    cor_register ||--o{ cor_letter : "đánh số trong"
    cor_letter ||--o{ cor_assignment : "chuyển xử lý"
    cor_register {
        uuid id PK
        uuid company_id
        varchar direction "INCOMING | OUTGOING"
        varchar name
        varchar code
        int year "2000..2100"
        int current_number ">= 0"
        boolean active
        boolean is_default
        bigint version
    }
    cor_letter {
        uuid id PK
        uuid company_id
        uuid register_id FK
        varchar direction "INCOMING | OUTGOING"
        int year "2000..2100"
        int number "nullable khi dự thảo"
        varchar formatted_number
        varchar subject
        varchar sender
        varchar recipient
        uuid author_account_id
        uuid workflow_request_id
        varchar last_rejection_reason
        uuid draft_attachment_id
        uuid scan_attachment_id
        varchar status "NEW..CANCELLED"
        bigint version
    }
    cor_assignment {
        uuid id PK
        uuid company_id
        uuid letter_id FK
        int position ">= 1"
        uuid assignee_employee_id
        uuid assignee_account_id
        varchar instruction
        date due_date
        varchar status "PENDING | COMPLETED"
        varchar result_note
        timestamptz completed_at
        timestamptz reminded_at
        bigint version
    }
```
- `uq_cor_register_name` `(company_id, direction, year, lower(name))`; `uq_cor_register_default` `(company_id, direction, year) where is_default and active`.
- `uq_cor_letter_register_year_number` `(register_id, year, number) where number is not null`; `uq_cor_letter_workflow_request` `(workflow_request_id) where workflow_request_id is not null`; `ck_cor_letter_direction_state` ràng buộc trạng thái–số theo hướng đến/đi.
- `uq_cor_assignment_letter_pos` `(letter_id, position)`; `ix_cor_assignment_overdue` `(due_date) where status = 'PENDING' and reminded_at is null`. Cả 3 bảng bật RLS `app_company_visible`.
- Quyền & tích hợp: `V202612162000__iam_add_correspondence_permission.sql` thêm `CORRESPONDENCE`; `V202612162010__workflow_add_outgoing_letter_template.sql` mở `OUTGOING_LETTER` trên `wf_request_type`; `V202612162020__correspondence_module.sql` bổ sung `CORRESPONDENCE_ASSIGNED` và `CORRESPONDENCE_REMINDER` vào `ntf_notification.kind`.

### Chỉ mục tối ưu truy vấn nóng (`TASK-093`, `V202612171200__perf_hot_query_indexes.sql`)
- `ix_att_punch_company_work_date` trên `att_punch (company_id, work_date)`: tăng tốc tổng hợp lượt chấm công toàn công ty khi lập bảng công tháng (`MonthInputs`).
- `ix_wf_request_company_status_from` trên `wf_request (company_id, status, from_date, submitted_at)`: phục vụ truy vấn đơn đã duyệt / đang chờ theo công ty (`ApprovedRequestReader`).
- `ix_wf_request_step_pending_reminder` trên `wf_request_step (opened_at) include (request_id) where state = 'PENDING' and reminded_at is null and opened_at is not null`: partial index cho job nhắc duyệt 15 phút/lần (`ApprovalReminderScheduler`, index-only scan).
- `ix_ntf_notification_announcement_recipient` trên `ntf_notification (announcement_id, recipient_account_id) where announcement_id is not null`: tối ưu tra cứu trạng thái đọc thông báo nội bộ theo người nhận (`AnnouncementQueryService`).
