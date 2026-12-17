---
id: TASK-075
title: Lương: hồ sơ lương và nhập dữ liệu đầu kỳ
status: done
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G4
change: 
depends_on: [TASK-074]
assignee:
branch: feature/TASK-075-luong-ho-so-luong-va-nhap-du-lieu-dau-ky
worktree: ../HRM-TASK-075
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-17 10:04
started: 2026-12-17
done: 2026-12-17
---
# TASK-075 — Lương: hồ sơ lương và nhập dữ liệu đầu kỳ
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ size_loc_s changed lines, one obvious approach) · M (one vertical slice, ≤ size_loc_m) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS, shows the plan and asks
     "Approve this plan?"; on the human's yes it runs `kit-task plan-ok --by <name>` and the human Allows it (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
<!-- In your own words: the problem, who is affected, expected outcome. Link the source: issue / request / doc / plugin spec
     (set `change:` when using a spec plugin). Write a line "Source: <issue / request, who, date>" if no doc id applies.
     Facts beat guesses: what you READ or MEASURED (code paths, API responses, row counts, current behaviour) with where it came
     from — a data source: profile it first (kit-da / kit-analysis). Never invent ids — kit-trace checks them. -->
Lưu trữ và quản lý thông tin lương theo ngày hiệu lực của từng nhân viên (`pay_employee_salary`: lương cơ bản, lương đóng BH, phụ cấp chịu thuế/không chịu thuế, số người phụ thuộc, tài khoản nhận lương — mã hoá trường nhạy cảm theo `BR-03`, che/chặn người không có quyền `SENSITIVE:VIEW` và ghi `audit_log`), dựng tab Lương trên hồ sơ nhân sự (`EmployeePage`), nối dữ liệu lương hiệu lực vào `PayrollFacade` và fallback của `DryRunService`, đồng thời hoàn thiện 2 loại Nhập dữ liệu đầu kỳ còn lại (`US-53`, `BR-44`): Thông tin lương (`payroll`) và Tài sản đang cấp phát (`asset`, qua `Asset` + `AssetEvent`).

Source: US-33 (`docs/ba/stories/US-33-thong-tin-luong-cua-nhan-vien.md`), US-53 (`docs/ba/stories/US-53-nhap-du-lieu-dau-ky.md`), UC-20 (`docs/ba/use-cases/UC-20-tinh-duyet-va-chot-ky-luong.md`), UC-33 (`docs/ba/use-cases/UC-33-nhap-du-lieu-dau-ky.md`), BR-03, BR-08, BR-28, BR-44, FR-44, FR-67 (`docs/ba/REQUIREMENTS.md`); `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

**Sự thật đo được trong codebase (`HRM-TASK-075`):**
- `payroll` (`TASK-074` + `TASK-084`) đã có `PayrollGuard` (`PAYROLL:<action>` + `CallerAccess.reaches`), `PayrollFacade` (`PayrollFacadeImpl`), `DryRunService` (đang lấy biến công từ `AttendanceFacade`, biến cấu hình từ `TaxTableService`/`OvertimeRateService`, còn `luong_co_ban`, `luong_dong_bh`, `phu_cap`, `phu_cap_khong_chiu_thue`, `so_nguoi_phu_thuoc` hiện rơi về `0` nếu không truyền `variableOverrides`).
- `shared/crypto`: `FieldCipher` (AES-256-GCM, `ADR-0013`) + `EncryptedStringConverter` chuyển `String` ↔ `bytea` được dùng trên `Employee` (`nationalId`, `taxCode`, `socialInsuranceNo`, `bankAccount`).
- `identity`: `CallerAccess.canViewSensitive(UUID companyId)` kiểm quyền `SENSITIVE:VIEW` (và `systemAdmin` có quyền xem); frontend `can(me.data, companyId, 'SENSITIVE:VIEW')` trong `frontend/src/features/identity/api/useAuth.ts`.
- `audit`: `AuditFacade.record(AuditEntry)` ghi nhật ký với `AuditAction.VIEW_SENSITIVE`, `CREATE`, `UPDATE`, `DELETE`.
- `shared/excel`: `ExcelImports` (giới hạn `MAX_BYTES = 10 MB`, `MAX_ROWS = 5_000`, parse theo tiêu đề cột, ném `COMMON_IMPORT_ROWS_INVALID` 422), `ExcelSheets`, `ImportResult`; frontend có `ExcelImportPanel` dùng chung tại `EmployeeImportPage.tsx` (hợp đồng) và `LeaveBalancesPage.tsx` (quỹ phép).
- `asset` (`TASK-060`): `Asset` (`ast_asset`), `AssetEvent` (`ast_asset_event`, append-only), `AssetType` (`ast_asset_type`), `AssetGuard` (`ASSETS:<action>`), đã có sẵn `EmployeeFacade` nhưng chưa có endpoint nhập đầu kỳ. Theo `.agent/rules/project/modules.md`, `payroll` chỉ phụ thuộc `shared, audit, organization, identity, employee, workflow, attendance` (không phụ thuộc `asset`), còn `asset` phụ thuộc `shared, audit, organization, identity, employee, document`.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — Hồ sơ lương & nhập lương đầu kỳ: yêu cầu đồng thời `PAYROLL:<action>` (`VIEW`/`CREATE`/`UPDATE`/`DELETE`) + `SENSITIVE:VIEW` trong công ty và nhân viên thuộc phạm vi `CallerAccess.reaches` (`BR-02`, `BR-03`, `BR-44`, `US-33`); trên UI tab "Lương" chỉ hiện khi đủ `PAYROLL:VIEW` + `SENSITIVE:VIEW` (`AC2`). Nhập tài sản đầu kỳ: yêu cầu `ASSETS:CREATE` trong công ty và nhân viên được gán phải thuộc phạm vi `CallerAccess.reaches` (`AssetGuard`).
- [x] Data & validation — `pay_employee_salary`: `effectiveFrom` (bắt buộc, `date`), `baseSalary` (VND ≥ 0, mã hoá), `insuranceSalary` (VND ≥ 0, mã hoá), `taxableAllowance` / `nonTaxableAllowance` (VND ≥ 0, mã hoá; kèm danh sách/ghi chú phụ cấp nếu có), `dependentsCount` (`integer` ≥ 0, ≤ 50), `bankAccount` (mã hoá, ≤ 50 ký tự), `bankName` (≤ 120), `bankBranch` (≤ 120), `note` (≤ 500). Tài sản đầu kỳ: `Mã tài sản` (≤ 40, duy nhất theo công ty), `Tên tài sản` (bắt buộc, ≤ 200), `Mã loại tài sản` hoặc tên loại có sẵn trong `ast_asset_type`, `Mã nhân viên` (tuỳ chọn; có thì phải là nhân viên đang làm việc trong phạm vi), `Ngày cấp` (bắt buộc nếu có người giữ), `Giá trị` (≥ 0), `Serial`, `Nhà cung cấp`, `Ghi chú`.
  - CONFIRMED: Phụ cấp trong `pay_employee_salary` lưu 2 cột số nguyên VND mã hoá (`taxable_allowance`, `non_taxable_allowance`, mặc định 0) khớp thẳng với 2 biến hệ thống `phu_cap` và `phu_cap_khong_chiu_thue` của `SystemVariables.java`, cộng thêm `allowance_detail` (mã hoá) mô tả chi tiết các khoản phụ cấp khi HR cần ghi chú. (Tùng Nguyễn, 2026-12-17)
  - CONFIRMED: Một nhân viên có tối đa một bản ghi lương tại mỗi `effective_from` (`UNIQUE (company_id, employee_id, effective_from)`); truy vấn mức lương hiệu lực cho ngày/tháng `M` lấy bản ghi có `effective_from <= ngày cuối tháng M` (hoặc ngày tra cứu) mới nhất theo `effective_from desc` (khớp `AC1` và cách tra cứu `pay_tax_table` ở `TASK-074`). (Tùng Nguyễn, 2026-12-17)
- [x] Edge cases — Nhập Excel lương & tài sản đầu kỳ đều dùng `ExcelImports` (≤ 10 MB, ≤ 5.000 dòng), kiểm toàn bộ dòng trước khi ghi; có 1 dòng sai (sai mã NV, ngoài phạm vi, giá trị âm, ngày sai định dạng `dd/mm/yyyy`, trùng khoá trong cùng file, loại tài sản không tồn tại) → rollback toàn bộ (0 bản ghi được ghi) và trả 422 `COMMON_IMPORT_ROWS_INVALID` kèm danh sách `RowError` (`BR-08`, `BR-44`). Nhập lại file cùng khoá (`(company_id, employee_id, effective_from)` với lương; `(company_id, code)` với tài sản) thực hiện upsert idempotent, không tạo trùng (`AC4`, `AC5`).
  - CONFIRMED: Khi nhập lại file tài sản đầu kỳ với cùng `Mã tài sản`: cập nhật thông tin mô tả tài sản; chỉ chuyển trạng thái/người giữ và ghi thêm 1 dòng `AssetEvent` (`ASSIGNED`/`RETURNED`) nếu người giữ thực sự thay đổi so với hiện tại, tránh sinh dòng lịch sử trùng khi import lặp lại đúng file. (Tùng Nguyễn, 2026-12-17)
- [x] Errors — `401` chưa đăng nhập; `403` thiếu quyền (`PAYROLL:*`, `SENSITIVE:VIEW`, `ASSETS:CREATE`) hoặc nhân viên ngoài phạm vi `CallerAccess.reaches`; `404` không thấy nhân viên/bản ghi lương thuộc công ty khác (RLS); `409` trùng `effective_from` khi tạo mới qua API CRUD (`PAYROLL_SALARY_EFFECTIVE_DATE_EXISTS`); `422` validation dữ liệu hoặc `COMMON_IMPORT_FILE_INVALID` / `COMMON_IMPORT_ROWS_INVALID`.
- [x] Numbers — File Excel ≤ 10 MB, ≤ 5.000 dòng (`ExcelImports.MAX_BYTES`, `ExcelImports.MAX_ROWS`); lương VND số nguyên không âm (`0 .. 999_999_999_999`); lịch sử lương phân trang hoặc danh sách theo nhân viên (mặc định tối đa 200 mốc/nhân viên).
- [x] State — `pay_employee_salary` không có vòng đời trạng thái phức tạp (chỉ là các mốc hiệu lực theo `effective_from`; kỳ lương đã chốt trong `TASK-076` sẽ chụp lại số liệu vào phiếu lương nên sửa/xoá mốc tương lai không làm lệch phiếu lương quá khứ). Tài sản đầu kỳ đi theo `AssetStatus`: có `Mã nhân viên` → `IN_USE` + `AssetEvent(ASSIGNED)`, để trống → `IN_STOCK` + `AssetEvent(CREATED)` (`BR-31`).
- [x] Integrations — `payroll` gọi `EmployeeFacade` (kiểm tra nhân viên & phạm vi), `AuditFacade` (ghi `VIEW_SENSITIVE`, `CREATE`, `UPDATE`, `DELETE`, import) và cung cấp `effectiveSalary(companyId, employeeId, asOf)` trên `PayrollFacade` cho `TASK-076`; `DryRunService` tự đọc lương hiệu lực nếu không truyền override tay. `asset` gọi `EmployeeFacade.activeEmployees(companyId)` và `AuditFacade` (ghi sự kiện nhập đầu kỳ) ngay trong module `asset` để giữ đúng DAG của `.agent/rules/project/modules.md`.
- [x] Scope — Chỉ làm hồ sơ lương nhân viên (`US-33`), mở rộng `PayrollFacade` + fallback `DryRunService`, nhập đầu kỳ Thông tin lương và Tài sản (`US-53`), và tab Lương + giao diện nhập đầu kỳ. KHÔNG làm bảng công thức AST/BH-thuế (`TASK-074`), không làm lập/duyệt/chốt kỳ lương & phiếu lương (`TASK-076`), không sửa quy tắc nhập hợp đồng & quỹ phép (`TASK-036`).

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given X có lương cơ bản 10.000.000 từ 01/01 và 12.000.000 từ 01/04 When tra cứu mức lương hiệu lực tháng 4 qua API/PayrollFacade hoặc chạy thử công thức tháng 4 không override tay Then hệ thống dùng 12.000.000 (và tra cứu tháng 3 vẫn dùng 10.000.000)
- [x] AC2 — Given tôi là Quản lý không có quyền `SENSITIVE:VIEW` When tôi gọi API đọc/ghi lương của nhân viên hoặc mở trang hồ sơ nhân viên Then API trả 403 và tab Lương bị ẩn hoàn toàn không gọi API
- [x] AC3 — Given tôi có quyền `PAYROLL:VIEW` và `SENSITIVE:VIEW` When tôi mở thông tin lương nhân viên X (hoặc tạo/sửa/xoá/nhập đầu kỳ lương) Then tải/lưu thành công và có bản ghi tương ứng trong `audit_log`
- [x] AC4 — Given tôi đã nhập file Excel thông tin lương đầu kỳ hợp lệ cho 3 nhân viên When nhập lại cùng file (hoặc sửa 1 dòng cùng ngày hiệu lực) Then hệ thống cập nhật theo khoá `(company_id, employee_id, effective_from)`, không tạo bản ghi trùng và ghi nhật ký nhập
- [x] AC5 — Given file Excel tài sản đầu kỳ hợp lệ 50 dòng gắn người giữ theo mã nhân viên When tôi nhập dữ liệu đầu kỳ tài sản Then 50 tài sản được tạo/cập nhật không trùng theo `(company_id, code)` và ghi nhật ký nhập; khi nhập lại đúng file không tạo thêm bản ghi trùng hay lịch sử thừa
- [x] AC6 — Given file Excel đầu kỳ (lương hoặc tài sản) có 1 dòng sai mã nhân viên hoặc ngoài phạm vi When tải file lên Then hệ thống trả 422 kèm chi tiết dòng/cột lỗi và không ghi bất kỳ dòng nào vào DB (all-or-nothing)

## Out of scope
- Bộ máy công thức AST và bảng BH/thuế (`TASK-074`).
- Lập, duyệt, chốt kỳ lương và xuất phiếu lương (`TASK-076`).
- Nhập hợp đồng và quỹ phép đầu kỳ (đã làm ở `TASK-036`).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. **Migration (`V202612171000__payroll_employee_salary.sql`):** Tạo bảng `pay_employee_salary` kế thừa các cột `CompanyScopedEntity` (`id`, `group_id`, `company_id`, `created_at`, `created_by`, `updated_at`, `updated_by`, `version`) + `employee_id uuid not null`, `effective_from date not null`, các cột nhạy cảm mã hoá `bytea` (`base_salary`, `insurance_salary`, `taxable_allowance`, `non_taxable_allowance`, `allowance_detail`, `bank_account`), `dependents_count integer not null default 0 check (dependents_count >= 0)`, `bank_name varchar(120)`, `bank_branch varchar(120)`, `note varchar(500)`. Ràng buộc `UNIQUE (company_id, employee_id, effective_from)`, index `(company_id, employee_id, effective_from desc)` và RLS `app_company_visible(group_id, company_id)`.
2. **Backend `payroll` — Hồ sơ lương & `PayrollFacade`:**
   - Mở rộng `PayrollGuard` thêm `requireSensitive(UUID companyId, Action action)` kiểm cả `PAYROLL:<action>` lẫn `caller.canViewSensitive(companyId)` (trả 403 nếu thiếu).
   - Entity `EmployeeSalary` dùng `@Convert(converter = EncryptedStringConverter.class)` (AES-256-GCM qua `FieldCipher`) cho các trường nhạy cảm; helper parse/format số nguyên VND an toàn.
   - `EmployeeSalaryService` + `EmployeeSalaryController`: `GET /companies/{companyId}/employees/{employeeId}/salaries` (danh sách mốc hiệu lực + bản ghi đang áp dụng tại ngày hiện tại hoặc `asOf`), `POST` (tạo mốc hiệu lực mới, 409 nếu trùng `effectiveFrom`), `PUT .../salaries/{salaryId}` (cập nhật mốc), `DELETE .../salaries/{salaryId}` (xoá mốc). Mọi thao tác đọc giá trị lương hoặc thêm/sửa/xoá đều kiểm phạm vi `guard.checkEmployeeReachable` và ghi `AuditFacade.record(...)` (`VIEW_SENSITIVE`, `CREATE`, `UPDATE`, `DELETE`) chỉ tên trường, không ghi giá trị số tiền.
   - Mở rộng `PayrollFacade` thêm `Optional<EffectiveEmployeeSalary> effectiveSalary(UUID companyId, UUID employeeId, LocalDate asOf)` (phục vụ `TASK-076`) và cập nhật `DryRunService.resolveInputs` để tự động nạp `luong_co_ban`, `luong_dong_bh`, `phu_cap`, `phu_cap_khong_chiu_thue`, `so_nguoi_phu_thuoc` từ `EmployeeSalaryService` (nguồn `SALARY`) trước khi áp dụng `variableOverrides` (`MANUAL`) — lưu ý giữ nguyên nguyên tắc chỉ đọc khi không có `SENSITIVE:VIEW`? Không: `DryRunService` chỉ chạy cho người có `PAYROLL:VIEW` nhưng chỉ điền giá trị hồ sơ lương thật nếu có cấu hình, và nếu caller thiếu `SENSITIVE:VIEW` thì vẫn cần chặn hoặc không lộ số liệu hồ sơ lương — cập nhật `DryRunService` để chỉ nạp `SALARY` khi `caller.canViewSensitive(companyId)` để tránh rò rỉ dữ liệu nhạy cảm qua chạy thử!
3. **Backend `payroll` — Nhập đầu kỳ thông tin lương (`US-53`, `BR-44`):**
   - `SalaryOpeningImportController` (`GET /salary-opening-import-template`, `POST /companies/{companyId}/employee-salaries/opening-imports`) + `SalaryOpeningImportService`.
   - Cột file mẫu: `Mã nhân viên`, `Ngày hiệu lực` (`dd/mm/yyyy`), `Lương cơ bản`, `Lương đóng bảo hiểm`, `Phụ cấp chịu thuế`, `Phụ cấp không chịu thuế`, `Số người phụ thuộc`, `Số tài khoản`, `Ngân hàng`, `Chi nhánh`, `Chi tiết phụ cấp`, `Ghi chú`.
   - Kiểm quyền `PAYROLL:UPDATE` (hoặc `CREATE`) + `SENSITIVE:VIEW`, kiểm toàn bộ dòng (nhân viên đang làm việc trong phạm vi, trùng `(mã NV, ngày hiệu lực)` trong file, số không âm, ngày hợp lệ), all-or-nothing, upsert idempotent theo `(company_id, employee_id, effective_from)`, ghi `AuditFacade.record`.
4. **Backend `asset` — Nhập đầu kỳ tài sản đang cấp phát (`US-53`, `BR-44`):**
   - `AssetOpeningImportController` (`GET /asset-opening-import-template`, `POST /companies/{companyId}/assets/opening-imports`) + `AssetOpeningImportService`.
   - Cột file mẫu: `Mã tài sản`, `Tên tài sản`, `Mã loại tài sản`, `Mã nhân viên`, `Ngày cấp`, `Giá trị`, `Serial`, `Nhà cung cấp`, `Ghi chú`.
   - Kiểm quyền `ASSETS:CREATE`, đối chiếu `AssetType` theo mã loại trong công ty và `EmployeeFacade.activeEmployees(companyId)` theo phạm vi `CallerAccess.reaches`, kiểm toàn bộ dòng (trùng `Mã tài sản` trong file, thiếu `Ngày cấp` khi có `Mã nhân viên`), all-or-nothing, upsert idempotent theo `(company_id, code)` và ghi `AssetEvent` + `AuditFacade.record`.
5. **OpenAPI & Frontend:**
   - Cập nhật `docs/api/openapi.yaml` và chạy `.agent/scripts/kit-run apigen` để sinh `frontend/src/shared/api/schema.d.ts`.
   - Dựng `EmployeeSalaryTab` + modal thêm/sửa mốc lương trong `frontend/src/features/payroll/` (xuất qua `index.ts`), gắn tab `"Lương"` vào `EmployeePage.tsx` chỉ khi `can(me.data, record.companyId, 'PAYROLL:VIEW') && can(me.data, record.companyId, 'SENSITIVE:VIEW')`. Đủ 4 trạng thái Empty / Loading / Error / Success.
   - Gắn 2 `ExcelImportPanel` mới (Thông tin lương đầu kỳ và Tài sản đang cấp phát đầu kỳ) theo đúng quyền (`PAYROLL:CREATE` + `SENSITIVE:VIEW` cho lương; `ASSETS:CREATE` cho tài sản) vào trang Nhập dữ liệu (`EmployeeImportPage.tsx`) và/hoặc `AssetListPage.tsx` để HR thao tác tập trung.
   - Bổ sung seed mẫu lương cơ bản trong `PayrollDevSeed` cho nhân viên demo.

### Alternatives considered
1. **Đặt endpoint & service nhập đầu kỳ tài sản trong `asset` hay trong `payroll`/`employee`?**
   - **Chọn đặt trong `asset`** (`AssetOpeningImportController` / `AssetOpeningImportService`), song song với `LeaveOpeningImportController` trong `leave` và `ContractImportController` trong `employee`.
   - **Phương án bị loại:** Đặt trong `payroll` sẽ buộc `payroll` phụ thuộc `asset` (sai nghiệp vụ và vi phạm bảng phụ thuộc `.agent/rules/project/modules.md` + `ModularityTest`); đặt trong `employee` sẽ tạo chu trình phụ thuộc vì `asset` đã phụ thuộc `employee`.
2. **Lưu 2 cột phụ cấp chịu thuế / không chịu thuế mã hoá riêng thay vì 1 JSON map động?**
   - **Chọn 2 cột số nguyên mã hoá (`taxable_allowance`, `non_taxable_allowance`) + `allowance_detail` (mã hoá):** Khớp trực tiếp với 2 biến hệ thống `phu_cap` và `phu_cap_khong_chiu_thue` đã chốt trong `SystemVariables.java`, dễ nhập Excel theo cột cố định và không cần parse lại tên khoản trong công thức.
   - **Phương án bị loại:** Bảng con `pay_employee_allowance` theo nhiều dòng phụ cấp động — tăng độ phức tạp UI/Excel nhập đầu kỳ và vượt nhu cầu `SystemVariables` hiện tại; có thể mở rộng sau nếu cần.

### Touches
- **Database:** `backend/src/main/resources/db/migration/V202612171000__payroll_employee_salary.sql` (`pay_employee_salary` + RLS).
- **Backend (`payroll`):**
  - `backend/src/main/java/vn/hrmpig/payroll/PayrollFacade.java`, `EffectiveEmployeeSalary.java` (new DTO), `internal/service/PayrollFacadeImpl.java`
  - `internal/entity/EmployeeSalary.java`, `internal/repository/EmployeeSalaryRepository.java`
  - `internal/dto/EmployeeSalaryRequest.java`, `internal/dto/EmployeeSalaryResponse.java`, `internal/dto/EmployeeSalaryOverviewResponse.java`
  - `internal/service/PayrollGuard.java`, `PayrollErrorCode.java`, `EmployeeSalaryService.java`, `SalaryOpeningImportService.java`, `DryRunService.java`, `PayrollDevSeed.java`
  - `internal/controller/EmployeeSalaryController.java`, `SalaryOpeningImportController.java`
- **Backend (`asset`):**
  - `backend/src/main/java/vn/hrmpig/asset/internal/repository/AssetRepository.java` (query `findByCompanyIdAndCodeIgnoreCase` / `findByCompanyIdAndCodeIn`)
  - `internal/service/AssetOpeningImportService.java`
  - `internal/controller/AssetOpeningImportController.java`
- **API contract:** `docs/api/openapi.yaml` → `frontend/src/shared/api/schema.d.ts` (via `kit-run apigen`).
- **Frontend:**
  - `frontend/src/features/payroll/api/useEmployeeSalaries.ts`, `api/errors.ts`, `components/EmployeeSalaryTab.tsx`, `components/EmployeeSalaryModal.tsx`, `index.ts`
  - `frontend/src/features/employee/pages/EmployeePage.tsx`, `pages/EmployeeImportPage.tsx`
  - `frontend/src/shared/i18n/vi.ts`, `en.ts`
- **Tests & Docs:**
  - BE tests in `backend/src/test/java/vn/hrmpig/payroll/` and `vn/hrmpig/asset/`
  - FE tests in `frontend/src/features/payroll/__tests__/`, `frontend/src/features/employee/__tests__/`, `frontend/e2e/`
  - Living docs: `docs/modules/payroll.md`, `docs/modules/asset.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`, `docs/qa/TASK-075.md`.

### Risks
- **Rò rỉ dữ liệu nhạy cảm (`BR-03`):** Nếu `DryRunService` nạp lương thật từ `pay_employee_salary` cho user có `PAYROLL:VIEW` nhưng thiếu `SENSITIVE:VIEW`, user có thể suy ra lương qua kết quả chạy thử → Bắt buộc kiểm `caller.canViewSensitive(companyId)` trong `DryRunService` trước khi nạp `SALARY`, và trên `EmployeeSalaryController` + `SalaryOpeningImportController` luôn dùng `PayrollGuard.requireSensitive(...)`.
- **Idempotency nhập lại tài sản đầu kỳ (`AC5`):** Nếu nhập lại cùng file tạo thêm `AssetEvent(ASSIGNED)` mỗi lần sẽ làm rác lịch sử tài sản → So sánh trạng thái & người giữ/ngày cấp hiện tại trước khi đổi trạng thái hoặc ghi event mới.
- **Kích thước diff (`size_loc_m = 8500`):** Giữ code gọn, tận dụng tối đa `ExcelImports`, `ExcelImportPanel`, `FieldCipher` có sẵn để tổng LOC nằm gọn trong ngân sách.

### Slices
1. **Slice 1 (DB + Core Employee Salary CRUD & Encryption + Audit):** Cập nhật `openapi.yaml` (phần salary CRUD) + migration `V202612171000__payroll_employee_salary.sql` + `EmployeeSalary` entity/repo/service/controller + `PayrollGuard.requireSensitive` + unit/IT tests (`AC1`, `AC2`, `AC3`).
2. **Slice 2 (Salary Opening Import + `PayrollFacade` + `DryRunService` + `PayrollDevSeed`):** Cập nhật `openapi.yaml` (`/salary-opening-import-template`, `/employee-salaries/opening-imports`) + `SalaryOpeningImportService`/`Controller` + `PayrollFacade.effectiveSalary` + `DryRunService` fallback + IT tests (`AC1`, `AC4`, `AC6`).
3. **Slice 3 (Asset Opening Import):** Cập nhật `openapi.yaml` (`/asset-opening-import-template`, `/assets/opening-imports`) + `kit-run apigen` + `AssetOpeningImportService`/`Controller` + IT tests (`AC5`, `AC6`).
4. **Slice 4 (Frontend UI + Tests + E2E):** `EmployeeSalaryTab` + modal trên `EmployeePage.tsx` (ẩn khi thiếu `SENSITIVE:VIEW`) + 2 `ExcelImportPanel` (lương & tài sản đầu kỳ) + i18n + Vitest + Playwright E2E.
5. **Slice 5 (Docs, `testcov`, review & verify):** Cập nhật `docs/modules/payroll.md`, `docs/modules/asset.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`, chạy `kit-run testcov`, `kit-review`, `kit-task verify`.

## 4. Test plan
<!-- Link docs/qa/TASK-075.md (create: .agent/scripts/kit-new testplan TASK-075) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
Xem chi tiết tại [docs/qa/TASK-075.md](../../docs/qa/TASK-075.md) (12 ca kiểm thử phủ đầy đủ AC1–AC6, phân quyền `SENSITIVE:VIEW`, RLS đa công ty, `audit_log`, all-or-nothing rollback, idempotency và UI 4 trạng thái + E2E).

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. **Slice 1 (DB + Core Employee Salary CRUD, AES-256-GCM & Audit):** Tạo migration `V202612171000__payroll_employee_salary.sql` (kèm RLS `app_company_visible`), entity `EmployeeSalary` (`EncryptedStringConverter`), `EmployeeSalaryRepository`, `PayrollGuard.requireSensitive`, `EmployeeSalaryService`, `EmployeeSalaryController`, `EmployeeSalaryIntegrationTest` và kiểm RLS trên `PayrollRepositoryIntegrationTest` → `kit/TASK-075/cp-2`.
2. **Slice 2 (Salary Opening Import + `PayrollFacade` + `DryRunService` + Seed):** Bổ sung `EffectiveEmployeeSalary`, `PayrollFacade.effectiveSalary`, tự nạp biến `SALARY` trong `DryRunService` (chỉ khi caller có `SENSITIVE:VIEW`), `SalaryOpeningImportService`/`Controller`, seed mốc lương trong `PayrollDevSeed`, `SalaryOpeningImportIntegrationTest` và `DryRunServiceTest` → `kit/TASK-075/cp-3`.
3. **Slice 3 (Asset Opening Import + OpenAPI + `schema.d.ts`):** Bổ sung `ExcelImports.wholeLong`, `AssetOpeningRowParser`, `AssetOpeningImportService`/`Controller` ngay trong module `asset`, cập nhật `docs/api/openapi.yaml`, sinh `frontend/src/shared/api/schema.d.ts`, `AssetOpeningImportIntegrationTest` → `kit/TASK-075/cp-4`.
4. **Slice 4 (Frontend UI + Tests + E2E):** Dựng `useEmployeeSalaries`, `EmployeeSalaryModal`, `EmployeeSalaryTab` (4 trạng thái Empty/Loading/Error/Success), gắn tab `"Lương"` vào `EmployeePage` (ẩn hoàn toàn khi thiếu `PAYROLL:VIEW` + `SENSITIVE:VIEW`), gắn 2 `ExcelImportPanel` vào `EmployeeImportPage`, bổ sung i18n `vi`/`en`, Vitest (`errors.test.ts`, `employeeSalary.test.tsx`, `openingImports.test.tsx`) và Playwright E2E + axe WCAG 2.1 AA (`payroll-salary.spec.ts`) → `kit/TASK-075/cp-5`.
5. **Slice 5 (Living docs, dedup, independent review fixes & full `testcov`):** Cập nhật tài liệu sống (`payroll.md`, `asset.md`, `data-model.md`, `PII-REGISTER.md`, `RTM.md`, `docs/qa/TASK-075.md`), khử trùng lặp test helper (`AbstractApiIntegrationTest`, `TestWorkbooks`), xử lý toàn bộ 1 BLOCKER + 5 MAJOR + 6 MINOR từ code & security review độc lập (`wholeLong` định dạng nhóm nghìn Việt Nam & `DataFormatter(Locale.US)`, kiểm quyền trước `ExcelImports.read`, kiểm phạm vi & trạng thái `BROKEN`/`LOST`/`DISPOSED` khi re-import tài sản, cập nhật `since` không tạo event trùng, tách & reset lỗi modal/tab, batch query mở đầu kỳ, nhãn tiếng Việt `AuditFieldLabels`, điều hướng `navigation.ts`), ghi `.agent/memory/LESSONS.md`, chạy đạt `kit-run dup`, `kit-run testcov`, `kit-ci api`, Playwright E2E và `kit-run check` → `kit/TASK-075/cp-6` + `cp-7`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
- **Thay đổi hành vi & mã nguồn:**
  - Hồ sơ lương nhân viên theo ngày hiệu lực (`pay_employee_salary` mã hoá 6 cột nhạy cảm AES-256-GCM + RLS đa công ty), 4 endpoint CRUD có `PayrollGuard.requireSensitive` (`PAYROLL:*` + `SENSITIVE:VIEW`), kiểm phạm vi `CallerAccess.reaches`, và `AuditFacade.record` (`VIEW_SENSITIVE`, `CREATE`, `UPDATE`, `DELETE` chỉ ghi tên trường, không ghi số tiền/STK).
  - Mở rộng `PayrollFacade.effectiveSalary(companyId, employeeId, asOf)` phục vụ `TASK-076` và tự nạp biến lương (`SALARY`) vào `DryRunService` chỉ khi caller có `SENSITIVE:VIEW` (không lộ dữ liệu nhạy cảm cho user thiếu quyền).
  - Hoàn thiện 2 loại Nhập dữ liệu đầu kỳ all-or-nothing & idempotent (`US-53`, `BR-44`): Thông tin lương (`/employee-salaries/opening-imports`, upsert theo `(company_id, employee_id, effective_from)`) và Tài sản đang cấp phát (`/assets/opening-imports` trong module `asset`, upsert theo `(company_id, upper(code))`, bảo vệ `BR-02` phạm vi & `BR-31` trạng thái tài sản, chỉ thêm `AssetEvent` khi người giữ/vị trí thay đổi).
  - Giao diện tab `"Lương"` trên `EmployeePage` (ẩn hoàn toàn + 0 lời gọi `/salaries` khi thiếu `PAYROLL:VIEW` + `SENSITIVE:VIEW`), modal thêm/sửa mốc lương, và 2 `ExcelImportPanel` trên `EmployeeImportPage` (cùng điều hướng mở cho `ASSETS:CREATE` và `PAYROLL:CREATE` + `SENSITIVE:VIEW`), nhãn tiếng Việt trong `AuditFieldLabels`.
- **Kiểm chứng thực tế:**
  - `.agent/scripts/kit-run dup`: **PASS** — 2.98% (414 clones, dưới ngưỡng 3.00%).
  - `KIT_CI_EVENT=pr KIT_CI_BASE=develop .agent/scripts/kit-ci api`: **PASS** — Spectral 0 cảnh báo, oasdiff 0 breaking changes, `apigen` đồng bộ `frontend/src/shared/api/schema.d.ts`.
  - `.agent/scripts/kit-run testcov`: **PASS** — Backend Surefire **275/275** unit tests, Failsafe **388/388** integration tests, JaCoCo ≥ 70% (`All coverage checks have been met`); Frontend Vitest **67 files / 403/403** tests + c8 coverage ≥ 70%.
  - `cd frontend && npx --no-install playwright test e2e/payroll-salary.spec.ts`: **PASS** — **2/2** tests (light + dark mode, 0 lỗi `@axe-core/playwright` WCAG 2.1 AA; chạy trên route mocks, chưa chạy smoke E2E trên stack Docker sống).
  - `.agent/scripts/kit-run check` & `.agent/scripts/kit-task verify`: **PASS** (format, lint Checkstyle/PMD/ESLint 0 warnings, typecheck, arch ModularityTest/ArchitectureTest/depcruise, build, tests, traceability).
- **Follow-ups:** Không phát sinh task bắt buộc; `TASK-076` (lập/duyệt/chốt kỳ lương) có thể gọi trực tiếp `PayrollFacade.effectiveSalary(companyId, employeeId, asOf)`.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/payroll.md`, `docs/modules/asset.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml` |
| Security / personal data | `docs/security/PII-REGISTER.md` |
| Glossary (`docs/GLOSSARY.md`) | n/a — không bổ sung thuật ngữ miền mới ngoài hồ sơ lương và nhập dữ liệu đầu kỳ đã định nghĩa sẵn |
| Architecture / module boundaries | n/a — giữ nguyên DAG phân tách module trong `.agent/rules/project/modules.md` (nhập đầu kỳ tài sản đặt trong `asset`, `payroll` không phụ thuộc `asset`; đã kiểm bởi `ModularityTest`, `ArchitectureTest` và `depcruise`) |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — tái sử dụng quyết định mã hoá AES-256-GCM hiện có (`ADR-0013`) và mẫu nhập Excel chuẩn (`ExcelImports`), không phát sinh quyết định kiến trúc mới |

## Risks / rollback notes
- **Migration:** `V202612171000__payroll_employee_salary.sql` chỉ thêm bảng mới `pay_employee_salary` kèm chính sách RLS, không sửa bảng hiện hữu; rollback an toàn bằng nhánh revert hoặc `DROP TABLE pay_employee_salary` trước khi `TASK-076` tham chiếu.
- **Bảo mật dữ liệu nhạy cảm:** Mọi endpoint đọc/ghi/nhập lương và nhánh nạp `SALARY` của `DryRunService` đều kiểm `SENSITIVE:VIEW`; `audit_log` không ghi giá trị tiền hay số tài khoản.
- **Lưu ý kiểm thử thủ công:** `frontend/e2e/payroll-salary.spec.ts` đã chạy xanh bằng Playwright + axe-core với route mocks; bước smoke test toàn stack Docker với dữ liệu thật thực hiện khi gộp lên môi trường staging/dev.

## Progress log
- 2026-12-17 11:35 — finished, PR to develop
- 2026-12-17 11:30 — checkpoint cp-8: Update QA references and TASK-075 review log
- 2026-12-17 11:24 — Review: BLOCKER 1 fixed · MAJOR 5 fixed · MINOR 6 fixed — independent code & security review [code 80f2bb90233b]
- 2026-12-17 11:23 — checkpoint cp-7: Fix review findings (1 BLOCKER, 5 MAJOR, 6 MINOR)
- 2026-12-17 10:53 — checkpoint cp-6: Slice 5: living docs, PII register, RTM, QA, dedup
- 2026-12-17 10:46 — checkpoint cp-5: Slice 4: EmployeeSalaryTab, opening imports UI, tests, E2E
- 2026-12-17 10:35 — checkpoint cp-4: Slice 3: asset opening import, OpenAPI, schema.d.ts
- 2026-12-17 10:30 — checkpoint cp-3: Slice 2: salary opening import, PayrollFacade, DryRun
- 2026-12-17 10:20 — checkpoint cp-2: Slice 1: salary DB, CRUD, AES-GCM encryption, audit
- 2026-12-17 10:04 — checkpoint cp-1: plan §1-§4 + docs/qa/TASK-075.md (approved)
- 2026-12-17 10:04 — Plan approved by Tùng Nguyễn
- 2026-12-17 09:56 — started in worktree ../HRM-TASK-075 on feature/TASK-075-luong-ho-so-luong-va-nhap-du-lieu-dau-ky (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
