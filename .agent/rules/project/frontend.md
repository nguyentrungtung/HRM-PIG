# Frontend rules — HRM-PIG (React 19 + TS + Vite + Ant Design 6 + Tailwind 4, ADR-0017)
<!-- Project rules override .agent/rules/stack/react.md where they differ. Source: ADR-0009, ADR-0012, docs/architecture/ui-design-system.md. -->

## 1. Structure
- `features/<module>/{api,components,pages,__tests__}` + `index.ts` as the only import point; shared code in `shared/{api,ui,lib}`.
- Routes lazy-loaded per feature; `<RequirePermission>` hides UI only — the backend always enforces.
- Page frame = `shared/ui/AppLayout` (TASK-051). A new page: URL in `shared/paths.ts`, route in `app/router.tsx` with
  `handle: { crumb: '<i18n key>' }` and, if it belongs in the menu, a link in `app/navigation.ts` (with its `authority`). Pages
  render only their own content.
- **URLs (TASK-056) — English REST resources, never Vietnamese.** A page URL names the resource it shows, with the **same word
  as the API** (`docs/api/openapi.yaml`): plural noun, lowercase ASCII kebab-case — `/employees`, `/employees/:id`,
  `/employees/new` (create form), `/employees/:id/edit` (separate edit page, if any), `/companies`, `/units`, `/roles`,
  `/accounts`. Pages without an API resource use a short English word: `/login`, `/activate`, `/me` (the caller's own data),
  `/system-status`; `new` and `edit` are the only form words. No verbs for CRUD, no menu-group prefix (`/phan-quyen/…`, `/organization/…`), no accents, no `_` or capitals;
  ids are path params, filters / search / paging / sort are query params (`?q=&page=&size=&sort=`). Menu labels and
  breadcrumbs stay Vietnamese through i18n — only the URL is English. Every URL lives in `shared/paths.ts` (`paths.employee(id)`);
  links, `navigate()` and the router use it, never a string literal. `app/__tests__/paths.test.ts` fails the build when a route
  segment is not kebab-case or not an API resource / allowed page word (add a new page word to `UI_WORDS` only with a reason).
- Side menu (TASK-056): "Trang chủ" is selected on `/`; only the group of the current page is open (others open on click);
  the collapsed sidebar opens no sub-menu by itself (pop-ups on hover only).
- Toasts only through `useNotify()` (no direct `message.*` in features); an icon-only button is always `IconButton` (label = tooltip
  + `aria-label`). API docs for humans: Swagger UI at http://127.0.0.1:8082 in dev (reads `docs/api/openapi.yaml`).
- Feedback (TASK-052): every save / delete that succeeds shows a success toast (`useNotify`, key `<feature>.<screen>.done.<kind>`,
  name the target); a failure shows no success toast — the page or dialog shows the error (`ErrorAlert`). A destructive action
  (delete, lock, anything the user cannot simply undo) asks first with `useConfirm()` (centered dialog, red button, focus on
  "Huỷ"; pass `mutateAsync` so the button stays busy) — never `Popconfirm` / `Modal.confirm` directly. Undoable actions (unlock,
  resend) do not ask; an undoable change that is easy to trigger by mistake (drag-and-drop move) asks with
  `useConfirm({ tone: 'primary' })`. A control with no action explains why in a `Tooltip` (focusable).
- Page loading (TASK-053): the frame's `NavigationProgress` runs on every path change until the new page's code and first
  data are in (min 300 ms) — pages never build their own page-level loader; inside the page keep Skeleton / Table `loading`.
- No double submits (TASK-053): every control that sends data is busy while its request is open — `loading` /
  `confirmLoading` from **that** mutation's `isPending`, or `useConfirm` with `mutateAsync`. Several rows sharing one
  mutation: track each row's request (see `AccountsPage` `useRowRequests`) so only the clicked button is busy and a second
  click before the answer is ignored. A test clicks twice and expects one request.
- Drag and drop always has a keyboard / single-click alternative (WCAG 2.5.7), e.g. the org tree keeps "Chuyển đơn vị".
  Where a drop lands follows the pointer, not Ant's sideways-offset rule (TASK-056): the middle of a row = into it, its top /
  bottom edge = next to it; the target row is highlighted while dragging, and a drop that changes nothing says so (`notify.info`).

## 2. Styling (ADR-0012)
- Ant Design for complex interactive components (Table, Form controls, Select/TreeSelect, DatePicker, Tree, Upload, Modal/Drawer, Menu).
- Tailwind for page layout, spacing, typography and **custom components**. Missing in Ant Design → build it in `shared/ui/`
  (or `features/*/components` if used by one feature) with semantic HTML + Tailwind, keyboard access and the 4 states.
- Tokens only from `shared/ui/tokens.ts`. No inline `style`, no arbitrary colour values (`bg-[#…]`), no `!important`.
- Light and dark mode (TASK-053): every colour token exists in `tokens` **and** `darkTokens`; Ant's dark algorithm shifts
  seed colours, so check contrast with axe in both modes (Playwright `emulateMedia({ colorScheme })`). Brand-coloured
  **text** uses `text-link`; `bg-primary` / `text-primary` only where the primary is a background or a large shape.
- Do not restyle Ant internals with deep selectors; use theme tokens / component tokens first.

## 3. Data & API
- Types and client generated from `docs/api/openapi.yaml` (`kit-run apigen`) — no hand-written API types.
- Server state only in TanStack Query; query keys from a factory per feature (`employeeKeys.list(filters)`); mutations invalidate them.
- Client sends cookies + CSRF header; `401` → login; `problem+json` → message by `code` i18n key; field errors → form fields.
- Tables use server pagination/sort/filter, page size ≤ 100.

## 4. Forms
- react-hook-form + zod; schema mirrors the contract's constraints; submit button disabled while pending; show server field errors.

## 5. Text, dates, money
- All UI text via i18next keys `feature.screen.item` (vi first, en ready). Dates `dayjs` with `Asia/Ho_Chi_Minh`; money formatted `vi-VN`.

## 6. Tests & quality gates
- Vitest + Testing Library (query by role/label); API mocked with MSW; Playwright for the main journey of each story with UI + axe scan.
- TS `strict` + `noUncheckedIndexedAccess`; ESLint strict-type-checked, react-hooks, `--max-warnings=0`; Prettier;
  `eslint-plugin-jsx-a11y` tạm chưa dùng (chưa hỗ trợ ESLint 10) → trợ năng kiểm bằng quét axe trong Playwright ở mỗi hành trình chính
  (quyết định Tùng Nguyễn 2026-12-09, TASK-010); bật lại plugin khi có bản hỗ trợ ESLint 10;
  dependency-cruiser for feature boundaries.
