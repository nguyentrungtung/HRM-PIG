# Documentation — project rules (override core `documentation.md` where they differ)

Why: ADR-0019 dropped OpenSpec, so `openspec/specs/` (the "what does module X do now" doc) had no replacement, and the core
living-docs gate passes on a README or `openapi.yaml` touch alone. After six feature tasks the module docs, daily reports and
`LESSONS.md` were empty (LESSONS 2026-12-10). These rules close that gap.

## 1. Module docs are the living behaviour docs
- Every backend module has `docs/modules/<module>.md` (index: `docs/modules/README.md`). It answers "what does this module do
  now and how": purpose, stories/rules implemented, data, API, permissions & data scope, events, business rules as decided
  (the Q&A of task §2 — the task file is archived, the module doc is not), pitfalls, links (ADR, qa, tasks).
- Describe the system **as it is now**; never a task diary. One fact, one home: link to `data-model.md`, `openapi.yaml`, BR/US.
- To understand a module, read its module doc first, then code. Never read archived task files for that.

## 2. Step 7 Document = a "Docs impact" table in task §7 (every feature / fix / refactor task)
Fill one row per area; each row says the file updated **or** `n/a — <why>`. Empty rows mean the task is not done.

| Area | Update when the task… |
|---|---|
| Module doc `docs/modules/<module>.md` | changes behaviour, rules, permissions, events of a module |
| Data model `docs/architecture/data-model.md` | adds/changes a migration, table, column, index, RLS policy |
| API `docs/api/openapi.yaml` (+ `kit-run apigen`) | adds/changes an endpoint, schema or error code |
| Security `docs/security/THREAT-MODEL.md`, `PII-REGISTER.md` | touches auth, permissions, personal or sensitive data, secrets |
| Glossary `docs/GLOSSARY.md` | introduces a domain term (VI term + code name) |
| Architecture `docs/architecture/SOLUTION.md`, `.agent/rules/project/modules.md` | adds a module, a cross-module call, an event, infra |
| BA `docs/ba/RTM.md` | delivers / changes a FR, US, BR |
| Lessons `.agent/memory/LESSONS.md` | review found a BLOCKER/MAJOR, rework, a 3× error, or a surprise — one line each |
| ADR `docs/adr/` | made a project-wide choice |

## 3. Docs check before `kit-task finish` (and after every big slice)
1. Re-read the diff since the task base (`git diff --stat <base>`) and walk the table above against it.
2. Create the missing doc (`kit-new doc`) or extend the existing one — prefer extending over a new file.
3. Every BLOCKER/MAJOR in the review line → a LESSONS line (what went wrong → what to do instead).
4. Run `kit-run docs`, then checkpoint.

## 4. Daily reports
- `kit-daily` runs at the end of **every** session and after `kit-task finish` — one file per working day, even when a session
  spans midnight. A day with commits and no report is a gap: write it from `git log` and the task logs.
