---
id: TASK-005
title: AppSec: threat model va PII register HRM-PIG
status: done
type: docs
priority: P2
tags: []
size: M
template: 3
goal_ref: G6
change: 
depends_on: []
assignee:
branch: docs/TASK-005-appsec-threat-model-va-pii-register-hrm
worktree:
issue:
created: 2026-12-08
plan_approved:
started: 2026-12-08
done: 2026-12-09
---
# TASK-005 — AppSec: threat model va PII register HRM-PIG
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
Thiết kế bảo mật (kit-appsec) cho HRM-PIG: threat model (DFD + STRIDE), mức ASVS, yêu cầu bảo mật kiểm được, danh mục dữ liệu cá nhân
theo Luật 91/2025 + Nghị định 356/2025, rà ADR-0004/0006/0013, chuỗi cung ứng. Đầu vào: docs/architecture/SOLUTION.md §9, BR-20…BR-23,
FR-14…FR-16, NFR-03/NFR-04. Vòng hỏi 1 (6 câu) ghi ở docs/security/THREAT-MODEL.md › Clarifications Q&A.

Source: SOLUTION.md §9 (bàn giao kit-appsec); yêu cầu "tiếp tục" của người dùng sau khi merge PR #4, 2026-12-08.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — STRIDE T-04/T-05/T-19, SEC-07…SEC-09, SEC-18
- [x] Data & validation — PII-REGISTER.md; SEC-03 (mật khẩu), SEC-13/SEC-14 (file, Excel)
- [x] Edge cases — abuse cases trong THREAT-MODEL.md; job bút danh hoá idempotent (ADR-0015)
- [x] Errors — SEC-01 (không tiết lộ tài khoản tồn tại), 429 rate limit, 403/404 IDOR
- [x] Numbers — khoá 15 phút/5 lần, rate limit SEC-02, phiên 30 phút, lưu vĩnh viễn + bút danh hoá 10 năm; IP/GPS 12 tháng là giả định trong PII-REGISTER
- [x] State — n/a: tài liệu bảo mật, không có máy trạng thái mới
- [x] Integrations — Traefik, ClamAV, SMTP, ngân hàng (DFD trong THREAT-MODEL.md)
- [x] Scope — tài liệu bảo mật + ADR; KHÔNG code, KHÔNG cấu hình Traefik/ClamAV (kit-devops), KHÔNG tư vấn pháp lý

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given vòng hỏi 1 đã trả lời When chạy `.agent/scripts/kit-trace` Then 0 lỗi và mọi id trong THREAT-MODEL/PII-REGISTER tồn tại
- [x] AC2 — Given THREAT-MODEL.md có DFD When chạy `.agent/scripts/kit-run docs` Then mọi sơ đồ render được

## Out of scope
- Cấu hình Traefik, ClamAV, backup mã hoá (kit-devops, task sau). Story mới cho bút danh hoá / thông báo đăng nhập lạ (kit-plan).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
kit-appsec: vòng hỏi 1 (6 câu) → DFD + STRIDE (T-01…T-19) → ASVS L2 → yêu cầu SEC-01…SEC-20 → abuse cases → rủi ro chấp nhận R-01…R-04
→ PII register → ADR-0014 (ASVS, Traefik HTTPS, ClamAV, mật khẩu, không MFA), ADR-0015 (lưu vĩnh viễn + bút danh hoá) → cập nhật
SOLUTION §5/§7c/§9/§10, ADR-0006, ARCHITECTURE.md, file mẫu biến môi trường (tên khoá APP_REID_KEY).

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-005.md (create: .agent/scripts/kit-new testplan TASK-005) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1.

## 7. Result
docs/security/THREAT-MODEL.md, docs/security/PII-REGISTER.md, docs/adr/0014, docs/adr/0015 (proposed); SOLUTION.md, ARCHITECTURE.md,
ADR-0006 cập nhật. Câu trả lời người dùng: 1a, 2b, 3a, 4a + lưu vĩnh viễn, 5b, 6a (HTTPS Traefik).
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-09 09:41 — finished, PR to develop
- 2026-12-09 08:54 — checkpoint cp-1: Threat model, PII register, ADR-0014/0015
- 2026-12-08 23:09 — started on docs/TASK-005-appsec-threat-model-va-pii-register-hrm (base: develop @ 0122c34)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-08 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
