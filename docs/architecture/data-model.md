---
title: Application data model
status: draft
owner: kit-sa (TASK-004); chi tiết từng bảng: kit-datamodel theo từng task
updated: 2026-12-08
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
| iam_account, iam_role, iam_role_permission, iam_role_assignment | identity | Account, Role | mọi module qua `CurrentUser`/`AccessPolicy` |
| doc_file, doc_type, doc_folder, doc_document, doc_version | document | Document, Folder | employee, correspondence qua `DocumentFacade` |
| emp_employee, emp_custom_field, emp_assignment, emp_contract | employee | Employee | workflow, leave, attendance, payroll, asset, calendar, reporting |
| wf_request_type, wf_route_step, wf_request, wf_approval, wf_delegation | workflow | RequestType, Request | leave, attendance, payroll, calendar, correspondence (sự kiện) |
| lv_policy, lv_balance, lv_adjustment | leave | LeaveBalance | attendance, reporting |
| att_shift, att_shift_assignment, att_holiday, att_punch, att_timesheet, att_timesheet_day | attendance | Timesheet | payroll |
| pay_formula_set, pay_tax_table, pay_employee_salary, pay_run, pay_payslip | payroll | PayrollRun | notification (sự kiện) |
| ast_asset, ast_handover, ast_stocktake, ast_stocktake_line | asset | Asset, Stocktake | onboarding |
| onb_template, onb_checklist, onb_item | onboarding | Checklist | — |
| cal_event, cal_attendee, cal_room, cal_booking | calendar | Event, Booking | notification |
| cor_register, cor_letter, cor_assignment | correspondence | Letter | notification |
| ntf_notification, ntf_announcement, ntf_read | notification | Notification | — |
| audit_log | audit | — (append-only) | reporting (tra cứu nhật ký) |
| event_publication | Spring Modulith (outbox) | — | — |

## ERD — mô hình logic
Mô hình nghiệp vụ đầy đủ: `docs/ba/data-model.md`. ERD vật lý từng module được vẽ trong task đầu tiên chạm module đó (kit-datamodel), cùng migration.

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
| cal_booking.(room_id, during) | uuid, tstzrange | no | `EXCLUDE USING gist (room_id WITH =, during WITH &&) WHERE status <> 'cancelled'` | Chống đặt trùng (BR-33) | no |
| cor_letter.(register_id, year, number) | uuid, int, int | yes (dự thảo) | unique | Số công văn (BR-35) | no |
