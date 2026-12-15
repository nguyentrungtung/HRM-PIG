---
id: TASK-065
title: Báo lỗi tạm ứng rõ ràng, ô nhập tiền VND dùng chung, chọn khoảng ngày
status: done
type: fix
priority: P1
tags: [frontend, advance, ui]
size: M
template: 4
goal_ref: G1
change: 
depends_on: []
assignee:
branch: fix/TASK-065-bao-loi-tam-ung-ro-rang-o-nhap-tien-vnd
worktree:
issue:
created: 2026-12-15
plan_approved: Tùng Nguyễn 2026-12-15 13:08
started: 2026-12-15
done: 2026-12-15
---
# TASK-065 — Báo lỗi tạm ứng rõ ràng, ô nhập tiền VND dùng chung, chọn khoảng ngày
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
Source: yêu cầu người dùng (Tùng Nguyễn, 2026-12-15, ảnh chụp màn hình "Đề nghị tạm ứng mua sắm").

- Gửi đề nghị tạm ứng bằng `admin@hrm.local` hiện "Có lỗi xảy ra, vui lòng thử lại". Gọi lại đúng request trong trình duyệt: `POST /api/v1/companies/{PIG}/advances` → **422 `ADVANCE_INVALID_EMPLOYEE`** ("Not a working employee of the company"). Backend đúng nghiệp vụ (tài khoản không gắn hồ sơ nhân viên đang làm việc ở công ty); `frontend/src/features/advance/api/errors.ts` không map mã này (và 6 mã `ADVANCE_*` khác) nên rơi về câu chung.
- Nút huỷ trong 6 chỗ ở module tạm ứng hiện nguyên khoá `common.actions.cancel` (khoá không tồn tại trong i18n).
- Ô nhập tiền ở module tạm ứng (tạo, chi, dòng quyết toán, tạo tài sản từ dòng) hiện số trần, khó đọc số lớn; chỉ `AssetFormModal` có định dạng nghìn, viết cục bộ.
- Form hợp đồng và kiêm nhiệm nhập "từ ngày – đến ngày" bằng 2 ô rời, trong khi `AssignmentsTab` và `NewRequestPage` đã dùng `DatePicker.RangePicker`.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: không đổi quyền; chỉ đổi thông báo/hiển thị phía frontend
- [x] Data & validation — tiền VND là số nguyên ≥ min của từng ô, tối đa 999.999.999.999.999 (dưới giới hạn int64 và an toàn với Number); giữ nguyên các rule required/min hiện có
- [x] Edge cases — dán chuỗi có dấu chấm/khoảng trắng/"đ"/"₫" vẫn ra số; ô trống vẫn báo bắt buộc; ngày kết thúc hợp đồng/kiêm nhiệm có thể để trống
- [x] Errors — mỗi mã `ADVANCE_*` backend trả về có câu tiếng Việt riêng; mã lạ vẫn rơi về câu chung
- [x] Numbers — n/a: không có khối lượng/độ trễ mới
- [x] State — n/a: không đổi trạng thái phiếu
- [x] Integrations — n/a: API không đổi, payload gửi đi giữ nguyên dạng
- [x] Scope — xem Out of scope

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given người dùng không phải nhân viên đang làm việc của công ty When gửi đề nghị tạm ứng và backend trả `ADVANCE_INVALID_EMPLOYEE` Then form hiện "Tài khoản của bạn chưa gắn với hồ sơ nhân viên đang làm việc tại công ty này nên không thể đề nghị tạm ứng"; các mã `ADVANCE_*` còn lại cũng có câu riêng
- [x] AC2 — Given modal bất kỳ của module tạm ứng When mở ra Then nút huỷ hiện "Huỷ" thay vì khoá `common.actions.cancel`
- [x] AC3 — Given ô nhập tiền dùng chung `MoneyInput` When nhập 1500000 Then ô hiện `1.500.000` kèm hậu tố ₫ và giá trị form là số 1500000; When dán "1.500.000 ₫" Then giá trị là 1500000
- [x] AC4 — Given các ô tiền ở tạo tạm ứng, chi tiền, dòng quyết toán, tạo tài sản từ dòng và form tài sản When hiển thị Then đều dùng `MoneyInput` và vẫn bị chặn khi để trống hoặc nhỏ hơn mức tối thiểu
- [x] AC5 — Given form hợp đồng When chọn khoảng ngày bằng một RangePicker Then gửi `startDate`/`endDate` đúng `yyyy-MM-dd`; hợp đồng không thời hạn thì khoá ô ngày kết thúc và gửi `endDate: null`
- [x] AC6 — Given form thêm kiêm nhiệm When chọn khoảng ngày (ngày kết thúc để trống được) bằng RangePicker Then gửi đúng `startDate`/`endDate`; form điều chuyển vẫn chỉ có một ngày hiệu lực

## Out of scope
- Không đổi quy tắc backend (chỉ nhân viên mới được đề nghị tạm ứng); không tạo hồ sơ nhân viên cho tài khoản admin.
- Không đổi "ngày cấp – ngày hết hạn" của tài liệu (không phải một khoảng thời gian), bộ chọn tháng, ô số không phải tiền.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
1. `features/advance/api/errors.ts`: map đủ các mã `ADVANCE_*` mà backend phát ra sang khoá `advance.errors.*` mới (vi + en).
2. 6 nơi gọi khoá không tồn tại `common.actions.cancel` đổi sang khoá có sẵn `common.cancel` ("Huỷ"/"Cancel") thay vì thêm khoá trùng.
3. `shared/ui/money.ts`: `formatVnd`, `formatVndInput` (nhóm nghìn bằng dấu chấm), `parseVnd` (bỏ mọi ký tự không phải số), hằng `MAX_VND`. `shared/ui/MoneyInput.tsx`: bọc `InputNumber<number>` với `precision={0}`, `suffix="₫"`, `max={MAX_VND}`, formatter/parser trên, `inputMode="numeric"`. `features/advance/components/format.ts` dùng lại `formatVnd` từ shared.
4. Thay 5 ô tiền (AdvanceCreateModal, DisburseModal, SettlementLinesTable, CreateAssetFromLineModal, AssetFormModal) bằng `MoneyInput`, giữ rule.
5. ContractForm: gộp `startDate`/`endDate` thành field `period` dùng `DatePicker.RangePicker` `allowEmpty={[false, true]}`, `disabled={[false, type==='INDEFINITE']}`; rule: bắt buộc ngày bắt đầu, bắt buộc ngày kết thúc khi không phải INDEFINITE, kết thúc ≥ bắt đầu. AssignmentForm (concurrent): tương tự; transfer giữ một DatePicker.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->
- Ô text tự định dạng (Input + mask): mất `min/max`/bước tăng của InputNumber và phải tự xử lý con trỏ — loại.
- Chỉ dùng `formatter` riêng từng file như AssetFormModal: lặp code, dễ lệch — loại, gom về `shared/ui`.

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->
frontend: `shared/ui/money.ts`, `shared/ui/MoneyInput.tsx`, `shared/i18n/{vi,en}.ts`, `features/advance/{api/errors.ts,components/*}`, `features/asset/components/AssetFormModal.tsx`, `features/employee/components/{ContractForm,AssignmentForm}.tsx` + test. Không đổi API/backend.

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->
- Test hiện có gõ số vào ô tiền/ô ngày có thể phải đổi cách tương tác (RangePicker có 2 input) — phát hiện bằng `kit-run test`.
- Sai parse làm lệch số tiền gửi đi — có unit test cho `parseVnd`/`MoneyInput`.

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->
1. Mã lỗi + i18n cancel (AC1, AC2). 2. `MoneyInput` + thay các ô tiền (AC3, AC4). 3. RangePicker hợp đồng + kiêm nhiệm (AC5, AC6).

## 4. Test plan
<!-- Link docs/qa/TASK-065.md (create: .agent/scripts/kit-new testplan TASK-065) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-065.md

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Map mã lỗi `ADVANCE_*` + i18n; `common.actions.cancel` → `common.cancel` (cp-1).
2. `shared/ui/money.ts` + `MoneyInput`; thay 5 ô tiền; `advance/components/format.ts` dùng lại `formatVnd` chung (cp-1).
3. ContractForm / AssignmentForm (kiêm nhiệm) dùng `DatePicker.RangePicker`; lỗi trường `startDate`/`endDate` từ server hiện trên ô `period`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->

Đã đổi: 11 mã lỗi tạm ứng có câu riêng (bỏ 3 mã không tồn tại ở backend, thêm `ADVANCE_LINE_ASSET_EXISTS` đúng tên); nút Huỷ dịch đúng; ô tiền dùng chung `MoneyInput` (tạo tạm ứng, chi tiền, dòng quyết toán, tạo tài sản từ dòng, form tài sản); hợp đồng và kiêm nhiệm chọn khoảng ngày bằng RangePicker.

Kiểm chứng: `npx vitest run` (39 file, 212 test xanh), `eslint`, `tsc --noEmit`, `depcruise` sạch. Thử tay trên trình duyệt (dev server :5173 trỏ backend dev): gửi tạm ứng bằng admin@hrm.local → hiện câu giải thích + ô tiền `12.500.000 ₫` + nút "Huỷ"; form hợp đồng: báo lỗi ngày kết thúc đúng, không tạo dữ liệu.

Lưu ý UX (hành vi chuẩn của antd RangePicker): sửa lại một đầu của khoảng đã đủ hai đầu rồi Enter thì lịch chuyển sang đầu kia và còn mở; lần bấm đầu ra ngoài chỉ đóng lịch.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | docs/modules/shared.md |
| Data model (migrations → data-model doc) | n/a — không đổi DB |
| API contract | n/a — API không đổi |
| Security / personal data | n/a — không đổi quyền hay dữ liệu cá nhân |
| Glossary (`docs/GLOSSARY.md`) | n/a — không có thuật ngữ mới |
| Architecture / module boundaries | n/a — component mới nằm trong `shared/ui` sẵn có |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — sửa lỗi hiển thị, không đổi yêu cầu |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | .agent/memory/LESSONS.md |
| ADR | n/a — không có quyết định kiến trúc mới |

## Risks / rollback notes

## Progress log
- 2026-12-15 13:35 — finished, PR to develop
- 2026-12-15 13:30 — checkpoint cp-3: test plan references, review recorded, testcov green
- 2026-12-15 13:25 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — self-review of diff vs kit/TASK-065/base, manual browser check [code 5a787927e3a2]
- 2026-12-15 13:23 — checkpoint cp-2: contract and concurrent post use RangePicker; docs, test plan, lessons
- 2026-12-15 13:14 — checkpoint cp-1: advance error codes mapped, cancel label fixed, shared MoneyInput on all money fields
- 2026-12-15 13:08 — Plan approved by Tùng Nguyễn
- 2026-12-15 13:08 — started on fix/TASK-065-bao-loi-tam-ung-ro-rang-o-nhap-tien-vnd (base: develop @ 5d0cc84)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-15 — merged in PR #48 (squash, 237b612); closed manually. CodeRabbit MINOR mở: đổi sang "Không xác định thời hạn" vẫn hiện ngày kết thúc cũ trong ô đã khoá (payload vẫn gửi `endDate: null`).
- 2026-12-15 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
