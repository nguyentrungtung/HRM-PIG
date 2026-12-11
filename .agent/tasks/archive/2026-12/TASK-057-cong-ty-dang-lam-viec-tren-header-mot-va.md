---
id: TASK-057
title: Công ty đang làm việc trên header, một vai trò mỗi công ty, bỏ nhân bản vai trò
status: done
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G6
change: 
depends_on: []
assignee:
branch: feature/TASK-057-cong-ty-dang-lam-viec-tren-header-mot-va
worktree: ../HRM-TASK-057
issue:
created: 2026-12-11
plan_approved: Tùng Nguyễn 2026-12-11 15:19
started: 2026-12-11
done: 2026-12-11
---
# TASK-057 — Công ty đang làm việc trên header, một vai trò mỗi công ty, bỏ nhân bản vai trò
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
Source: yêu cầu của người dùng trong chat, 2026-12-11 (3 ảnh: trang Vai trò, hộp "Đổi vai trò", ô chọn công ty).

Bốn điểm người dùng nêu:
1. **Bỏ nút "Nhân bản"** ở trang Vai trò, vì nó gần giống nút "Sửa".
   Hiện nút này điền sẵn form tạo vai trò từ một vai trò có sẵn (`RoleDialog` mode `copy`, US-08 AC1, BR-02 "sửa hoặc nhân bản").
2. **Một tài khoản chỉ có một vai trò.** Hiện hộp "Đổi vai trò" (`AccountDialog` + `AssignmentRow`) cho thêm nhiều dòng công ty × vai trò, và `PUT /accounts/{id}/assignments` nhận tối đa 20 vai trò. BR-02 hiện ghi "nhiều vai trò thì quyền là hợp".
   Ràng buộc DB hiện tại chỉ là `uq_iam_role_assignment (account_id, role_id, unit_id)`, nên cùng một công ty vẫn có thể có nhiều vai trò. Đã đo trên DB dev: 8 dòng gán, không tài khoản nào có 2 vai trò trong cùng một công ty.
3. **Chọn "công ty đang làm việc" một lần trên header**, thay vì mỗi trang có một ô chọn công ty riêng.
   Hiện các ô chọn riêng nằm ở `OrgTreePage`, `RolesPage`, `EmployeesPage` (có cả "tất cả công ty") và ô công ty trong `ProfileFields`. `AccountsPage` thì liệt kê tài khoản của mọi công ty.
   Menu và nút đang dựa trên `me.permissions`, tức tập quyền gộp của mọi công ty, trong khi backend kiểm quyền theo từng công ty (`CallerAccess.can(companyId, …)`). Vì vậy có thể hiện ra nút mà bấm vào lại bị từ chối.
4. **Đăng nhập đúng lần đầu không vào được, lần hai mới vào.**
   - Nguyên nhân (đã sửa ở TASK-056, merge e57c5bf): sau khi đăng xuất hoặc gặp một 401, cache `me` của TanStack Query giữ giá trị `null`. Đăng nhập thành công rồi chuyển về trang chủ, nhưng `RequireAuth` vẫn đọc `null` cũ nên đẩy về `/login`. Lần thử thứ hai thì `me` đã được tải lại.
   - App không dùng JWT hay refresh token mà dùng session cookie (Spring Session/Redis) + cookie CSRF. Đã thử bằng curl với cookie trống: `GET /auth/csrf` → 204 có `XSRF-TOKEN`; `POST /auth/login` mang header → 401 `IDENTITY_BAD_CREDENTIALS` (không phải 403 CSRF). Như vậy CSRF và 401/403 không gây lỗi này.
   - Ảnh của người dùng vẫn mở `/phan-quyen/vai-tro` (URL cũ) mà trang vẫn hiện, nghĩa là tab đang chạy bundle cũ trước e57c5bf.
   - nginx trả `index.html` mà không có `Cache-Control` (chỉ có `Last-Modified`/`ETag`), nên Chrome được phép cache theo heuristic và có thể giữ bundle cũ sau khi build lại. Task này thêm header để mỗi lần tải trang luôn lấy bản mới.

## 2. Clarifications
- [x] Actor & permission — quản trị hệ thống thấy mọi công ty. Người khác thấy các công ty mình có vai trò. Quyền xét theo công ty đang làm việc; backend vẫn kiểm theo công ty như hiện tại (`RoleGuard`).
- [x] Data & validation — mỗi (tài khoản, công ty) có tối đa 1 vai trò, ràng buộc bằng unique index. Vai trò phạm vi UNIT vẫn cần đơn vị gốc của công ty đó.
- [x] Edge cases — người chỉ có 1 công ty: header hiện tên công ty, không có dropdown. Công ty đã lưu mà không còn quyền: tự chuyển sang công ty đầu tiên. Không có công ty nào (quản trị hệ thống trên DB trống): trang hiện trạng thái trống như cũ.
- [x] Errors — gán vai trò của công ty khác với công ty trên đường dẫn → 422 `IDENTITY_INVALID_ASSIGNMENT` (như lỗi gán vai trò hiện có). Không có quyền → 403 như cũ.
- [x] Numbers — n/a: mỗi người chỉ vài công ty, không có số liệu mới.
- [x] State — n/a: không đổi trạng thái tài khoản (PENDING/ACTIVE/DISABLED).
- [x] Integrations — n/a: chỉ SPA gọi các endpoint này, nên đổi hợp đồng API cùng lúc với frontend.
- [x] Scope — xem "Out of scope".

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Một tài khoản có bao nhiêu vai trò? | Một vai trò mỗi công ty. Người làm cho cả PIG và FEED có một vai trò ở mỗi công ty. Hộp sửa chỉ còn một ô chọn vai trò của công ty đang làm việc. | Tùng Nguyễn, 2026-12-11 |
| 2 | Ô chọn công ty trên header áp dụng tới đâu? | Mọi trang theo công ty (Cơ cấu, Nhân sự, Vai trò, Tài khoản); bỏ ô chọn công ty trong từng trang. Menu và nút theo quyền ở công ty đó. Danh sách công ty là các công ty mình có vai trò (quản trị hệ thống thấy tất cả). Lựa chọn được nhớ sau khi tải lại. | Tùng Nguyễn, 2026-12-11 |
| 3 | Bỏ nút "Nhân bản"? | Bỏ, vì nó giống nút "Sửa". | Tùng Nguyễn, 2026-12-11 (chat) |

- CONFIRMED: migration xoá dòng gán thừa nếu một (tài khoản, công ty) có hơn 1 vai trò, giữ dòng tạo sớm nhất. Dev hiện có 0 dòng như vậy; staging/prod chưa có dữ liệu. (Tùng Nguyễn, 2026-12-11)
- CONFIRMED: cấp vai trò cho một tài khoản đã có ở công ty khác: quản trị hệ thống làm được vì danh sách của họ có mọi tài khoản. Người khác thì chưa — đây vẫn là câu hỏi còn treo ở TASK-023. (Tùng Nguyễn, 2026-12-11)

## Acceptance criteria
- [x] AC1 — Given trang Vai trò When người dùng xem cột Thao tác Then chỉ có "Sửa" và "Xoá", không còn "Nhân bản" (US-08, BR-02).
- [x] AC2 — Given một tài khoản đã có vai trò ở công ty A When gán thêm vai trò thứ hai cũng của công ty A (qua API hoặc DB) Then bị từ chối (422 `IDENTITY_INVALID_ASSIGNMENT` / unique index) và tài khoản vẫn chỉ có 1 vai trò ở A.
- [x] AC3 — Given hộp "Đổi vai trò" ở công ty đang làm việc A When mở cho một tài khoản Then chỉ có một ô chọn vai trò của A (thêm ô đơn vị nếu vai trò phạm vi đơn vị). Lưu thì đổi vai trò ở A, vai trò ở công ty khác giữ nguyên.
- [x] AC4 — Given tài khoản có vai trò ở A When người quản lý ở A bấm "Gỡ khỏi công ty" và xác nhận Then tài khoản không còn vai trò ở A và biến khỏi danh sách tài khoản của A (với người không phải quản trị hệ thống).
- [x] AC5 — Given người dùng có vai trò ở PIG và FEED When đăng nhập Then header có ô "Công ty đang làm việc" liệt kê đúng PIG và FEED (quản trị hệ thống: mọi công ty). Nếu chỉ có 1 công ty thì hiện tên công ty, không có dropdown.
- [x] AC6 — Given công ty đang làm việc là FEED When mở Cơ cấu tổ chức, Nhân sự, Vai trò, Tài khoản Then mỗi trang chỉ hiện dữ liệu của FEED và không còn ô chọn công ty riêng. Thêm nhân viên mới thì nhân viên thuộc FEED.
- [x] AC7 — Given người dùng có quyền EMPLOYEES:CREATE ở PIG nhưng không có ở FEED When chuyển sang FEED Then menu và nút "Thêm nhân viên" ẩn đi. Chuyển về PIG thì hiện lại.
- [x] AC8 — Given đã chọn FEED When tải lại trang hoặc đăng nhập lại Then vẫn làm việc với FEED. Nếu công ty đã lưu không còn trong danh sách thì tự chọn công ty đầu tiên.
- [x] AC9 — Given `GET /auth/me` When gọi Then trả quyền theo từng công ty (`companies[].companyId/permissions`) để giao diện dùng thay cho tập gộp `permissions` (giữ `permissions` ở trạng thái deprecated để không gãy tương thích hợp đồng).
- [x] AC10 — Given frontend nginx When tải `index.html` (hoặc một URL trang) Then có `Cache-Control: no-cache`. Khi tải `/assets/*` Then có cache dài hạn `immutable`. Header bảo mật vẫn còn trên cả hai.

## Out of scope
- Cho người không phải quản trị hệ thống thêm một tài khoản đã có (của công ty khác) vào công ty mình → TASK-023 (câu hỏi đã ghi ở TASK-015 §7).
- Trang Công ty (quản trị hệ thống quản lý mọi công ty) vẫn ở cấp tập đoàn, không lọc theo công ty đang làm việc.
- Báo cáo hợp nhất nhiều công ty → TASK-025.
- Không đổi cách backend tính phạm vi dữ liệu (`DataScopes`, RLS).

## 3. Solution
### Approach
**Backend (contract-first: `docs/api/openapi.yaml` → `kit-run apigen`)**
1. Migration `V2026121115xx__iam_one_role_per_company.sql`:
   - Xoá dòng gán thừa, giữ dòng có `created_at` sớm nhất.
   - `create unique index uq_iam_role_assignment_company on iam_role_assignment (account_id, company_id)`.
2. API tài khoản theo công ty (Expand → Migrate → Deprecate để qua gate `oasdiff`):
   - `GET /companies/{companyId}/accounts`: quản trị hệ thống thấy mọi tài khoản, người khác thấy tài khoản có vai trò ở công ty đó mà mình được xem. Mỗi dòng có `role` (nullable) ở công ty đó.
   - `POST /companies/{companyId}/accounts` nhận `{email, roleId, unitId}`, đúng một vai trò thuộc `companyId` (khác công ty → 422).
   - `PUT /accounts/{id}/companies/{companyId}/role` nhận `{roleId, unitId}` → đặt hoặc thay vai trò ở công ty đó. Vai trò thuộc công ty khác → 422.
   - `DELETE /accounts/{id}/companies/{companyId}/role` → 204 (gỡ khỏi công ty).
   - Giữ `GET|POST /accounts` và `PUT /accounts/{id}/assignments` ở trạng thái `deprecated: true` (`x-sunset: 2027-03-31`) để không breaking hợp đồng v1, nhưng `RoleAssigner.assign` vẫn chặn tối đa 1 vai trò mỗi công ty (422).
   - Dùng lại `RoleAssigner.assign` (kiểm `checkManages`/`checkGrantable`) và `loadManaged`/`checkCovers`. Phát `AccessChanged` như cũ.
3. `MeResponse`: thêm `companies: [{companyId, permissions[]}]` lấy từ `AccountAccess.companyAuthorities`; giữ `permissions` gộp ở trạng thái `deprecated: true` cho tương thích ngược, SPA chỉ đọc `companies`.

**Frontend**
4. `shared/company` (hoặc `features/organization`): `WorkingCompanyProvider` + `useWorkingCompany()` → `{companyId, companies, setCompanyId}`.
   - Lưu vào `localStorage` theo từng tài khoản.
   - Danh sách: quản trị hệ thống → `useCompanies()`; người khác → các công ty trong `me.companies` (tên lấy từ `useCompanies()`).
   - `CompanySwitcher` trên header, cạnh nút sáng/tối. Chỉ 1 công ty → hiện tên; nhiều công ty → `Select` có nhãn truy cập "Công ty đang làm việc".
5. `can(me, authority)` → `can(me, companyId, authority)` và hook `useCan()` đọc công ty đang làm việc. Áp vào `navigation.ts` và các trang.
6. Bỏ ô chọn công ty trong `OrgTreePage`, `RolesPage`, `EmployeesPage`, `ProfileFields` (nhân viên mới thuộc công ty đang làm việc). `AccountsPage` lọc theo công ty.
   - `AccountDialog`: tạo mới = email + 1 vai trò (+ đơn vị). Đổi vai trò = 1 vai trò. Thêm nút "Gỡ khỏi công ty" có `useConfirm`.
   - Xoá `AssignmentRow` nếu không còn dùng.
7. Bỏ mode `copy` của `RoleDialog` và nút "Nhân bản", cùng chuỗi i18n tương ứng.
8. `frontend/nginx.conf`:
   - `location = /index.html` và fallback SPA trả `Cache-Control: no-cache`; `location /assets/` trả `public, max-age=31536000, immutable`.
   - Lặp lại các `add_header` bảo mật trong từng location, vì nginx không kế thừa `add_header` của `server` khi location có `add_header` riêng.

**Docs**
- BR-02 trong `docs/ba/REQUIREMENTS.md`: một vai trò mỗi công ty, quyền theo công ty đang làm việc, bỏ "nhân bản". Cập nhật US-08 AC1 và wireframe, `docs/ba/RTM.md` nếu cần.
- `docs/modules/identity.md`, `docs/architecture/ui-design-system.md` (header + công ty đang làm việc), `docs/GLOSSARY.md` ("Công ty đang làm việc").
- ADR "Công ty đang làm việc + một vai trò mỗi công ty" (proposed, người dùng quyết định).

### Alternatives considered
- **Giữ `PUT /accounts/{id}/assignments` (thay cả danh sách) và chỉ thêm luật 1 vai trò/công ty.** Bị loại: hộp sửa giờ chỉ biết một công ty, gửi cả danh sách thì phải giữ hộ vai trò ở các công ty khác, dễ xoá nhầm. Sub-resource theo công ty nói đúng ý "vai trò của tài khoản ở công ty X".
- **Gửi công ty đang làm việc trong header `X-Company-Id` và để backend giới hạn mọi API theo đó.** Bị loại: các API đã nhận `companyId` trên đường dẫn hoặc query và kiểm quyền theo công ty; thêm header là thêm một nguồn sự thật thứ hai mà không thêm an toàn.
- **Một vai trò duy nhất cho mỗi tài khoản.** Người dùng đã chọn "mỗi công ty", để người làm cho nhiều công ty vẫn có vai trò riêng ở từng nơi.

### Touches
- Backend identity: `AccountController`, `AccountService`, `RoleAssigner`, DTO (`AccountRequest`, `AccountResponse`, `AssignmentsRequest` → mới, `MeResponse`), `AuthController.me`, `IdentityErrorCode`, migration mới. Seed dev (`IdentityDevSeed`) vẫn 1 vai trò/công ty.
- `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts` (sinh lại).
- Frontend: `app/router.tsx` (header), `app/navigation.ts`, `app/SideMenu.tsx`, `features/identity/api/useAuth.ts`, `features/access/*`, `features/organization/pages/OrgTreePage.tsx`, `features/employee/pages/EmployeesPage.tsx`, `features/employee/components/ProfileFields.tsx`, i18n `vi`, `frontend/nginx.conf`.
- Test: `AccountIntegrationTest`, `AuthIntegrationTest`, `AccessIntegrationTest`, test frontend `access`, `employee`, `organization`, `layout`, e2e `layout`/`org-tree`/`feedback` (mock `/auth/me` có dạng mới).

### Risks
- **Đổi hợp đồng `/auth/me` và `/accounts` làm vỡ client cũ.** Chỉ SPA dùng các API này và được build cùng lúc; header `no-cache` (AC10) giúp tab nạp bundle mới.
- **Unique index lỗi nếu staging có dữ liệu trùng.** Migration xoá trùng trước khi tạo index; staging/prod chưa có dữ liệu.
- **Ẩn nhầm nút vì đọc quyền sai công ty.** Có test cho AC7; backend vẫn là chốt chặn cuối.
- Rollback: `kit-task revert TASK-057`. Unique index là migration mới, gỡ bằng một migration ngược nếu cần.

### Slices
1. Test đỏ backend (AC2, AC3, AC4, AC9) → migration + API + `/auth/me` → xanh, `apigen`, checkpoint.
2. Test đỏ frontend cho công ty đang làm việc (AC5, AC7, AC8) → provider + switcher + `can` theo công ty → xanh, checkpoint.
3. Các trang theo công ty đang làm việc, bỏ ô chọn riêng (AC6), hộp tài khoản 1 vai trò + gỡ (AC3, AC4), bỏ Nhân bản (AC1) → checkpoint.
4. nginx cache (AC10), e2e, docs (BR-02, US-08, module, UI, glossary, ADR) → verify.

## 4. Test plan
Xem `docs/qa/TASK-057.md`.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Backend + OpenAPI: viết test tích hợp (`AccountIntegrationTest`, `AccessIntegrationTest`), thêm migration `V202612111500__iam_one_role_per_company.sql`, cập nhật `docs/api/openapi.yaml`, `AccountController`, `AccountService`, `RoleAssigner`, `AuthController` (`/auth/me` trả quyền theo công ty) và chạy `kit-run apigen` → checkpoint `cp-1`.
2. Frontend + nginx: tạo `features/workspace` (`useCompanies`, `useWorkingCompany`, `CompanySwitcher` trên header, cố định header `sticky top-0`), đổi `can(me, companyId, authority)` cho menu và các trang Cơ cấu, Nhân sự, Vai trò, Tài khoản; rút gọn `AccountDialog` còn một vai trò + nút "Gỡ khỏi công ty" có xác nhận; bỏ nút "Nhân bản" vai trò; cấu hình `Cache-Control` và lặp lại header bảo mật trong `frontend/nginx.conf` → checkpoint `cp-2`.
3. Tài liệu + QA + E2E: cập nhật `docs/ba/REQUIREMENTS.md` (BR-02), `US-08`, `US-09`, `UC-05`, `docs/modules/identity.md`, `docs/architecture/ui-design-system.md`, `docs/GLOSSARY.md`, `ADR-0020` (`proposed`), `docs/qa/TASK-057.md` và test e2e Playwright → checkpoint `cp-3`.
4. Review & kiểm chứng container: code review diff `kit/TASK-057/base..HEAD` (0 BLOCKER, 0 MAJOR, sửa 5 MINOR), kiểm tra Vite build chunk `organization-*.js`, kiểm tra container thực tế + `curl` TC-18 + nghiệm thu giao diện với người dùng, tạo task theo sau `TASK-058` → checkpoint `cp-4`/`cp-5`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
- **Thay đổi chính:**
  - **Backend & DB:** migration `V202612111500__iam_one_role_per_company.sql` khử trùng và đặt unique index `uq_iam_role_assignment_company (account_id, company_id)`; thêm bộ API theo công ty `GET|POST /companies/{companyId}/accounts` và `PUT|DELETE /accounts/{id}/companies/{companyId}/role` (trả 422 `IDENTITY_INVALID_ASSIGNMENT` khi vai trò khác công ty hoặc gán >1 vai trò cùng công ty); `GET /auth/me` trả `companies[{companyId, permissions}]`; các endpoint/trường cũ (`GET|POST /accounts`, `PUT /accounts/{id}/assignments`, `/auth/me.permissions`) được giữ với `deprecated: true` + `x-sunset: 2027-03-31` để tiến hoá hợp đồng không breaking (`oasdiff` xanh) nhưng vẫn cưỡng chế luật 1 vai trò/công ty ở `RoleAssigner`.
  - **Frontend:** thêm `features/workspace` (`useCompanies`, `useWorkingCompany`, `CompanySwitcher`) đặt trên header cố định (`sticky top-0 z-10`), lưu lựa chọn theo tài khoản (`workspace:company:<accountId>`); `can(me, companyId, authority)` áp cho menu và các trang Cơ cấu tổ chức, Nhân sự, Vai trò, Tài khoản (bỏ các ô chọn công ty riêng từng trang); hộp tài khoản chỉ còn 1 vai trò + thao tác "Gỡ khỏi công ty" có hộp xác nhận; bỏ nút "Nhân bản" vai trò.
  - **nginx:** `index.html` và fallback SPA trả `Cache-Control: no-cache`; `/assets/*` trả `Cache-Control: public, max-age=31536000, immutable`; lặp lại 3 header bảo mật trong từng `location`.
- **Kiểm chứng:**
  - `.agent/scripts/kit-run format_check lint typecheck arch test`: backend full test xanh, frontend 130/130 xanh, lint/typecheck/arch sạch.
  - E2E Playwright: 17/17 xanh (`frontend/e2e/layout.spec.ts`, `org-tree.spec.ts`, `feedback.spec.ts`).
  - Bundle Vite (`npx vite build`): sinh chunk riêng `organization-*.js`, không có cảnh báo `INEFFECTIVE_DYNAMIC_IMPORT`.
  - Container (`kit-run up` + TC-18): `curl -sI http://127.0.0.1:8081/login` trả `Cache-Control: no-cache` + `X-Content-Type-Options: nosniff`; `curl -sI /assets/index-Bj5H9t8B.js` trả `public, max-age=31536000, immutable` + `X-Content-Type-Options: nosniff`. Người dùng đã đăng nhập kiểm tra giao diện thực tế.
  - **Ghi chú TDD:** các test frontend của working company (`frontend/src/app/__tests__/working-company.test.tsx`) được viết sau code, chưa thấy đỏ trước khi cài đặt.
- **Follow-ups:** tạo `TASK-058` (bổ sung trường ngày nghỉ việc cho hồ sơ nhân sự theo góp ý nghiệm thu); `ADR-0020` đang ở trạng thái `proposed` chờ người dùng quyết định (`kit-adr accept|reject 0020`).

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/identity.md` |
| Data model (migrations → data-model doc) | `backend/src/main/resources/db/migration/V202612111500__iam_one_role_per_company.sql`, `docs/modules/identity.md` |
| API contract | `docs/api/openapi.yaml` |
| Security / personal data | n/a — không thêm dữ liệu cá nhân mới và không đổi mô hình biên tin cậy hay RLS ở backend |
| Glossary (`docs/GLOSSARY.md`) | `docs/GLOSSARY.md` |
| Architecture / module boundaries | `docs/architecture/ui-design-system.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/REQUIREMENTS.md`, `docs/ba/stories/US-08-tao-vai-tro-va-gan-quyen.md`, `docs/ba/stories/US-09-tao-tai-khoan-va-gan-vai-tro.md`, `docs/ba/use-cases/UC-05-quan-ly-vai-tro-va-phan-quyen.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | `docs/adr/0020-cong-ty-dang-lam-viec-tren-header-va-mot-vai-tro-m.md`, `.agent/memory/DECISIONS.md` |

## Risks / rollback notes
- Rollback code: `.agent/scripts/kit-task revert TASK-057`.
- DB: migration `V202612111500__iam_one_role_per_company.sql` đã chạy trên DB dev; nếu cần hoàn tác ràng buộc 1 vai trò/công ty thì thêm migration ngược xoá index `uq_iam_role_assignment_company`.

## Progress log
- 2026-12-11 20:43 — checkpoint cp-12: Update review fingerprint after formatting
- 2026-12-11 20:43 — Review: BLOCKER 0 · MAJOR 0 · MINOR 5 fixed — by Gemini 4 Hydrogen [code 1e9ba2fe9f29]
- 2026-12-11 20:43 — checkpoint cp-11: Format access.test.tsx with Prettier
- 2026-12-11 20:39 — checkpoint cp-10: Update review fingerprint for non-breaking OpenAPI changes
- 2026-12-11 20:39 — Review: BLOCKER 0 · MAJOR 0 · MINOR 5 fixed — by Gemini 4 Carbon [code 32eb9c86d41a]
- 2026-12-11 20:38 — checkpoint cp-9: Evolve OpenAPI without breaking changes via company accounts sub-resource and deprecation
- 2026-12-11 20:15 — finished, PR to develop
- 2026-12-11 20:13 — checkpoint cp-8: Accept ADR-0020
- 2026-12-11 20:08 — finished, PR to develop
- 2026-12-11 20:06 — checkpoint cp-7: Mark TC-18 manual pass in QA plan
- 2026-12-11 20:04 — checkpoint cp-6: Record final code review fingerprint
- 2026-12-11 20:04 — Review: BLOCKER 0 · MAJOR 0 · MINOR 5 fixed — by Gemini 4 Carbon [code b2118f9ee100]
- 2026-12-11 20:03 — checkpoint cp-5: Sticky header, UC-05, QA pass status and TASK-057 result
- 2026-12-11 18:54 — Review: BLOCKER 0 · MAJOR 0 · MINOR 4 fixed · MINOR 1 (UC-05) — by Gemini 4 Hydrogen [code 6b66510e39f6]
- 2026-12-11 18:53 — checkpoint cp-4: Fix minor code review findings in frontend and identity doc
- 2026-12-11 18:46 — checkpoint cp-3: Docs, ADR-0020, QA plan and header e2e for the working company
- 2026-12-11 15:38 — checkpoint cp-2: Frontend: working company in the header, rights per company, one-role account dialog, no role copy; nginx cache headers
- 2026-12-11 15:25 — checkpoint cp-1: Backend: one role per company, account role per company API, per-company rights in /auth/me
- 2026-12-11 15:19 — Plan approved by Tùng Nguyễn
- 2026-12-11 15:17 — started in worktree ../HRM-TASK-057 on feature/TASK-057-cong-ty-dang-lam-viec-tren-header-mot-va (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-11 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
- 2026-12-11 — Code xong 3 slice (backend, frontend, nginx) + docs/ADR-0020/QA; mọi test xanh (backend full, frontend 130/130,
  e2e 17/17, lint/typecheck/arch). **Chưa**: review, xem trên container, TC-18, tick AC + §7, verify, finish.
- Bước kế: (1) code review diff `kit/TASK-057/base..HEAD` → `kit-task review "…"`; (2) `kit-run up` từ worktree, `curl -sI`
  `/login` và một file `/assets/*.js` (TC-18), xem tận mắt header/menu/Tài khoản; (3) tick AC1–AC10, Status `pass` trong
  `docs/qa/TASK-057.md`, viết §5 + §7 (Docs impact) ; (4) `kit-task verify` → `kit-task finish`.
- Lưu ý: test frontend của working company được viết SAU code (chưa thấy đỏ) — ghi trung thực ở §7. `features/workspace` không
  được import trang nào (nếu không, trang Cơ cấu bị kéo vào bundle chính — kiểm bằng `npx vite build`, phải có chunk
  `organization-*.js`). ADR-0020 `proposed`: chỉ người dùng chạy `kit-adr accept`.
