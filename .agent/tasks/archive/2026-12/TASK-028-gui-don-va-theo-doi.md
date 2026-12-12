---
id: TASK-028
title: Gửi đơn và theo dõi trạng thái + Duyệt hoặc từ chối đơn
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G2
change: 
depends_on: [TASK-026]
assignee:
branch: feature/TASK-028-gui-don-va-theo-doi-trang-thai-duyet-hoa
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-11 23:21
started: 2026-12-11
done: 2026-12-12
---
# TASK-028 — Gửi đơn và theo dõi trạng thái + Duyệt hoặc từ chối đơn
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
Gửi đơn và theo dõi trạng thái. Giai đoạn: M1 (docs/plan/ROADMAP.md).

Source: US-13 (Gửi đơn và theo dõi trạng thái, `docs/ba/stories/US-13-gui-don-va-theo-doi-trang-thai.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-029 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Duyệt hoặc từ chối đơn.
TASK-029 — Source: US-14 (Duyệt hoặc từ chối đơn, `docs/ba/stories/US-14-duyet-hoac-tu-choi-don.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — người gửi: `REQUESTS:CREATE` trong công ty, gửi đơn của chính mình; người duyệt: tài khoản có tên trong bước đang chờ (người duyệt HR công ty: bất kỳ ai trong danh sách); xem đơn của người khác cần `REQUESTS:VIEW` phạm vi công ty; sai quyền → 403
- [x] Data & validation — giá trị theo trường của loại đơn (bắt buộc, số, lựa chọn, ngày, khoảng ngày), loại đơn phải đang dùng; lý do từ chối bắt buộc ≤ 500 ký tự; số ngày nghỉ bội số 0,5 (BR-13)
- [x] Edge cases — người duyệt đồng thời bấm hai lần / người gửi huỷ cùng lúc (khoá bản ghi + `version`), duyệt lại đơn đã quyết, bước bị bỏ qua do điều kiện, không có bước nào cần duyệt
- [x] Errors — 400 thiếu / sai giá trị trường; 403 không có quyền; 404 không thấy đơn; 409 đơn đã đổi trạng thái; 422 vượt quỹ phép (kèm số còn lại), kỳ công đã chốt, không xác định được người duyệt
- [x] Numbers — ≤ 30 trường, ≤ 10 bước (giới hạn của loại đơn); danh sách phân trang 20 dòng, tối đa 100
- [x] State — `PENDING` → `IN_REVIEW` → `APPROVED` / `REJECTED`; người gửi huỷ được ở `PENDING` / `IN_REVIEW` → `CANCELLED`; trạng thái cuối không đổi nữa
- [x] Integrations — cổng `LeaveBalancePort` (TASK-032 thay cài đặt), cổng `PeriodLockPort` (TASK-036 cài đặt), sự kiện `RequestSubmitted` / `RequestDecided` cho thông báo (TASK-030); `ApproverResolver` của TASK-026
- [x] Scope — xem mục Out of scope

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Quỹ phép (AC1, AC2, AC5): chính sách phép năm là TASK-032 (phụ thuộc TASK-028). TASK-028 kiểm tra và trừ phép thế nào? | CONFIRMED: tạo cổng `LeaveBalancePort` (kiểm / trừ) cùng bảng quỹ phép tối thiểu (hạn mức theo năm, đã dùng, mặc định 12 ngày); TASK-032 thay bằng chính sách cộng dồn theo BR-13 | Tùng Nguyễn, 2026-12-11 |
| 2 | Kỳ công đã chốt (AC3): bảng công là TASK-036 | CONFIRMED: cổng `PeriodLockPort` mặc định luôn mở, AC3 kiểm bằng bản giả trong test; TASK-036 cài đặt thật | Tùng Nguyễn, 2026-12-11 |
| 3 | Thông báo (AC1, AC5): hệ thống thông báo nội bộ là TASK-030 | CONFIRMED: phát sự kiện nghiệp vụ qua outbox; TASK-030 nghe sự kiện để tạo thông báo; người duyệt thấy đơn ở "Chờ tôi duyệt", người gửi thấy trạng thái ở "Đơn của tôi" | Tùng Nguyễn, 2026-12-11 |
| 4 | Huỷ đơn đã duyệt (BR-11) có vào TASK-028? | CONFIRMED: không; chỉ huỷ đơn chưa duyệt xong (AC4); huỷ đơn đã duyệt là task riêng | Tùng Nguyễn, 2026-12-11 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tôi còn 8 ngày phép When tôi gửi đơn nghỉ phép năm 2 ngày Then đơn ở trạng thái "Chờ duyệt" và người duyệt bước 1 nhận thông báo
- [x] AC2 — Given tôi còn 1 ngày phép When tôi gửi đơn nghỉ phép năm 2 ngày Then hệ thống không cho gửi và hiển thị "Còn 1 ngày phép" (negative)
- [x] AC3 — Given kỳ công tháng 3 đã chốt When tôi gửi đơn có ngày trong tháng 3 Then hệ thống không cho gửi và báo liên hệ HR (negative)
- [x] AC4 — Given đơn của tôi chưa duyệt xong When tôi bấm Huỷ Then đơn chuyển "Đã huỷ" và người duyệt không còn thấy đơn trong hộp chờ
- [x] AC5 — Given đơn nghỉ phép năm 2 ngày đang ở bước cuối giao cho tôi When tôi bấm Duyệt Then đơn "Đã duyệt", quỹ phép người gửi giảm 2 ngày và người gửi nhận thông báo
- [x] AC6 — Given đơn đang chờ tôi When tôi bấm Từ chối mà không nhập lý do Then hệ thống không cho gửi (negative)
- [x] AC7 — Given đơn không giao cho tôi When tôi gửi yêu cầu duyệt đơn đó Then hệ thống trả "Không có quyền" (negative)

## Out of scope
- Huỷ đơn đã duyệt (yêu cầu huỷ đi lại luồng duyệt, BR-11) — task riêng.
- Chính sách phép năm đầy đủ: cộng dồn theo tháng, thâm niên, phép tồn, nửa ngày theo ca, ngày lễ / cuối tuần không tính (TASK-032). Ở đây `days` do người gửi nhập (Q4 của TASK-026) và chỉ kiểm bội số 0,5.
- Khoá kỳ công thật (TASK-036), thông báo nội bộ (TASK-030), uỷ quyền duyệt (TASK-030, BR-12).
- Tải file đính kèm: trường kiểu `FILE` chưa nhận giá trị (TASK-038), hiện báo "chưa hỗ trợ" và bỏ qua khi trống.
- Cập nhật công / bảng công từ đơn đã duyệt (TASK-034, TASK-036).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
Tiếp tục trong module `workflow` (không thêm module mới; `package-info` đã cho phép `shared`, `audit`, `organization`, `identity`, `employee`).

**1. Dữ liệu (Flyway, thêm bảng, không đổi bảng cũ).**
- `wf_request` — đơn: `id` (UUIDv7), `company_id` (RLS), `request_type_id`, `type_name` (chụp tên lúc gửi), `template_code`, `submitter_employee_id`, `submitter_account_id`, `status`, `current_step` (vị trí bước đang chờ), `from_date`/`to_date`/`days` (rút từ trường hệ thống `period` / `days` nếu có), `submitted_at`, `decided_at`, `version`.
- `wf_request_value` — giá trị trường: `(request_id, field_id, label, type, value)`; chụp nhãn và kiểu để đơn cũ vẫn đọc được khi HR đổi loại đơn (đúng lời hứa "đơn đã gửi giữ luồng lúc gửi" ở `docs/modules/workflow.md`).
- `wf_request_step` — luồng đã chụp: `(request_id, position, kind, state, note, company_hr)` với `state` ∈ `WAITING` / `PENDING` / `APPROVED` / `REJECTED` / `SKIPPED` / `UNASSIGNED`, người quyết (`decided_by_account_id`, `decided_at`, `reason`).
- `wf_request_approver` — người được giao ở từng bước: `(request_id, position, account_id, employee_id, name)`; chỉ mục theo `(account_id)` cho hộp "Chờ tôi duyệt".
- `wf_leave_balance` — quỹ phép tối thiểu: `(company_id, employee_id, year, entitled, used)`; không có dòng thì dùng mặc định 12 ngày (BR-13) và dòng được tạo khi trừ lần đầu. Chỉ cài đặt mặc định của cổng, TASK-032 thay.
- RLS theo `company_id` như các bảng `wf_*` khác; quyền `REQUESTS:*` đã có trong `Feature`.

**2. Gửi đơn (`RequestService.submit`, AC1–AC3).** Người gọi phải là nhân viên đang làm của công ty (`EmployeeFacade.profileByAccount`) và có `REQUESTS:CREATE`. Kiểm giá trị theo trường của loại đơn đang dùng (bắt buộc, số, ngày, khoảng ngày, lựa chọn thuộc danh sách). Sau đó:
   1. `PeriodLockPort.locked(companyId, from, to)` — có kỳ đã chốt → 422 `WORKFLOW_PERIOD_LOCKED` "liên hệ HR" (AC3).
   2. Loại đơn mẫu `ANNUAL_LEAVE`: `LeaveBalancePort.remaining(...)` < `days` → 422 `WORKFLOW_LEAVE_EXCEEDED`, thông điệp "Còn N ngày phép" (AC2). Nghỉ không lương không giới hạn (BR-13).
   3. `ApproverResolver.resolve` (hàm thuần của TASK-026, dùng lại nguyên si — ADR-0021). Bước nào `UNASSIGNED` → 422 `WORKFLOW_NO_APPROVER` (không gửi được đơn không ai duyệt). Mọi bước bị bỏ qua → đơn `APPROVED` ngay và vẫn trừ phép (Quyết định 2).
   4. Lưu đơn + giá trị + luồng chụp; bước hiệu lực đầu tiên chuyển `PENDING`, `status = PENDING` (bước 1) hoặc `IN_REVIEW` (đã qua ít nhất một bước). Phát sự kiện `RequestSubmitted(requestId, companyId, approverAccountIds)` qua outbox (ADR-0005, cùng cơ chế `AccountInvited`).

**3. Duyệt / từ chối (`RequestDecisionService`, AC5–AC7).**
   - Khoá bản ghi đơn (`PESSIMISTIC_WRITE`, như `RequestTypeRepository.findForUpdateById` ở TASK-026) rồi kiểm `status` còn mở, nếu đã quyết → 409.
   - Người gọi phải là một người trong `wf_request_approver` của bước `PENDING`, không thì 403 "Không có quyền" (AC7) — chặn ở service, không chỉ ở controller; đơn của công ty khác trả 404 nhờ RLS.
   - Duyệt: bước thành `APPROVED`; còn bước hiệu lực kế thì `PENDING`, không còn thì đơn `APPROVED` và, với `ANNUAL_LEAVE`, `LeaveBalancePort.deduct(employeeId, year(from), days)` **trong cùng giao dịch** (AC5). Phát `RequestDecided`.
   - Từ chối: `reason` bắt buộc ≤ 500 (AC6, BR-11); bước `REJECTED`, đơn `REJECTED`; phát `RequestDecided`.
   - Người duyệt thuộc "HR công ty" chỉ cần một người duyệt là đủ (Q3 của TASK-026).

**4. Huỷ (AC4).** Chỉ người gửi, khi `PENDING` / `IN_REVIEW`; khoá bản ghi; `CANCELLED`; đơn biến mất khỏi hộp "Chờ tôi duyệt" vì hộp lọc theo trạng thái đơn mở.

**5. API** (OpenAPI trước, `kit-run apigen`): `POST /companies/{companyId}/requests`, `GET /companies/{companyId}/requests/mine?status=` (phân trang), `GET /requests/{id}`, `POST /requests/{id}/cancel`, `GET /companies/{companyId}/requests/pending-approval`, `POST /requests/{id}/approve`, `POST /requests/{id}/reject` (`{reason, version}`). Đọc chi tiết: người gửi, người đang/đã được giao, hoặc `REQUESTS:VIEW` trong công ty.

**6. Frontend** (`features/workflow`, đường dẫn tiếng Anh trong `shared/paths.ts`): `/requests` "Đơn của tôi" (bảng, lọc trạng thái, Huỷ), `/requests/new` tạo đơn (form dựng từ trường loại đơn, hiện luồng dự kiến), `/requests/:id` chi tiết với dòng thời gian Gửi → Bước 1 → …, `/approvals` "Chờ tôi duyệt" (Duyệt, Từ chối kèm ô lý do, hiện quỹ phép còn lại của người gửi). Menu "Đơn từ", `useNotify`, `useConfirm`, `IconButton`, i18n vi/en theo `.agent/rules/project/frontend.md`.

**7. Dữ liệu mẫu dev**: một `DevSeedStep` tạo đơn nghỉ phép chờ "quanly" duyệt (dùng quan hệ trưởng đơn vị / quản lý đã có từ TASK-026).

**Quyết định thiết kế xin bạn xác nhận khi duyệt plan:**
1. Năm trừ phép = năm của ngày bắt đầu; đơn nghỉ vắt qua hai năm không tách số ngày (TASK-032 xử lý chính sách).
2. Khi mọi bước bị bỏ qua do điều kiện thì đơn `APPROVED` ngay và vẫn trừ phép (không có ai duyệt, đúng cấu hình HR).
3. Giá trị lưu dạng văn bản trong `wf_request_value`; riêng `period` và `days` còn được rút ra cột để lọc và kiểm kỳ công.

### Alternatives considered
- **Lưu luồng và giá trị trong một cột JSONB** trên `wf_request`: ít bảng hơn, nhưng hộp "Chờ tôi duyệt" phải lọc theo người duyệt trong JSON, khó đánh chỉ mục và khó giữ RLS / ràng buộc; thua so với bảng `wf_request_approver` có chỉ mục.
- **Không chụp luồng, tính lại bằng `ApproverResolver` mỗi lần mở đơn**: đổi quản lý hoặc cấu hình loại đơn sẽ làm đơn đang chạy đổi người duyệt; trái với ghi chú ở `docs/modules/workflow.md`, nên bị loại.
- **Đảo thứ tự: làm TASK-032 (chính sách phép) trước**: TASK-032 phụ thuộc TASK-028 trong ROADMAP nên không khả thi; đã chọn cổng + cài đặt tối thiểu (Q1).
- **Module `leave` riêng ngay bây giờ**: nhiều phạm vi hơn mức TASK-028 cần; để TASK-032 quyết định khi có chính sách đầy đủ.

### Touches
- Backend: package `vn.hrmpig.workflow` — `internal/entity` (`Request`, `RequestValue`, `RequestStep`, `RequestApprover`, `LeaveBalance`), `internal/repository`, `internal/service` (`RequestService`, `RequestDecisionService`, `RequestQueries`, `RequestRules`, `LeaveBalanceDefault`), `internal/controller/RequestController`, `internal/dto`, public `LeaveBalancePort`, `PeriodLockPort` (+ cài đặt mặc định luôn mở), sự kiện `RequestSubmitted`, `RequestDecided`, `WorkflowErrorCode` (thêm mã lỗi); dev seed `RequestDevSeed`.
- Migration mới (`V2026121123xx__workflow_create_requests.sql`); không sửa migration cũ.
- `docs/api/openapi.yaml` (+ `frontend/src/shared/api/schema.d.ts` sinh lại) — chỉ **thêm** endpoint, không phá hợp đồng cũ (gate `oasdiff`).
- Frontend: `features/workflow` (trang, hooks, form động), `app/router.tsx`, `app/navigation.ts`, `shared/paths.ts`, `shared/i18n/{vi,en}.ts`.
- Docs sống: `docs/modules/workflow.md`, `docs/architecture/data-model.md`, `docs/GLOSSARY.md`, `docs/ba/RTM.md`, `.agent/rules/project/modules.md`.
- Người phụ thuộc về sau: TASK-030 (nghe sự kiện), TASK-032 (thay `LeaveBalancePort`), TASK-036 (cài `PeriodLockPort`), TASK-034/036 (đọc đơn đã duyệt).

### Risks
- **Trừ phép hai lần / đua nhau**: hai người duyệt cùng lúc hoặc duyệt trong lúc người gửi huỷ → khoá bản ghi đơn + `version`; test đồng thời với hai luồng.
- **Lộ đơn giữa các công ty**: RLS trên mọi bảng mới; test chéo công ty cho từng endpoint (bài học TASK-015/017: kiểm quyền theo công ty, không theo tập quyền gộp).
- **Người duyệt đổi sau khi gửi** (nghỉ việc, đổi quản lý): đơn giữ người đã chụp; nếu tất cả người duyệt của bước không còn làm việc thì HR công ty vẫn duyệt được qua `REQUESTS:APPROVE` — cần chốt trong test; ghi vào Q&A nếu bạn muốn khác.
- **Đổi cấu hình loại đơn khi đơn đang chạy**: đơn dùng giá trị / luồng đã chụp, không đọc lại loại đơn.
- **Quỹ phép mặc định 12 ngày chỉ là tạm**: đơn đã trừ qua cổng này phải đọc được khi TASK-032 thay cài đặt → bảng `wf_leave_balance` giữ nguyên số liệu, TASK-032 chuyển sang bảng của nó bằng migration.
- Hoàn tác: migration chỉ thêm bảng mới; revert PR là đủ (bảng trống không ảnh hưởng code cũ).

### Slices
1. Migration + entity + cổng (`LeaveBalancePort`, `PeriodLockPort`) + `RequestService.submit` có kiểm giá trị, kỳ công, quỹ phép, luồng chụp; test đơn vị và tích hợp (AC1–AC3).
2. Duyệt / từ chối / huỷ + khoá bản ghi + sự kiện + trừ phép; test (AC4–AC7, đồng thời).
3. API đọc (đơn của tôi, chờ duyệt, chi tiết), OpenAPI + sinh client, test quyền và chéo công ty.
4. Frontend: Đơn của tôi, tạo đơn, chi tiết (dòng thời gian), Chờ tôi duyệt + test Vitest.
5. Dữ liệu mẫu dev, tài liệu sống, `kit-run check` toàn bộ, review.

## 4. Test plan
[docs/qa/TASK-028.md](../../docs/qa/TASK-028.md) — ca kiểm thử phủ AC1–AC7: tích hợp API trên Postgres thật (Testcontainers), unit cho quy tắc gửi / duyệt, component Vitest cho giao diện. Test viết và thấy đỏ trước khi code.

## 5. Implementation steps
1. Migration, entity, cổng quỹ phép / kỳ công, gửi đơn có kiểm tra (AC1–AC3).
2. Duyệt, từ chối, huỷ, khoá bản ghi, sự kiện, trừ phép (AC4–AC7).
3. API đọc + OpenAPI + client sinh tự động, test quyền và chéo công ty.
4. Giao diện `features/workflow`: đơn của tôi, tạo đơn, chi tiết, chờ tôi duyệt.
5. Dữ liệu mẫu dev, tài liệu sống, `kit-run check`, review.

## 7. Result
**Hành vi mới.**
- Gửi đơn (`POST /companies/{companyId}/requests`): kiểm giá trị theo trường của loại đơn đang dùng, kiểm `PeriodLockPort` (AC3) và `LeaveBalancePort` cho phép năm (AC1–AC2), chụp giá trị + luồng từ `ApproverResolver` (ADR-0021), phát `RequestSubmitted`.
- Duyệt / từ chối / huỷ (`POST /requests/{id}/approve|reject|cancel`): khoá bản ghi đơn (`PESSIMISTIC_WRITE`) + `version`; bước cuối của phép năm trừ quỹ phép trong cùng giao dịch (AC5); từ chối bắt buộc lý do ≤ 500 ký tự (AC6); chỉ người được giao ở bước hiện tại mới quyết được (`403` nếu không, AC7); huỷ đơn đang mở làm đơn rời hộp chờ duyệt (AC4); phát `RequestDecided`.
- Tra cứu (`requests/mine`, `requests/pending-approval`, `GET /requests/{id}`): kiểm quyền và `DataScope` (`CallerAccess.reaches`); loại đơn tự tạo đã có đơn không xoá được (`409 WORKFLOW_TYPE_IN_USE`).
- Giao diện (`features/workflow`): `/requests` (Đơn của tôi), `/requests/new` (Tạo đơn động theo loại), `/requests/:id` (Chi tiết + dòng thời gian), `/requests/pending-approval` (Chờ tôi duyệt kèm phép năm còn lại).
- Dữ liệu mẫu dev: `RequestDevSeed` tạo đơn nghỉ phép năm của `nhanvien` chờ `quanly` duyệt.

**Kiểm chứng.** 32 ca trong `docs/qa/TASK-028.md` đều pass: `RequestSubmitIntegrationTest` (9), `RequestSubmitServiceTest` (2), `LeaveBalanceDefaultTest` (1), `RequestDecisionIntegrationTest` (11, gồm `concurrentDecisionsDeductOnce`), `RequestQueryIntegrationTest` (4), `DevSeedIntegrationTest::seededRequestWaitsForManager`, `requests.test.tsx` (6), `workflow.test.tsx` (3), `layout.test.tsx` (22), `paths.test.ts` (3). `kit-run format_check lint typecheck arch` và `kit-ci api` đều sạch.

**Tài liệu.** `docs/modules/workflow.md`, `docs/architecture/data-model.md`, `docs/api/openapi.yaml` (+ `frontend/src/shared/api/schema.d.ts`), `docs/ba/RTM.md`, `docs/qa/TASK-028.md`.

**Theo sau.** TASK-030 (nghe `RequestSubmitted` / `RequestDecided` để tạo thông báo nội bộ), TASK-032 (thay `LeaveBalancePort` bằng chính sách phép năm đầy đủ), TASK-036 (cài đặt `PeriodLockPort` khi có chốt công).

## Risks / rollback notes
- `wf_leave_balance` là bảng tối thiểu tạm (mặc định 12 ngày/năm); khi TASK-032 thay `LeaveBalancePort`, cần chuyển số liệu đã dùng sang bảng chính sách mới bằng migration.
- Rollback: migration `V202612112300__workflow_create_requests.sql` chỉ thêm 5 bảng mới; revert PR là đủ.

## Progress log
- 2026-12-12 00:40 — finished, PR to develop
- 2026-12-12 00:37 — checkpoint cp-10: Record TASK-028 sharded code review
- 2026-12-12 00:37 — Review: BLOCKER 0 · MAJOR 1 fixed (PendingApprovalsPage busyId double-submit guard) · MINOR 5 (3 fixed; 2 deferred) — by sharded code-reviewer [code 6c9112ea55c5]
- 2026-12-12 00:36 — checkpoint cp-9: Fix PMD cyclomatic complexity, Spotless, and ESLint max-params
- 2026-12-12 00:34 — checkpoint cp-8: Fix MAJOR double-submit guard, Checkstyle, !important, and workflow.md docs
- 2026-12-12 00:31 — checkpoint cp-7: Slice 5: RequestDevSeed, living docs, RTM and QA test results
- 2026-12-12 00:27 — checkpoint cp-6: Slice 4: Frontend request and approval pages and tests
- 2026-12-12 00:25 — checkpoint cp-5: Slice 4: Frontend MyRequests, NewRequest, RequestDetail, PendingApprovals and tests
- 2026-12-12 00:14 — checkpoint cp-4: Fix ArchUnit controller-entity rule in RequestController.mine
- 2026-12-12 00:13 — checkpoint cp-3: Slice 2-3: Decision, cancel, query APIs, OpenAPI and tests (AC4-AC7)
- 2026-12-12 00:08 — checkpoint cp-2: Slice 1: Request tables, ports, submit API and tests (AC1-AC3)
- 2026-12-12 00:07 — checkpoint cp-1: Slice 1: Request tables, ports, submit API and tests (AC1-AC3)
- 2026-12-11 23:21 — Plan approved by Tùng Nguyễn
- 2026-12-11 23:16 — started on feature/TASK-028-gui-don-va-theo-doi-trang-thai-duyet-hoa (base: develop @ f9c6db7)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
