---
id: TASK-034
title: Chấm công trên web (IP/GPS) + Nhập file máy chấm công
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G3
change: 
depends_on: [TASK-032]
assignee:
branch: feature/TASK-034-cham-cong-tren-web-ip-gps-nhap-file-may
worktree: ../HRM-TASK-034
issue:
created: 2026-12-09
plan_approved: tungnt 2026-12-12 21:46
started: 2026-12-12
done: 2026-12-13
---
# TASK-034 — Chấm công trên web (IP/GPS) + Nhập file máy chấm công
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ 150 changed lines, one obvious approach) · M (one vertical slice: 150–350, budget 500) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS and shows the plan; a human runs
     `kit-task plan-ok` (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
<!-- In your own words: the problem, who is affected, expected outcome. Link the source: issue / request / doc / plugin spec
     (set `change:` when using a spec plugin). Write a line "Source: <issue / request, who, date>" if no doc id applies.
     Facts beat guesses: what you READ or MEASURED (code paths, API responses, row counts, current behaviour) with where it came
     from — a data source: profile it first (kit-da / kit-analysis). Never invent ids — kit-trace checks them. -->
Chấm công trên web (IP/GPS). Giai đoạn: M1 (docs/plan/ROADMAP.md).

Source: US-20 (Chấm công trên web, `docs/ba/stories/US-20-cham-cong-tren-web.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-035 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Nhập file máy chấm công.
TASK-035 — Source: US-21 (Nhập file máy chấm công, `docs/ba/stories/US-21-nhap-file-may-cham-cong.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — Nhân viên đang đăng nhập có hồ sơ nhân sự gắn với tài khoản (`EmployeeFacade.profileByAccount`) tự chấm công trên web (`POST /attendance/punches`) và xem công của chính mình (`GET /attendance/my-calendar`) mà không cần quyền quản trị. HR / người có quyền `ATTENDANCE:VIEW` / `ATTENDANCE:UPDATE` / `ATTENDANCE:DELETE` (`AttendanceGuard`) cấu hình vùng chấm công theo đơn vị/chi nhánh, quản lý mẫu khai báo cột và nhập file máy chấm công theo công ty đang làm việc; người dùng không thuộc công ty bị chặn (403/404 theo RLS).
- [x] Data & validation — (1) `emp_employee.attendance_code` (`varchar(50)`, nullable, unique theo `(company_id, lower(attendance_code))` khi khác null). (2) `att_location`: `unit_id` (unique theo đơn vị), `allowed_cidrs` (`text[]`, kiểm CIDR IPv4/IPv6 hợp lệ), `latitude` (`-90..90`), `longitude` (`-180..180`), `radius_meters` (`10..10000`, bắt buộc nếu có toạ độ). (3) `att_punch`: `employee_id`, `punched_at` (`timestamptz`, giờ máy chủ khi chấm web hoặc parse từ file, làm tròn đến giây), `work_date` (`date` theo `AttendanceFacade.resolvePunchWorkDate`), `source` (`WEB` | `FILE`), `client_ip`, `latitude`, `longitude`, `import_batch_id`; unique `(company_id, employee_id, punched_at)` để chống trùng lượt. (4) `att_import_mapping`: `name` (unique theo `(company_id, lower(name))`), `attendance_code_column`, `time_mode` (`SINGLE` | `SPLIT`), `datetime_column`/`datetime_format` hoặc `date_column`/`time_column`/`date_format`/`time_format`, `header_row` (`>= 1`).
- [x] Edge cases — (1) Chi nhánh/đơn vị chưa cấu hình vùng chấm công (không có ở đơn vị lẫn đơn vị cha): mặc định từ chối (`422 ATT_OUTSIDE_ALLOWED_AREA`). (2) Chấm web chỉ cần thoả mãn **IP nằm trong CIDR HOẶC GPS nằm trong bán kính** (Haversine). (3) Bấm chấm web lặp lại trong cùng 1 giây: unique `(company_id, employee_id, punched_at)` xử lý an toàn. (4) File `.xlsx`/`.csv` có dòng trống, mã chấm công trống, sai định dạng ngày/giờ, hoặc mã không khớp nhân viên: vẫn ghi các dòng hợp lệ, trả về danh sách lỗi theo số dòng; dòng đã tồn tại (`(company_id, employee_id, punched_at)`) bỏ qua không báo lỗi (`skippedDuplicates`). (5) Ghép mã chấm công: ưu tiên khớp `emp_employee.attendance_code` (không phân biệt hoa/thường sau trim), nếu nhân viên chưa có `attendance_code` thì fallback khớp `emp_employee.code`.
- [x] Errors — `422 ATT_OUTSIDE_ALLOWED_AREA` khi ngoài vùng IP/GPS hoặc chi nhánh chưa cấu hình vùng (UI hiển thị nút "Gửi đơn giải trình" dẫn tới `/requests`). `400` khi file sai định dạng (không phải `.xlsx`/`.csv`), quá 20 MB, thiếu cột khai báo, hoặc cấu hình CIDR/GPS không hợp lệ. `409` khi trùng tên mẫu khai báo cột hoặc trùng `attendance_code` trong cùng công ty. `403/404` khi vượt quyền công ty hoặc chưa liên kết hồ sơ nhân viên (`ATT_EMPLOYEE_NOT_LINKED`).
- [x] Numbers — File máy chấm công tối đa 20 MB (~50.000 dòng), 3.000 dòng hợp lệ nhập bằng batch (`ON CONFLICT DO NOTHING` theo lô 500 dòng) hoàn thành < 2 giây; múi giờ công ty mặc định `Asia/Ho_Chi_Minh`; lịch "Công của tôi" hiển thị theo từng tháng (`YYYY-MM`).
- [x] State — Lượt chấm công chỉ tạo mới (`WEB` hoặc `FILE`), không sửa/xoá trực tiếp; nhập lại cùng file giữ nguyên lượt cũ (idempotent). Nếu kỳ công tháng đã chốt (`TASK-036` sẽ bổ sung bảng kỳ chốt), điểm mở rộng kiểm khoá kỳ sẵn sàng nối tiếp.
- [x] Integrations — Dùng `OrganizationFacade.unitAncestry` để kế thừa vùng chấm công từ đơn vị trực tiếp lên chi nhánh/đơn vị cha gần nhất; dùng `EmployeeFacade` (bổ sung tra cứu `attendanceCode` theo công ty và `profileByAccount`) để ghép mã chấm công; dùng `AttendanceFacade.resolveShift` & `resolvePunchWorkDate` để gắn `work_date` và tính đi muộn/về sớm theo `BR-16` trên lịch tháng.
- [x] Scope — Không bao gồm chốt/mở khoá bảng công tháng (`TASK-036`), không bao gồm luồng đơn giải trình chấm công (đã có ở `TASK-026`/`TASK-028`), không kết nối trực tiếp phần cứng máy chấm công qua TCP/SDK.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Khi nhập file máy chấm công (`US-21`), ghép mã chấm công với nhân viên theo cách nào? | Thêm trường `attendance_code` trên hồ sơ nhân viên; nếu trống thì fallback khớp theo `code` (Mã NV). | người dùng, 2026-12-12 |
| 2 | Nếu chi nhánh/đơn vị của nhân viên chưa cấu hình IP hay toạ độ GPS (`BR-18`), khi bấm "Chấm công" trên web xử lý thế nào? | Từ chối (mặc định đóng) — bắt buộc chi nhánh phải cấu hình ít nhất 1 IP CIDR hoặc toạ độ GPS mới chấm web được. | người dùng, 2026-12-12 |
| 3 | Phạm vi cấu hình vùng chấm công (IP/GPS) và mẫu khai báo cột nhập file? | Gắn theo đơn vị/chi nhánh (kế thừa từ đơn vị trực tiếp lên cha gần nhất) + cho phép nhiều mẫu khai báo cột (`.xlsx`/`.csv`) theo công ty. | người dùng, 2026-12-12 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tôi ở mạng văn phòng chi nhánh Hà Nội When tôi bấm Chấm công lúc 07:58 Then hệ thống ghi lượt 07:58 và hiển thị "Đã chấm công 07:58"
- [x] AC2 — Given tôi ở ngoài vùng cho phép When tôi bấm Chấm công Then hệ thống từ chối và hiển thị nút "Gửi đơn giải trình" (negative)
- [x] AC3 — Given tôi đã chấm công trong tháng When tôi mở "Công của tôi" Then thấy lượt chấm và công từng ngày của mình
- [x] AC4 — Given đã khai báo cột "Mã CC" và "Thời gian" When tôi tải file 3.000 dòng hợp lệ Then hệ thống ghi 3.000 lượt chấm và báo kết quả
- [x] AC5 — Given file có 10 dòng mã chấm công không khớp nhân viên When tôi tải lên Then các dòng khớp vẫn được ghi và 10 dòng hiện trong danh sách lỗi (negative)
- [x] AC6 — Given file chứa lượt đã nhập trước đó When tôi tải lại Then không tạo lượt trùng

## Out of scope
- Chốt/mở khoá bảng công tháng và tổng hợp công cuối tháng toàn công ty (`TASK-036`).
- Luồng gửi/duyệt đơn giải trình chấm công (đã có trong `workflow` từ `TASK-026`/`TASK-028`, chỉ điều hướng tới `/requests`).
- Kết nối trực tiếp thiết bị máy chấm công qua TCP/SDK.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. **Schema & Mã chấm công (`V202612122200__attendance_punches_and_import.sql`):**
   - Thêm cột `attendance_code varchar(50)` vào `emp_employee` kèm unique partial index `(company_id, lower(attendance_code)) where attendance_code is not null`. Cập nhật `Employee` entity/DTO/service/UI để xem/sửa `attendanceCode`, và mở rộng `EmployeeFacade` thêm `attendanceCodeMap(UUID companyId)` (trả về map `lower(code) -> employeeId` ưu tiên `attendance_code`, fallback `code` khi `attendance_code` trống).
   - Tạo `att_location` (`unit_id` unique, `allowed_cidrs text[]`, `latitude double precision`, `longitude double precision`, `radius_meters int`), `att_import_mapping` (nhiều mẫu khai báo cột theo công ty: `name`, `attendance_code_column`, `time_mode` `SINGLE|SPLIT`, `datetime_column`/`datetime_format`, `date_column`/`time_column`/`date_format`/`time_format`, `header_row`), `att_import_batch` (lưu thống kê lần nhập), và `att_punch` (`employee_id`, `punched_at`, `work_date`, `source`, `client_ip`, `latitude`, `longitude`, `import_batch_id`, unique `(company_id, employee_id, punched_at)`). Tất cả bảng `att_*` bật RLS `app_company_visible`.
2. **Chấm công web & Lịch công của tôi (`LocationMatcher`, `WebPunchService`, `MyAttendanceService`):**
   - `LocationMatcher` (thuần, có unit test): kiểm tra IP request (hỗ trợ CIDR IPv4/IPv6) hoặc khoảng cách Haversine `<= radiusMeters`. Giải vùng chấm công từ `unit_id` nhân viên đi ngược `OrganizationFacade.unitAncestry` tới đơn vị gần nhất có `att_location`; nếu không có -> từ chối `422 ATT_OUTSIDE_ALLOWED_AREA`.
   - `WebPunchService`: lấy giờ máy chủ (`Instant.now()` làm tròn đến giây), tìm `EmployeeFacade.profileByAccount`, kiểm vùng, xác định `work_date` qua `AttendanceFacade.resolvePunchWorkDate` (fallback ngày theo múi giờ công ty `Asia/Ho_Chi_Minh` nếu chưa gán ca), ghi `att_punch`.
   - `MyAttendanceService`: tổng hợp từng ngày trong tháng từ `att_punch` + `AttendanceFacade.resolveShift`, tính công ngày theo `BR-16` (có ít nhất 2 lượt trong ngày/ca hoặc vào & ra = 1 công, ngược lại 0 công; tính phút đi muộn / về sớm vượt dung sai).
3. **Nhập file máy chấm công (`TimekeeperFileParser`, `AttendanceImportService`):**
   - Thêm dependency `org.apache.poi:poi-ooxml` (`5.4.1`) vào `backend/pom.xml` để đọc `.xlsx` (OOXML là định dạng zip/XML phức tạp, thư viện chuẩn không hỗ trợ) và tự parse `.csv` UTF-8 bằng thư viện chuẩn.
   - Đọc tối đa 20 MB, ánh xạ cột theo `att_import_mapping`, ghép nhân viên theo `attendance_code` fallback `code`. Ghi các dòng hợp lệ bằng batch `INSERT ... ON CONFLICT (company_id, employee_id, punched_at) DO NOTHING` (lô 500 dòng) để 3.000 dòng chạy nhanh và idempotent; gom các dòng lỗi (mã không khớp, sai định dạng ngày/giờ) trả về cho UI.
4. **API & Frontend:**
   - Cập nhật `docs/api/openapi.yaml` trước, chạy `kit-run apigen` sinh `frontend/src/shared/api/schema.d.ts`.
   - Thêm trang `/my-attendance` ("Công của tôi" — nút CHẤM CÔNG lấy GPS trình duyệt nếu người dùng cho phép, hiện "Đã chấm công HH:mm" hoặc banner lỗi + nút "Gửi đơn giải trình" sang `/requests`, kèm lịch tháng) và `/attendance-imports` ("Nhập chấm công & Vùng chấm công" — quản lý vùng IP/GPS theo đơn vị, quản lý mẫu cột, upload `.xlsx`/`.csv` và xem chi tiết lỗi).

### Alternatives considered
- Lưu cấu hình IP/GPS trực tiếp vào bảng `org_unit` của module `organization`: loại vì làm phình `organization` với nghiệp vụ riêng của chấm công; đặt bảng `att_location` trong module `attendance` và đọc `unitAncestry` qua `OrganizationFacade` giữ ranh giới Spring Modulith sạch.
- Dùng `jdbcTemplate` cho cả CRUD thay vì JPA: giữ JPA cho `att_location`/`att_import_mapping`/`att_import_batch` (nhất quán với `att_shift`) và dùng JDBC batch `ON CONFLICT DO NOTHING` riêng cho `att_punch` khi import 3.000+ dòng để đạt hiệu năng và idempotency.

### Touches
- DB: `backend/src/main/resources/db/migration/V202612122200__attendance_punches_and_import.sql`
- Backend: `backend/pom.xml` (`poi-ooxml`), `employee` (`Employee`, `EmployeeFacade`, `EmployeeFacadeImpl`, `EmployeeService`, DTOs), `attendance` (`att_location`, `att_import_mapping`, `att_import_batch`, `att_punch`, `LocationMatcher`, `WebPunchService`, `MyAttendanceService`, `TimekeeperFileParser`, `AttendanceImportService`, controllers, `AttendanceDevSeed`).
- API & Frontend: `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts`, `frontend/src/shared/paths.ts`, `frontend/src/app/router.tsx`, `frontend/src/app/navigation.ts`, `frontend/src/features/employee/`, `frontend/src/features/attendance/`, `frontend/src/shared/i18n/{vi,en}.ts`.
- Docs: `docs/modules/attendance.md`, `docs/modules/employee.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`, `docs/qa/TASK-034.md`.

### Risks
- Proxy reverse (`X-Forwarded-For`) hoặc IPv6 localhost (`0:0:0:0:0:0:0:1`) khi test/deploy: chuẩn hoá `ClientIpResolver` đọc `X-Forwarded-For` hợp lệ khi có và fallback `remoteAddr`, hỗ trợ CIDR IPv4 lẫn IPv6.
- File Excel lớn (3.000–50.000 dòng) tốn RAM hoặc chậm khi insert từng dòng: giới hạn 20 MB, xử lý theo lô 500 dòng với `JdbcTemplate.batchUpdate` + `ON CONFLICT DO NOTHING`.
- Trùng `AtomicLong SEQ` / `employeeCodePrefix` trong IntegrationTest mới: dùng `SEQ = 960_000_000_000L` và prefix riêng (`ATT1`..).

### Slices
1. **Slice 1 (DB + Employee `attendance_code` + Location & Web Punch + My Calendar backend + tests):** Migration `V202612122200`, `Employee` `attendanceCode` + `EmployeeFacade`, `LocationMatcher` + `WebPunchService` + `MyAttendanceService` + controllers + `LocationMatcherTest` + `AttendancePunchIntegrationTest`.
2. **Slice 2 (Import Mapping & Excel/CSV Batch Import + DevSeed + tests):** Thêm `poi-ooxml`, `att_import_mapping` / `att_import_batch`, `TimekeeperFileParser`, `AttendanceImportService` (batch 500 + `ON CONFLICT DO NOTHING`), `AttendanceImportIntegrationTest` (3.000 dòng, lỗi không khớp, nhập lại chống trùng), `AttendanceDevSeed`.
3. **Slice 3 (OpenAPI + Frontend UI + Vitest):** Cập nhật `openapi.yaml`, `kit-run apigen`, cập nhật form nhân viên thêm `attendanceCode`, trang `/my-attendance` và `/attendance-imports` + `attendance-punch.test.tsx`.
4. **Slice 4 (Living docs + QA + Review + `testcov`):** Cập nhật `docs/modules/attendance.md`, `docs/modules/employee.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`, `docs/qa/TASK-034.md`, chạy sharded code review và `.agent/scripts/kit-run testcov`.

## 4. Test plan
Xem chi tiết 9 ca kiểm thử (positive, negative, boundary, security, idempotency, batch 3.000 dòng) tại [docs/qa/TASK-034.md](../../docs/qa/TASK-034.md). Viết test trước khi implement từng lát cắt và chạy `.agent/scripts/kit-run testcov`.

## 5. Implementation steps
1. Viết migration `V202612122200__attendance_punches_and_import.sql`, `Employee` `attendanceCode`, `LocationMatcher`, `WebPunchService`, `MyAttendanceService`, unit + integration tests (Red → Green) → checkpoint 1.
2. Thêm `poi-ooxml`, `att_import_mapping`, `TimekeeperFileParser`, `AttendanceImportService`, `AttendanceDevSeed`, `AttendanceImportIntegrationTest` (Red → Green) → checkpoint 2.
3. Cập nhật `docs/api/openapi.yaml`, `kit-run apigen`, UI `/my-attendance`, `/attendance-imports`, trường `attendanceCode` ở hồ sơ nhân viên, test `attendance-punch.test.tsx` → checkpoint 3.
4. Cập nhật living docs, `docs/qa/TASK-034.md`, chạy code review, sửa lỗi và chạy `.agent/scripts/kit-run testcov` → checkpoint 4 → `kit-task verify` & `kit-task finish`.

## 7. Result
- **DB & Employee:** Migration `V202612122200__attendance_punches_and_import.sql` thêm `emp_employee.attendance_code` (unique theo `(company_id, lower(attendance_code))`), `att_location`, `att_import_mapping`, `att_import_batch` và `att_punch` (unique `(company_id, employee_id, punched_at)`, RLS `app_company_visible`). Cập nhật `Employee` entity/DTO/service/UI (`attendanceCode`) và `EmployeeFacade.attendanceCodeMap`.
- **Backend (`attendance`):** `LocationMatcher` (CIDR IPv4/IPv6 + Haversine GPS, kế thừa theo `OrganizationFacade.unitAncestry`), `AttendanceLocationController/Service`, `WebPunchService`, `MyAttendanceService`, `AttendancePunchController`, `TimekeeperFileParser`/`TimekeeperCsvParser`/`TimekeeperRowParser` (Apache POI `.xlsx` + `.csv` UTF-8), `AttendanceImportMappingService`, `AttendanceImportService` (batch 500 + `ON CONFLICT DO NOTHING`), `AttendanceImportController`, `AttendanceDevSeed`.
- **API & Frontend:** Cập nhật `docs/api/openapi.yaml` + `kit-run apigen` (`schema.d.ts`), thêm `attendanceCode` vào hồ sơ nhân viên, trang `/my-attendance` (`MyAttendancePage`) và `/attendance-imports` (`AttendanceImportsPage` gồm 3 tab: nhập file, mẫu khai báo cột, vùng IP/GPS).
- **Living docs:** Đã cập nhật `docs/modules/attendance.md`, `docs/modules/employee.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`, `docs/qa/TASK-034.md`.
- **Verification:** Chạy `.agent/scripts/kit-run testcov` (bao gồm `LocationMatcherTest`, `AttendancePunchIntegrationTest`, `AttendanceImportIntegrationTest`, và toàn bộ Vitest + coverage gate) và `kit-task verify TASK-034`.

## Risks / rollback notes

## Progress log
- 2026-12-13 20:47 — Review: BLOCKER 1 fixed · MAJOR 7 fixed · MINOR 2 fixed · Spectral description fixed — by Standards & Spec Reviewers [code cd984ae929a6]
- 2026-12-12 22:49 — finished, PR to develop
- 2026-12-12 22:47 — Review: BLOCKER 1 fixed · MAJOR 7 fixed · MINOR 2 fixed — by Standards & Spec Reviewers [code 4c4c274053d2]
- 2026-12-12 22:46 — checkpoint cp-5: Slice 4: formatted and linted
- 2026-12-12 22:40 — checkpoint cp-4: Slice 4: verify gates passed
- 2026-12-12 22:36 — Review: BLOCKER 1 fixed · MAJOR 7 fixed · MINOR 2 fixed — by Standards & Spec Reviewers [code da2d8a3213b8]
- 2026-12-12 22:34 — Review: BLOCKER 1 fixed · MAJOR 7 fixed · MINOR 2 fixed — by Standards & Spec Reviewers [code 6f267f57d72a]
- 2026-12-12 22:32 — Review: BLOCKER 1 fixed · MAJOR 3 fixed · MINOR 1 fixed — by Spec & Security Reviewer [code c7468deaf14c]
- 2026-12-12 22:27 — checkpoint cp-3: Slice 3: OpenAPI, employee attendanceCode, web punch & import UI
- 2026-12-12 22:19 — checkpoint cp-2: Slice 2: timekeeper import mappings and batch import
- 2026-12-12 21:55 — checkpoint cp-1: Slice 1: branch location IP/GPS, web punch, and my-calendar
- 2026-12-12 21:46 — Plan approved by tungnt
- 2026-12-12 21:40 — started in worktree ../HRM-TASK-034 on feature/TASK-034-cham-cong-tren-web-ip-gps-nhap-file-may (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
