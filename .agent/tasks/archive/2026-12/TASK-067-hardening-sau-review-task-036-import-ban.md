---
id: TASK-067
title: Hardening sau review TASK-036: import, bảng công và test lệch múi giờ
status: done
type: fix
priority: P2
tags: []
size: M
template: 4
goal_ref: G?
change: 
depends_on: []
assignee:
branch: fix/TASK-067-hardening-sau-review-task-036-import-ban
worktree: ../HRM-TASK-067
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-16 10:45
started: 2026-12-16
done: 2026-12-16
---
# TASK-067 — Hardening sau review TASK-036: import, bảng công và test lệch múi giờ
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

Source: review code TASK-036 (code-reviewer, 2026-12-16) — các mục MINOR chưa sửa trong TASK-036; cùng lỗi test chạy CI đêm 2026-12-15.

Các điểm cần làm cứng (đã đọc code khi review TASK-036):
- `WiseEyeMatrixParser` đặt ngày theo vị trí cột (`layout.from().plusDays(i)`), không đối chiếu số ngày ở tiêu đề → thiếu/thừa một cột làm lệch toàn bộ giờ chấm.
- `LeaveOpeningImportService`: kiểm "đã có số dư đầu kỳ" bằng đọc không khoá → hai lần tải lên cùng lúc cộng đôi số dư.
- `TimesheetService.openDraft`: hai lần tính lại đầu tiên cùng lúc cùng chèn bảng công → lỗi `uq_att_timesheet_month` thành 500.
- `TimesheetViews`: bảng công đã chốt lọc dòng theo dữ liệu nhân viên hiện tại (`employedBetween`) → sửa ngày nghỉ việc/vào làm sau khi chốt làm mất dòng đã chốt khỏi màn hình và file xuất.
- `ExcelImports`: ô công thức trả về công thức, không phải giá trị (thiếu evaluator/giá trị cache) → `=DATE(…)` bị coi là sai định dạng.
- Bốn service chấm công/đơn tự tạo `Clock.systemUTC()` thay vì tiêm bean `Clock` → test không điều khiển được thời gian.
- `ContractIntegrationTest.expiringContractIsLabelledAndHrNotified` dùng `LocalDate.now()` (giờ máy, +7) trong khi server dùng UTC → đỏ khi CI chạy 00:00–07:00 giờ Việt Nam.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: không đổi quyền; giữ nguyên `guard`/`CallerAccess` của TASK-036 (HR quản lý công ty, phạm vi dữ liệu theo vai trò).
- [x] Data & validation — tiêu đề Wise Eye: dãy số ngày ở hàng "Mã nhân viên" phải trùng từng ngày của kỳ "Từ ngày … đến ngày …"; ô công thức Excel đọc giá trị đã lưu trong tệp (cached), không tính lại.
- [x] Edge cases — hai lần tải số dư đầu kỳ cùng lúc; hai lần tính bảng công đầu tiên cùng lúc; nhân viên nghỉ việc/sửa ngày vào làm sau khi chốt; ô công thức không có giá trị lưu hoặc lỗi (#REF!).
- [x] Errors — Wise Eye lệch cột: 400 `ATT_INVALID_IMPORT_FILE` "Cột ngày không khớp kỳ …" (giữ cơ chế `WiseEyeLayout.notWiseEye` đã map sẵn trên frontend); số dư đầu kỳ trùng do tải đồng thời: 422 lỗi dòng "Nhân viên đã có số dư đầu kỳ năm …" (như khi tải tuần tự); tính bảng công đồng thời: lần sau chờ lần trước, không còn 500/409.
- [x] Numbers — n/a: không thêm giới hạn mới; khoá chỉ giữ trong một giao dịch.
- [x] State — n/a: không đổi trạng thái DRAFT/CLOSED; bảng đã chốt chỉ đổi cách chọn dòng hiển thị.
- [x] Integrations — n/a: không gọi hệ thống ngoài.
- [x] Scope — xem "Out of scope".

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Tệp Wise Eye có cột ngày không khớp kỳ (thiếu/thừa/sai thứ tự): từ chối cả tệp hay tự ghép theo số ngày ở tiêu đề? | Từ chối cả tệp với thông báo rõ ("Cột ngày không khớp kỳ …") | Tùng Nguyễn / 2026-12-16 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Cho tệp Wise Eye có kỳ 01/11–30/11 nhưng hàng tiêu đề thiếu hoặc thừa một cột ngày (hoặc số ngày sai thứ tự), Khi HR tải lên, Thì hệ thống từ chối cả tệp (400 `ATT_INVALID_IMPORT_FILE`, "Cột ngày không khớp kỳ …") và không ghi giờ chấm nào.
- [x] AC2 — Cho tệp Wise Eye có cột ngày khớp đúng kỳ, Khi HR tải lên, Thì giờ chấm được gán đúng ngày ghi ở tiêu đề (như hiện nay).
- [x] AC3 — Cho đã có một dòng "Số dư đầu kỳ" của nhân viên A năm 2026 được ghi bởi một lần tải khác chạy song song, Khi lần tải thứ hai ghi cùng nhân viên và năm, Thì CSDL từ chối bản ghi trùng (chỉ mục duy nhất), lần tải đó trả 422 lỗi dòng "Nhân viên đã có số dư đầu kỳ năm 2026" và số dư không bị cộng đôi.
- [x] AC4 — Cho tháng chưa có bảng công, Khi hai yêu cầu tính bảng công đầu tiên chạy cùng lúc, Thì cả hai thành công (200), chỉ có một bảng công của tháng đó và không có lỗi 500/409.
- [x] AC5 — Cho bảng công tháng 11 đã chốt có dòng của nhân viên B, Khi HR sửa ngày nghỉ việc/ngày vào làm của B ra ngoài tháng 11 sau khi chốt, Thì màn xem và file xuất bảng công tháng 11 vẫn có dòng của B như lúc chốt.
- [x] AC6 — Cho tệp Excel nhập dữ liệu có ô ngày là công thức (`=DATE(2026;1;15)`) và ô số là công thức, Khi HR tải lên, Thì hệ thống đọc giá trị đã lưu của ô (2026-01-15, số) thay vì báo sai định dạng; ô công thức lỗi hoặc không có giá trị lưu được coi là trống.
- [x] AC7 — Cho các service bảng công và đơn từ, Khi test đặt một `Clock` cố định, Thì thời điểm tính/chốt/duyệt/thu hồi ghi theo `Clock` đó (các service dùng bean `Clock` chung thay vì tự tạo `Clock.systemUTC()`).
- [x] AC8 — Cho CI chạy lúc 00:00–07:00 giờ Việt Nam, Khi chạy `ContractIntegrationTest.expiringContractIsLabelledAndHrNotified`, Thì test vẫn xanh vì ngày "hôm nay" lấy theo cùng `Clock` với server.

## Out of scope
- Đổi múi giờ dùng chung của server (`ClockConfig` UTC) sang giờ Việt Nam: ngày hết hạn hợp đồng hiện tính theo UTC (lệch 1 ngày từ 00:00–07:00) — cần quyết định riêng (task sau nếu muốn).
- `AuditFacadeImpl` tự tạo `Clock.systemUTC()`: ngoài phạm vi chấm công/đơn từ.
- Đổi giao diện; đổi API (không thêm endpoint, không đổi schema response).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
1. **Wise Eye (AC1–2):** `WiseEyeLayout.layoutOf` đọc giá trị số của từng ô ngày ở hàng tiêu đề và so với `from.plusDays(i).getDayOfMonth()`; số cột khác số ngày của kỳ hoặc một số lệch → `notWiseEye("Cột ngày không khớp kỳ …")`. `WiseEyeMatrixParser.readTimes` giữ cách gán theo vị trí (đã được kiểm khớp).
2. **Số dư đầu kỳ (AC3):** migration thêm chỉ mục duy nhất một phần `lv_adjustment (employee_id, year) where reason = 'Số dư đầu kỳ'`. `LeaveBalanceRecordRepository.acquireLedgerLock` lấy `pg_advisory_xact_lock` theo `(employeeId, year)` trước `findForUpdateByEmployeeIdAndYear` (dùng trong cả `LeaveOpeningImportService.write` và `LeaveBalanceService.lockOrCreate`), tránh race tạo `lv_balance` lần đầu trả 409; `LeaveOpeningImportService.importRows` sắp xếp dòng theo `(employeeId, year)` chống deadlock và `write` bắt `DataIntegrityViolationException` khi `saveAndFlush` dòng điều chỉnh → ném lỗi dòng như kiểm tra tuần tự (giao dịch rollback cả lần tải).
3. **Bảng công đầu tiên (AC4):** `TimesheetService.openDraft` gọi `pg_advisory_xact_lock` theo (công ty, tháng) trước bước tìm-hoặc-tạo, nên lần thứ hai chờ, rồi thấy bảng vừa tạo. Khoá tự nhả khi giao dịch kết thúc.
4. **Bảng đã chốt (AC5):** `TimesheetViews.build` khi trạng thái CLOSED lấy nhân viên bằng `employedBetween(company, EVER, NEVER)` (cách `ReducedHoursService` đã dùng) và giữ những người có ngày công đã lưu; `limit` (xem phiên bản) cũng tra như vậy để không mất `accountId`. Bảng nháp giữ lọc theo tháng.
5. **Ô công thức (AC6):** `ExcelImports.cells` với ô FORMULA dùng `getCachedFormulaResultType()`: NUMERIC định dạng ngày → ngày ISO; NUMERIC → `DataFormatter.formatRawCellContents`; STRING/BOOLEAN → giá trị; ERROR/không có → bỏ qua (trống). Không dùng `FormulaEvaluator`.
6. **Clock (AC7):** `TimesheetService`, `TimesheetCloser`, `TimesheetDayEditor`, `RequestService`, `RequestDecisionService`, `RequestRevokeService` nhận `Clock` qua constructor (bean `ClockConfig`).
7. **Test hợp đồng (AC8):** `ContractIntegrationTest` tiêm `Clock` và dùng `LocalDate.now(clock)`.

### Alternatives considered
- Wise Eye: tự ghép giờ chấm theo số ngày ở tiêu đề thay vì từ chối — thua vì tệp lệch cột thường là tệp đã bị sửa tay/không đúng mẫu; ghép tiếp có thể ghi giờ sai mà HR không biết (xem Câu hỏi 1).
- Bảng công đồng thời: `insert … on conflict do nothing` bằng SQL gốc — thua vì bỏ qua auditing của entity (`created_by`); bắt lỗi trùng trong cùng giao dịch không được vì Postgres huỷ giao dịch sau lỗi.
- Ô công thức: `FormulaEvaluator` tính lại — thua vì có thể tham chiếu tệp ngoài/hàm nặng (rủi ro DoS); giá trị cache là cái người dùng thấy trong Excel.
- Bảng đã chốt: hiển thị từ ảnh chụp phiên bản lúc chốt — thua vì view hiện tại còn ghép quy tắc/ngày đã lưu; chọn dòng theo ngày công đã lưu là thay đổi nhỏ nhất.

### Touches
- `attendance/internal/service/punch/WiseEyeLayout.java`, `WiseEyeMatrixParser.java` (nhập chấm công Wise Eye).
- `leave/internal/service/LeaveOpeningImportService.java`, `LeaveBalanceService.java`, `LeaveBalanceRecordRepository.java`; migration mới `V202612161010__leave_opening_unique.sql` (bảng `lv_adjustment`).
- `attendance/internal/service/timesheet/TimesheetService.java`, `TimesheetRepository` (khoá advisory), `TimesheetViews.java` (màn xem, file xuất, phiên bản dùng chung), `TimesheetCloser.java`, `TimesheetDayEditor.java`.
- `shared/excel/ExcelImports.java` (mọi màn nhập Excel dùng chung: hợp đồng, số dư phép, …).
- `workflow/internal/service/RequestService.java`, `RequestDecisionService.java`, `RequestRevokeService.java`.
- Test: `WiseEyeMatrixParserTest`, `ExcelImportsSafetyTest`, `OpeningDataImportIntegrationTest`, `TimesheetIntegrationTest`, `ContractIntegrationTest`.

### Risks
- Migration chỉ mục duy nhất sẽ lỗi nếu CSDL đang có hai dòng "Số dư đầu kỳ" cùng nhân viên/năm (đúng lỗi AC3). Kiểm trước khi deploy bằng truy vấn đếm trùng (ghi trong §7); dev hiện chưa có dữ liệu này.
- Tệp Wise Eye thật (T4/T7/T9/T10/T11.26) có thể có cột ngày khác kỳ → bị từ chối. Sẽ chạy thử parser với các tệp này trên máy (không commit, không in nội dung) trước khi chốt.
- `ExcelImports` dùng chung: đổi đọc ô công thức ảnh hưởng mọi màn nhập; ô thường không đổi. Có test cho cả ô thường.

### Slices
1. Wise Eye kiểm cột ngày + test (AC1–2) → checkpoint.
2. Ô công thức Excel + test (AC6) → checkpoint.
3. Chỉ mục số dư đầu kỳ + bắt lỗi trùng + test (AC3) → checkpoint.
4. Khoá advisory bảng công + bảng đã chốt giữ dòng + test (AC4–5) → checkpoint.
5. Tiêm `Clock` + sửa test hợp đồng (AC7–8) → checkpoint, `kit-run testcov`.

## 4. Test plan
<!-- Link docs/qa/TASK-067.md (create: .agent/scripts/kit-new testplan TASK-067) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-067.md

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Slice 1 (AC1–2): `WiseEyeLayout` kiểm số ngày cột tiêu đề khớp kỳ `from..to` + `WiseEyeMatrixParserTest` + smoke-test 5 tệp `T*.26.xlsx` trên máy (`kit/TASK-067/cp-1`).
2. Slice 2 (AC6): `ExcelImports` đọc giá trị đã lưu (cached) của ô `FORMULA` không chạy `FormulaEvaluator` + `ExcelImportsSafetyTest` (`kit/TASK-067/cp-2`).
3. Slice 3 (AC3): migration `V202612161010__leave_opening_unique.sql` + bắt `DataIntegrityViolationException` trong `LeaveOpeningImportService` + `OpeningDataImportIntegrationTest` (`kit/TASK-067/cp-3`).
4. Slice 4 (AC4–5): `pg_advisory_xact_lock` trong `TimesheetRepository.acquireMonthLock` / `TimesheetService.openDraft` + `TimesheetViews` giữ dòng đã lưu cho bảng `CLOSED` + `TimesheetIntegrationTest` (`kit/TASK-067/cp-4`).
5. Slice 5 (AC7–8): tiêm bean `Clock` vào 6 service (`TimesheetService`, `TimesheetCloser`, `TimesheetDayEditor`, `RequestService`, `RequestDecisionService`, `RequestRevokeService`), cập nhật `RequestSubmitServiceTest` và `ContractIntegrationTest` (`kit/TASK-067/cp-5`).
6. Fix review findings: thêm `LeaveBalanceRecordRepository.acquireLedgerLock` cho cả `LeaveOpeningImportService` và `LeaveBalanceService`, sắp xếp dòng trước khi ghi, bổ sung test đồng thời khi chưa có `lv_balance`, chỉnh `stubDefaultClock().withZone`, ghi `LESSONS.md`, cập nhật living docs và chạy `kit-run testcov`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->

- Đã hoàn thành toàn bộ 8 AC của TASK-067 (chi tiết các file đã sửa ở §3 Touches và tài liệu sống bên dưới). Lưu ý AC1 giữ nguyên mã `400 ATT_INVALID_IMPORT_FILE` của `WiseEyeLayout.notWiseEye` (đã map sẵn trên frontend) theo phạm vi không đổi API/UI.
- Kiểm chứng toàn bộ bằng `.agent/scripts/kit-run testcov`: backend 202 unit tests + 253 integration tests xanh, đạt JaCoCo ≥ 70%; frontend 42 file / 225 tests xanh, đạt c8 ≥ 70%.
- Smoke-test nội bộ 5 tệp Wise Eye thật trên máy (`T4.26.xlsx`, `T7.26.xlsx`, `T9.26.xlsx`, `T10.26.xlsx`, `T11.26.xlsx`): tất cả 5/5 tệp phân tích thành công (`OK`: 750, 704, 965, 1066, 969 lượt chấm), không in/commit dữ liệu nhân sự.
- Kiểm tra trước khi deploy migration `V202612161010__leave_opening_unique.sql`: chạy truy vấn kiểm dữ liệu trùng:
  `select employee_id, year, count(*) from lv_adjustment where reason = 'Số dư đầu kỳ' group by employee_id, year having count(*) > 1;`

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/attendance.md`, `docs/modules/leave.md`, `docs/modules/shared.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | n/a — không thêm/đổi endpoint hay schema API |
| Security / personal data | n/a — không đổi quyền, dữ liệu cá nhân hay threat model |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ nghiệp vụ mới |
| Architecture / module boundaries | n/a — không đổi ranh giới module |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — hardening lỗi nội bộ sau review TASK-036, không đổi yêu cầu BA |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — không có quyết định kiến trúc mới |

## Risks / rollback notes
- Trước khi deploy lên môi trường có dữ liệu cũ, chạy truy vấn đếm dòng `"Số dư đầu kỳ"` trùng theo `(employee_id, year)` ở §7 và xử lý nếu có.
- Rollback chỉ mục duy nhất: `drop index if exists uq_lv_adjustment_opening;`. Các thay đổi Java còn lại chỉ sửa hành vi nội bộ và tương thích ngược dữ liệu hiện có.

## Progress log
- 2026-12-16 11:34 — finished, PR to develop
- 2026-12-16 11:31 — Review: BLOCKER 0 · MAJOR 1 fixed · MINOR 3 fixed — by code-reviewer [code c0de7cc299bd]
- 2026-12-16 11:29 — checkpoint cp-6: Fix review findings: ledger advisory lock and test clock withZone
- 2026-12-16 11:15 — checkpoint cp-5: Slice 5: inject Clock bean and align ContractIntegrationTest (AC7-8)
- 2026-12-16 11:07 — checkpoint cp-4: Slice 4: advisory lock on first timesheet and preserve closed rows (AC4-5)
- 2026-12-16 11:01 — checkpoint cp-3: Slice 3: unique partial index and duplicate catch for opening balances (AC3)
- 2026-12-16 10:56 — checkpoint cp-2: Slice 2: read cached values of Excel formula cells (AC6)
- 2026-12-16 10:52 — checkpoint cp-1: Slice 1: validate Wise Eye day columns against period (AC1-2)
- 2026-12-16 10:45 — Plan approved by Tùng Nguyễn
- 2026-12-16 10:17 — started in worktree ../HRM-TASK-067 on fix/TASK-067-hardening-sau-review-task-036-import-ban (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
