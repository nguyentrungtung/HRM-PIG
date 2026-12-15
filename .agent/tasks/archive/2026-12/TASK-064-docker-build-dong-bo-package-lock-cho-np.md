---
id: TASK-064
title: Docker build: đồng bộ package-lock cho npm 10, sửa tên container Garage mặc định
status: done
type: bugfix
priority: P1
tags: []
size: S
template: 4
goal_ref: G7
change: 
depends_on: []
assignee:
branch: bugfix/TASK-064-docker-build-dong-bo-package-lock-cho-np
worktree:
issue:
created: 2026-12-15
plan_approved:
started: 2026-12-15
done: 2026-12-15
---
# TASK-064 — Docker build: đồng bộ package-lock cho npm 10, sửa tên container Garage mặc định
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
Source: người dùng báo upload ở Kho tài liệu vẫn lỗi sau TASK-063 và yêu cầu rebuild cả stack (Tùng Nguyễn, 2026-12-15).
**Hiện trạng đo được (2026-12-15):**
- `kit-run up` lỗi ở `frontend build: npm ci` — "Missing: @floating-ui/dom@1.8.0 from lock file". Image dùng `node:22-alpine` (npm 10); máy và CI dùng npm 11 nên không thấy. `npx npm@10 ci --dry-run` với lock trên `develop` → exit 1. Peer dependency của TipTap (TASK-062).
- Container backend cũ (tạo trước khi TASK-063 merge) → không có `CLAMAV_HOST` → "Dịch vụ quét mã độc tạm thời không khả dụng". Rebuild sửa được.
- Garage chưa khởi tạo (layout version 0); `deploy/garage/init-garage.sh` mặc định container `hrm-garage-1`, tên thật `hrm-pig-garage-1`.
- Stack dev đọc `compose/.env.dev` (`kit-compose files`), không phải `.env` gốc; `compose/.env.dev.example` thiếu `S3_ACCESS_KEY`/`S3_SECRET_KEY`.
- Sau khi có khoá: `POST /api/v1/document-folders/{id}/documents` → 502 `DOC_STORAGE_ERROR`; log backend: Garage trả `400 Invalid payload signature`. AWS SDK `2.31.12` (pom) mặc định gửi aws-chunked kèm CRC32 trailer từ 2.30. Integration test dùng kho lưu giả nên không bắt được.
<!-- In your own words: the problem, who is affected, expected outcome. Link the source: issue / request / doc / plugin spec
     (set `change:` when using a spec plugin). Write a line "Source: <issue / request, who, date>" if no doc id applies.
     Facts beat guesses: what you READ or MEASURED (code paths, API responses, row counts, current behaviour) with where it came
     from — a data source: profile it first (kit-da / kit-analysis). Never invent ids — kit-trace checks them. -->

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: không đổi quyền (upload vẫn theo quyền thư mục của TASK-063).
- [x] Data & validation — n/a: không đổi dữ liệu hay kiểm tra; chỉ cách ký request S3.
- [x] Edge cases — script khởi tạo Garage chạy lại nhiều lần an toàn (`|| true`, key có sẵn thì giữ).
- [x] Errors — Garage lỗi vẫn trả 502 `DOC_STORAGE_ERROR` như cũ.
- [x] Numbers — n/a: giới hạn 200 MB giữ nguyên.
- [x] State — n/a.
- [x] Integrations — backend → Garage S3 (`http://garage:3900`); checksum chỉ tính khi API bắt buộc.
- [x] Scope — xem Out of scope.

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given stack Docker có khoá S3 When người dùng tải tài liệu lên Then backend lưu được vào Garage (request không gửi checksum trailer) và trả 201
- [x] AC2 — Given lock đã đồng bộ When `npm ci` chạy với npm 10 trong image frontend Then cài đặt thành công và `kit-run up` build xong
- [x] AC3 — Given stack dev When chạy `deploy/garage/init-garage.sh` không truyền `GARAGE_CONTAINER` Then script khởi tạo đúng container `hrm-pig-garage-1`
- [x] AC4 — Given `.env` / `compose/.env.dev` (git-ignored) chứa khoá thật When chạy `kit-secrets-scan --all` Then gitleaks bỏ qua hai file đó nhưng vẫn bắt token ở mọi file khác, kể cả `*.example`

## Out of scope
Kiểm tay TC-01/02/10 của TASK-063 (đóng riêng); test tích hợp với Garage thật (đề xuất task sau).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
1. `frontend/package-lock.json`: sinh lại bằng `npm@10 install --package-lock-only` (thêm `@floating-ui/dom@1.8.0` optional); `package.json` giữ nguyên; kiểm `npm ci` với npm 10 và 11.
2. `GarageS3Storage`: `requestChecksumCalculation(WHEN_REQUIRED)` + `responseChecksumValidation(WHEN_REQUIRED)`; test hồi quy với S3 giả (`GarageS3StorageTest`).
3. `init-garage.sh`: mặc định `hrm-pig-garage-1`. `compose/.env.dev.example`: thêm tên `S3_ACCESS_KEY`/`S3_SECRET_KEY` (không giá trị).
4. `.gitleaks.toml` (người dùng yêu cầu sửa lâu dài, Tùng Nguyễn 2026-12-15): giữ luật mặc định (`[extend] useDefault`), allowlist đường dẫn `.env` và `.env.{dev,staging,prod,local,test}` — file đã git-ignore, `kit-secrets-scan` vẫn chặn commit chúng (danh sách forbidden), file `*.example` vẫn bị quét. Lý do: `kit-secrets-scan --all` chạy gitleaks `--no-git` trên cả thư mục làm việc nên `finish` luôn lỗi khi máy có khoá thật.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
[docs/qa/TASK-064.md](../../docs/qa/TASK-064.md)
<!-- Link docs/qa/TASK-064.md (create: .agent/scripts/kit-new testplan TASK-064) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Lock npm 10, tên container Garage, tên biến S3 trong `.env.dev.example`; `kit-run up` build xong.
2. Test hồi quy `GarageS3StorageTest` (đỏ khi bỏ bản sửa), cấu hình checksum `WHEN_REQUIRED`; người dùng tải lên thành công trên stack.
3. `.gitleaks.toml`: so sánh quét có/không cấu hình (TC-05).

## 7. Result
- Docker build chạy lại được (lock đồng bộ cho npm 10); upload tài liệu lưu được vào Garage thật (người dùng xác nhận 2026-12-15); `init-garage.sh` đúng tên container; `.env.dev.example` có tên khoá S3.
- Kiểm chứng: `GarageS3StorageTest` (đỏ → xanh), `kit-run testcov` backend 142 unit + 225 IT pass; frontend pass khi chạy riêng (3 test quá thời gian 5 s lúc build Docker song song); `npx npm@10 ci --dry-run` exit 0.
- `.gitleaks.toml`: quét repo có khoá thật trong `.env`/`compose/.env.dev` → không cấu hình exit 1, có cấu hình exit 0; token ngẫu nhiên trong `app.yml` và `.env.dev.example` vẫn bị bắt.
- Follow-up đề xuất: integration test với Garage thật (Testcontainers) để bắt lỗi tương thích S3.
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | n/a — hành vi nghiệp vụ không đổi |
| Data model (migrations → data-model doc) | n/a — không đổi schema |
| API contract | n/a — không đổi API |
| Security / personal data | n/a — chỉ thêm tên biến khoá (không giá trị); `.gitleaks.toml` chỉ bỏ qua file env đã git-ignore, luật quét giữ nguyên |
| Glossary (`docs/GLOSSARY.md`) | n/a — không có thuật ngữ mới |
| Architecture / module boundaries | n/a — không đổi module hay ranh giới |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — sửa lỗi hạ tầng |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | .agent/memory/LESSONS.md |
| ADR | n/a — cấu hình client theo ADR-0018 sẵn có, không có quyết định mới |

## Risks / rollback notes

## Progress log
- 2026-12-15 11:36 — checkpoint cp-6: Env parity: S3 key names in staging/prod env examples
- 2026-12-15 11:20 — finished, PR to develop
- 2026-12-15 11:14 — checkpoint cp-5: Record re-review
- 2026-12-15 11:14 — Review: BLOCKER 0 · MAJOR 0 · MINOR 1 (init-garage default name is dev-only; staging/prod pass GARAGE_CONTAINER) — re-review incl. .gitleaks.toml — by agent self-review [code bd13407f7f4e]
- 2026-12-15 11:13 — checkpoint cp-4: Gitleaks config: skip git-ignored local env files, keep default rules
- 2026-12-15 10:53 — checkpoint cp-3: Test plan statuses and docs impact reasons
- 2026-12-15 10:49 — checkpoint cp-2: Record review
- 2026-12-15 10:49 — Review: BLOCKER 0 · MAJOR 0 · MINOR 1 (init-garage default name is dev-only; staging/prod pass GARAGE_CONTAINER) — by agent self-review [code 3e6566c190f1]
- 2026-12-15 10:42 — checkpoint cp-1: Garage S3 upload checksum WHEN_REQUIRED + regression test, npm 10 lock, garage container name, S3 key names
- 2026-12-15 10:21 — started on bugfix/TASK-064-docker-build-dong-bo-package-lock-cho-np (base: develop @ 5865789)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-15 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
