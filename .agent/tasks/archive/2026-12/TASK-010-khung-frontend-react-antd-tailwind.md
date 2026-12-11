---
id: TASK-010
title: Khung frontend React + Ant Design + Tailwind (token, layout, i18n, client API sinh tự động)
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: []
assignee:
branch: feature/TASK-010-khung-frontend-react-ant-design-tailwind
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn  2026-12-09 11:48
started: 2026-12-09
done: 2026-12-11
---
# TASK-010 — Khung frontend React + Ant Design + Tailwind (token, layout, i18n, client API sinh tự động)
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
Khung frontend React + Ant Design + Tailwind (token, layout, i18n, client API sinh tự động). Giai đoạn: P0 (docs/plan/ROADMAP.md). Ghi chú: Không phụ thuộc A1 → chạy song song bằng worktree.

Source: docs/plan/ROADMAP.md (TASK-008, 2026-12-09); docs/architecture/SOLUTION.md, ADR liên quan.

Hiện trạng (đọc 2026-12-09): `frontend/` chỉ có cấu hình kit (package.json devDeps eslint/prettier/typescript/c8/dependency-cruiser,
eslint.config.mjs strictTypeChecked, .dependency-cruiser.cjs mẫu, Dockerfile `npm ci` + `npm run build` → nginx). Chưa có `src/`, Vite, React.
`.agent/project.yaml` `cmd_apigen` còn trống. Kết quả mong đợi: khung React chạy được, token một nguồn cho Ant Design + Tailwind,
i18n tiếng Việt, cổng lint/type/test/arch của frontend chạy thật.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: chưa có đăng nhập; menu theo quyền và `<RequirePermission>` ở TASK-012/TASK-015
- [x] Data & validation — n/a: chưa có form; react-hook-form + zod vào cùng màn hình đầu tiên có form
- [x] Edge cases — đường dẫn không tồn tại → trang 404 (AC4); thiếu khoá dịch → hiện khoá, không vỡ trang
- [x] Errors — trang 404 tiếng Việt; lỗi render → error boundary của router hiện thông báo chung (không lộ stack)
- [x] Numbers — màn hình dùng được từ 360 px (NFR-05, ui-design-system.md §3)
- [x] State — n/a
- [x] Integrations — n/a trong task này: gọi API (`/api/v1/health`) chuyển sang TASK-047
- [x] Scope — xem Out of scope
- [x] Phiên bản — React 19 + Ant Design 6 (Q1, ADR-0017 proposed)

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | ADR-0009 ghi React 18 + AntD 5, bản hiện hành là React 19.3 + AntD 6.7. Dùng bản nào? | React 19 + Ant Design 6 (ghi ADR-0017) | Tùng Nguyễn / 2026-12-09 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given repo When chạy `.agent/scripts/kit-run lint` và `test` cho frontend Then ESLint (0 cảnh báo), tsc strict, Vitest, dependency-cruiser pass
- [x] AC2 — Given `tokens.ts` đổi màu chính When build Then cả component Ant Design và class Tailwind đổi theo (ADR-0012)
- [x] AC4 — Given người dùng mở đường dẫn không tồn tại When tải trang Then thấy trang 404 tiếng Việt qua i18n (negative)

## Out of scope
- AC3 cũ (client API sinh từ openapi.yaml, `kit-run apigen`, TanStack Query, trang gọi `/api/v1/health`) → **TASK-047**: tách trước khi
  làm vì cả 4 AC ước ~700 dòng > ngân sách 500.
- Đăng nhập, menu theo quyền (TASK-012, TASK-015); chế độ tối; tải font Be Vietnam Pro (dùng `font-family` có fallback system-ui);
  Playwright + axe (cùng hành trình đầu tiên có UI thật, TASK-012); Dockerfile/CI (TASK-011).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
- **Công cụ:** Vite 8 + `@vitejs/plugin-react`, TypeScript strict + `noUncheckedIndexedAccess`, Vitest (jsdom) + Testing Library +
  jest-dom. Script npm: `dev`, `build` (`tsc -b && vite build`), `test` (`vitest run`). ESLint thêm `eslint-plugin-react-hooks` và
  `eslint-plugin-jsx-a11y` (frontend.md §6) và luật cấm `style={…}`; giữ nguyên các luật kit.
- **Token (ADR-0012):** `shared/ui/tokens.ts` = nguồn duy nhất (màu, chữ, khoảng cách, bo góc theo ui-design-system.md §2).
  `shared/ui/theme.ts` sinh `ThemeConfig` của Ant Design 6 từ token, bật `cssVar` (prefix `ant`). `shared/ui/tailwind.css`:
  `@layer theme, base, antd, components, utilities;` + `@import "tailwindcss"` + `@theme inline { --color-primary: var(--ant-color-primary); … }`
  → class Tailwind (`bg-primary`, `text-danger`…) đọc đúng biến CSS do Ant sinh từ token. Không có giá trị màu nào viết hai nơi.
  `StyleProvider layer` để style Ant vào `@layer antd`.
- **App:** `app/main.tsx` → `app/providers.tsx` (`StyleProvider` + `ConfigProvider` theme + locale `vi_VN` + `App` của Ant để biến CSS
  phủ toàn trang; i18n) → `app/router.tsx` (React Router: `/` trang chủ tạm trong `AppLayout`, `*` → `NotFoundPage`, `errorElement`).
- **Layout:** `shared/ui/AppLayout.tsx` — header (tên hệ thống) + vùng nội dung bằng Tailwind, đáp ứng từ 360 px; menu trái để task sau.
  `shared/ui/NotFoundPage.tsx` dùng `Result` của Ant + nút về trang chủ.
- **i18n:** `shared/i18n/` i18next + react-i18next, mặc định `vi`, sẵn `en`; khoá theo `feature.screen.item` (`common.notFound.title`…);
  dayjs locale `vi`.
- **Kiến trúc:** `.dependency-cruiser.cjs` bật 2 luật mẫu sẵn có: `feature-public-api-only`, `shared-not-to-features`.
- **Tài liệu:** ui-design-system.md + frontend.md ghi React 19 / Ant Design 6 (ADR-0017); README phần frontend.
- Thư viện thêm (lý do: theo ADR-0009/0012, không có sẵn trong repo): react, react-dom, antd, @ant-design/cssinjs (StyleProvider layer),
  react-router, i18next, react-i18next, dayjs; dev: vite, @vitejs/plugin-react, tailwindcss, @tailwindcss/vite, vitest, jsdom,
  @testing-library/react, @testing-library/jest-dom, @testing-library/user-event, @types/react, @types/react-dom,
  eslint-plugin-react-hooks, eslint-plugin-jsx-a11y.

### Alternatives considered
- Viết biến `@theme` của Tailwind bằng tay song song với token Ant: hai nơi giữ một giá trị, dễ lệch — trái ADR-0012. Loại.
- Script sinh file CSS từ `tokens.ts` lúc build: chạy được nhưng thêm bước build và file sinh; AntD 6 đã phát biến CSS sẵn. Loại.
- Giữ React 18 + AntD 5: người dùng chọn React 19 + AntD 6 (Q1). Loại.

### Touches
- Mới: `frontend/{index.html,vite.config.ts,tsconfig*.json,src/**}`; sửa `frontend/package.json`, `eslint.config.mjs`, `.dependency-cruiser.cjs`.
- Docs: docs/adr/0017, docs/architecture/ui-design-system.md, .agent/rules/project/frontend.md, README.md. Không đổi backend, openapi.
- TASK-047 và mọi task UI sau dựa trên khung này.

### Risks
- `eslint-plugin-jsx-a11y` 6.10 chưa khai báo hỗ trợ ESLint 10 (peer ≤ 9): nếu cài/chạy lỗi → báo người dùng, không hạ luật, không ép cài.
- Biến CSS của Ant chỉ có trong phạm vi `App`/component Ant → bọc toàn app trong `App` của Ant; kiểm tay trên `npm run dev`.
- Rollback: `kit-task rollback --to base` (chỉ thêm file mới trong `frontend/`).

### Slices
1. Công cụ + token + theme + Tailwind (+ test token/theme) → AC1 (một phần), AC2. Checkpoint.
2. Router + layout + i18n + trang 404 (+ test) + luật dependency-cruiser + docs → AC1, AC4. Checkpoint.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-010.md (create: .agent/scripts/kit-new testplan TASK-010) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
docs/qa/TASK-010.md — TC-01…TC-07.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Bước 1 = Slice 1 · 2. Bước 2 = Slice 2 · 3. Tài liệu, review, verify, finish.

## 7. Result
- Khung `frontend/`: React 19, Vite 8, Ant Design 6, Tailwind 4, React Router, i18next (vi mặc định, en sẵn), dayjs `vi`; `AppLayout`
  (header + nội dung), `NotFoundPage` (404 tiếng Việt), `RouteError`; `tokens.ts` → `theme.ts` (`cssVar` prefix `ant`) → `tailwind.css`
  `@theme inline` chỉ tham chiếu `var(--ant-…)`. Build kiểm: `.bg-primary{background-color:var(--ant-color-primary)}`, thứ tự layer
  theme → base → antd → components → utilities.
- Cổng: ESLint (thêm react-hooks, cấm `style={…}` và màu tuỳ ý `bg-[#…]`), tsc strict + `noUncheckedIndexedAccess`, Prettier,
  dependency-cruiser bật `feature-public-api-only`, `shared-not-to-features` (thử vi phạm → bị chặn, TC-02). Vitest 6/6 pass; `npm run build` OK.
- Test viết trước và chạy đỏ (không resolve được module). File setup Vitest đặt ở `frontend/vitest.setup.ts` (ngoài `src`, vì là hạ tầng test).
- **Chưa làm được:** `eslint-plugin-jsx-a11y` 6.10.2 khai báo peer ESLint ≤ 9, npm từ chối cài với ESLint 10 → không cài, không ép
  (`--force`/`--legacy-peer-deps`); chờ người dùng quyết (xem Handoff). `npm audit`: 4 lỗ hổng mức moderate ở `glob` (gói dev, qua công cụ) — không `audit fix --force`.
- Docs: ui-design-system.md (React 19/AntD 6, cách nối token), frontend.md, README (phần frontend), ADR-0017.
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->

## Risks / rollback notes

## Progress log
- 2026-12-09 12:07 — finished, PR to develop
- 2026-12-09 11:55 — checkpoint cp-2: docs(TASK-010): record review
- 2026-12-09 11:55 — Review: BLOCKER 0 · MAJOR 0 · MINOR 2 — jsx-a11y chua cai duoc (ESLint 10), cho nguoi dung quyet; npm audit 4 moderate o glob (dev). Khong style inline, mau chi tu token, i18n day du [code 252d46054a1f]
- 2026-12-09 11:54 — checkpoint cp-1: feat(frontend): add React skeleton, tokens and 404
- 2026-12-09 11:54 — checkpoint cp-1: feat(frontend): add React skeleton with tokens, Tailwind, i18n and 404
- 2026-12-09 11:54 — checkpoint cp-1: feat(frontend): add React skeleton with tokens, Tailwind, i18n and 404
- 2026-12-09 11:48 — Plan approved by Tùng Nguyễn 
- 2026-12-09 11:35 — started on feature/TASK-010-khung-frontend-react-ant-design-tailwind (base: develop @ bd4c3e6)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
