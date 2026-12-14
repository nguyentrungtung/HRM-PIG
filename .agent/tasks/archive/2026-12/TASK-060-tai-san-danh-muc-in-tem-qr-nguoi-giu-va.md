---
id: TASK-060
title: Tài sản: danh mục, in tem QR, người giữ và lịch sử
status: done
type: feature
priority: P2
tags: []
size: M
template: 4
goal_ref: G5
change: 
depends_on: []
assignee:
branch: feature/TASK-060-tai-san-danh-muc-in-tem-qr-nguoi-giu-va
worktree: ../HRM-TASK-060
issue:
created: 2026-12-13
plan_approved: Tùng Nguyễn 2026-12-13 22:55
started: 2026-12-13
done: 2026-12-14
---
# TASK-060 — Tài sản: danh mục, in tem QR, người giữ và lịch sử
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
Module `asset` mới (M2, E8) theo luồng đơn giản người dùng chốt ngày 2026-12-13 (TASK-059): danh mục tài sản/máy móc theo công ty,
loại tài sản có tiền tố mã, mã tự sinh, in tem QR khổ A4 để dán lên tài sản, giao/thu hồi cho người giữ hoặc vị trí kèm lịch sử,
"Tài sản của tôi" cho nhân viên. Không biên bản, không xác nhận, không kiểm kê.

Source: US-37 (`docs/ba/stories/US-37-danh-muc-tai-san.md`), US-39 (`docs/ba/stories/US-39-cap-phat-va-thu-hoi-tai-san-co-bien-ban.md`),
BR-31, FR-47, FR-48, FR-68 (`docs/ba/REQUIREMENTS.md`); ADR-0022 (proposed); docs/plan/ROADMAP.md (TASK-059, 2026-12-13).

Đã đọc (TASK-059): module `asset` đã khai trong `.agent/rules/project/modules.md` nhưng chưa có trên đĩa; lưu file nằm trong
`document` (`FileStoragePort`, internal) — task này dựng `AttachmentFacade` công khai để lưu ảnh tài sản (ADR-0022).
Quyền theo công ty qua `CallerAccess` (`can`/`reaches`); thêm chức năng mới vào `Feature`. Dữ liệu mẫu dev: thêm một `DevSeedStep`.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — chức năng mới `ASSETS` (VIEW/CREATE/UPDATE/DELETE) theo công ty; HR mẫu đủ quyền, Quản trị mọi quyền; nhân viên chỉ `/assets/mine`. Không quyền → 403, công ty khác → 404 (RLS)
- [x] Data & validation — BR-31, data-model LOAI_TAI_SAN/TAI_SAN/LICH_SU_TAI_SAN; mã ≤ 40, duy nhất trong công ty không phân biệt hoa thường; tiền tố 2–6 chữ hoa/số; giá trị VND ≥ 0
- [x] Edge cases — trùng mã, sinh mã đồng thời (khoá dòng loại), giao khi đang giữ, thanh lý khi đang giữ, ảnh sai loại / nhiễm virus
- [x] Errors — RFC 9457: 400 theo trường, 403, 404, 409 `ASSET_CODE_TAKEN` / `ASSET_NOT_IN_STOCK` / `ASSET_HELD` / `ASSET_INVALID_TRANSITION`
- [x] Numbers — vài nghìn tài sản/công ty; danh sách phân trang 20 (tối đa 100); in tối đa 240 tem/lần (10 tờ); ảnh ≤ 5 MB
- [x] State — BR-31 + `docs/ba/process.md` (Trong kho, Đang dùng, Hỏng, Mất, Thanh lý)
- [x] Integrations — asset → employee (`EmployeeFacade.summary/profileByAccount`), organization (`unitCompanyId`), document (`AttachmentFacade` mới, ADR-0022); ClamAV không chạy → từ chối tải ảnh
- [x] Scope — xem Out of scope

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Luồng tài sản gồm những gì? | Danh mục + tem + người giữ/vị trí + lịch sử; không biên bản, không xác nhận, không kiểm kê | người dùng, 2026-12-13 |
| 2 | Tem in kiểu gì? | QR + mã chữ (+ tên ngắn), nhiều tem trên tờ A4; QR mở trang tài sản, cần đăng nhập | người dùng, 2026-12-13 |

CONFIRMED: lưới tem mặc định 3 × 8 = 24 tem/tờ A4 (decal 70 × 37 mm), in bằng trang HTML + CSS `@page` qua hộp in của trình duyệt (không sinh PDF phía server). (Tùng Nguyễn, 2026-12-13)
CONFIRMED: QR sinh ở frontend (thư viện QR nhỏ, ghi lý do khi thêm phụ thuộc); nội dung QR = URL tuyệt đối `/assets/{id}` của hệ thống. (Tùng Nguyễn, 2026-12-13)
CONFIRMED: mã tự sinh = tiền tố loại + "-" + 4 chữ số tăng dần theo công ty và loại; HR sửa được mã, vẫn phải duy nhất trong công ty. (Tùng Nguyễn, 2026-12-13)
CONFIRMED: quyền: HR (vai trò có chức năng Tài sản) xem/thêm/sửa/giao/thu hồi trong phạm vi công ty; nhân viên chỉ thấy "Tài sản của tôi". (Tùng Nguyễn, 2026-12-13)

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tôi thêm laptop loại "Laptop" (tiền tố "LT") serial "SN123" để trống mã When lưu Then tài sản có mã "LT-0001" và trạng thái Trong kho
- [x] AC2 — Given đã có mã "LT-0001" trong công ty When tôi thêm hoặc sửa tài sản thành mã "LT-0001" Then hệ thống báo trùng mã (negative)
- [x] AC3 — Given "LT-0001" đang có người giữ When tôi thanh lý Then hệ thống từ chối, yêu cầu thu hồi trước (negative)
- [x] AC4 — Given tôi chọn 30 tài sản When bấm "In tem" Then trang in A4 có 30 tem, mỗi tem có QR, mã và tên ngắn
- [x] AC5 — Given tôi có quyền xem tài sản When mở đường dẫn trong QR của "LT-0001" Then thấy trang chi tiết "LT-0001"
- [x] AC6 — Given người dùng không có quyền xem tài sản của công ty đó When mở đường dẫn trong QR Then hệ thống không hiện thông tin tài sản (negative)
- [x] AC7 — Given "LT-0001" Trong kho When tôi giao cho nhân viên X Then tài sản Đang dùng, người giữ là X và lịch sử có dòng giao (ngày, người thao tác)
- [x] AC8 — Given "LT-0001" đang do X giữ When tôi giao cho Y mà chưa thu hồi Then hệ thống từ chối (negative)
- [x] AC9 — Given tôi thu hồi "LT-0001" với tình trạng Hỏng When lưu Then tài sản Hỏng, không còn người giữ và lịch sử có dòng thu hồi
- [x] AC10 — Given máy chiếu "MC-0002" When tôi đặt vị trí "Phòng họp tầng 3" thuộc đơn vị Văn phòng Then tài sản Đang dùng tại vị trí đó
- [x] AC11 — Given X đang giữ 2 tài sản When X mở "Tài sản của tôi" Then thấy đúng 2 tài sản đó, chỉ xem
- [x] AC12 — Given HR công ty A When gọi API danh sách tài sản Then không thấy tài sản của công ty B (negative, RLS)

## Out of scope
- Kiểm kê (US-38), biên bản cấp phát/thu hồi và xác nhận của nhân viên, khấu hao, bảo trì — giai đoạn 2.
- Nhập Excel tài sản đầu kỳ (US-53, BR-44) — làm cùng phần 2 của dữ liệu đầu kỳ.
- Thu hồi tài sản trong checklist nghỉ việc (US-47) — task onboarding sau; task này chỉ công bố `AssetFacade` để dùng.
- Tạo tài sản từ dòng quyết toán tạm ứng — TASK-061 (task này chỉ có cột liên kết nguồn).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
**Backend — module mới `asset`** (`vn.hrmpig.asset`, `allowedDependencies = shared, audit, organization, identity, employee, document`):
1. Migration `V202612131500__asset_module.sql`: `ast_asset_type` (company, name, code_prefix, next_seq, active), `ast_asset` (type, code, name,
   serial, value bigint, purchase_date, supplier, status, holder_employee_id, location_unit_id, location_note, photo_attachment_id, note,
   source_ref, audit cols, version; unique `(company_id, upper(code))`), `ast_asset_event` (asset, action, holder/location, condition,
   event_date, actor_account_id, note) + trigger chặn UPDATE/DELETE. RLS `app_company_visible(group_id, company_id)` như `doc_file`.
   Migration thứ hai `V202612131510__iam_add_assets_permission.sql` cấp `ASSETS` cho vai trò mẫu ADMIN (mọi action) và HR (VIEW/CREATE/UPDATE/DELETE),
   theo mẫu `V202612112120__iam_add_request_types_permission.sql`; thêm `Feature.ASSETS` và vào `RoleTemplate.hr()`.
2. `AssetRules` (thuần, unit test): bảng chuyển trạng thái BR-31 — assign chỉ từ IN_STOCK; return GOOD→IN_STOCK / BROKEN / LOST;
   mark BROKEN|LOST từ IN_STOCK; repaired BROKEN→IN_STOCK; dispose từ IN_STOCK|BROKEN và không có người giữ.
3. `AssetCodeGenerator`: `select … for update` dòng loại, lấy `next_seq`, bỏ qua mã đã có (mã nhập tay), định dạng `PREFIX-%04d`.
4. `AssetService` / `AssetTypeService` / `AssetGuard` (`CallerAccess.can(company, ASSETS, action)`; company = công ty đang làm việc),
   `AssetController`, `AssetTypeController`. Mỗi thao tác giao/thu hồi/đổi trạng thái ghi `ast_asset_event` cùng transaction.
5. `AssetFacade` (public): `heldBy(employeeId)` cho checklist nghỉ việc (US-47), `linkSource(assetId, sourceRef)` cho TASK-061.
6. `document` công bố `AttachmentFacade` (store/read/delete) dùng lại `FileValidator`, `VirusScannerPort`, `FileStoragePort`;
   bảng `doc_attachment` (RLS) trong migration `V202612131505__document_attachments.sql`. Ảnh tài sản: JPG/PNG/WebP ≤ 5 MB.
7. `AssetDevSeed` (`DevSeedStep`, `@DevSeedOnly`): 4 loại (LT, MH, MI, BG), ~12 tài sản, vài cái đã giao.

**API (contract-first, `docs/api/openapi.yaml`, tag `assets`)** rồi `kit-run apigen`:
`GET|POST /asset-types`, `PUT /asset-types/{id}`; `GET /assets` (lọc typeId, status, unitId, holderEmployeeId, q, ids; phân trang),
`POST /assets`, `GET|PUT /assets/{id}`, `POST /assets/{id}/assignment`, `POST /assets/{id}/return`, `POST /assets/{id}/status`,
`GET /assets/{id}/events`, `PUT|GET /assets/{id}/photo`, `GET /assets/mine`.

**Frontend — `features/asset`:** `AssetListPage` (`/assets`: lọc, chọn nhiều, nút "In tem"), `AssetDetailPage` (`/assets/:id`: thông tin, ảnh,
giao/thu hồi/đổi trạng thái, lịch sử; 403 → "Không có quyền xem tài sản"), `AssetLabelsPage` (`/assets/labels?ids=`: lưới A4 3×8 bằng
`QRCode` có sẵn của antd 6 + CSS `@page`, không thêm thư viện), `MyAssetsPage` (`/my-assets`), modal loại tài sản và form tài sản.
`shared/paths.ts`, route + `handle.crumb`, `app/navigation.ts` (nhóm mới "Văn phòng" → Tài sản, quyền `ASSETS:VIEW`; nhóm Cá nhân → Tài sản của tôi),
i18n vi/en, toast qua `useNotify`, nút icon dùng `IconButton`.

### Alternatives considered
- Sinh QR/PDF tem ở server (thư viện ZXing + PDF): loại — thêm 2 phụ thuộc Java, khó chỉnh khổ tem; in HTML từ trình duyệt đủ cho decal A4 và `QRCode` của antd có sẵn.
- Lưu ảnh tài sản bằng `FileStoragePort` gọi thẳng từ `asset`: loại — vi phạm ranh giới module (port internal của `document`); ADR-0022 chọn `AttachmentFacade`.
- Mã tài sản bằng sequence Postgres riêng mỗi loại: loại — số sequence không quay lui được khi nhập tay; `next_seq` + khoá dòng đơn giản và kiểm thử được.

### Touches
- Mới: `backend/src/main/java/vn/hrmpig/asset/**`, `backend/src/test/java/vn/hrmpig/asset/**`, `frontend/src/features/asset/**`, 3 migration.
- Sửa: `identity/Feature.java`, `identity/internal/entity/RoleTemplate.java`; `document/` (+ `AttachmentFacade`, entity/repo `doc_attachment`, `package-info` không đổi phụ thuộc);
  `docs/api/openapi.yaml` + client sinh; `frontend/src/shared/paths.ts`, router, `app/navigation.ts`, i18n; `docs/modules/asset.md`.
- Ai phụ thuộc: TASK-061 (`AssetFacade.linkSource`, `AttachmentFacade`), onboarding US-47 (`heldBy`). Các vai trò đang có nhận quyền mới qua migration.

### Risks
- Migration cấp quyền chạy trên DB dev/staging đang có dữ liệu: `on conflict do nothing`, chỉ thêm dòng → an toàn; rollback = migration xoá dòng `ASSETS`.
- In tem phụ thuộc trình duyệt (lề mặc định): đặt `@page { size: A4; margin: … }` và hướng dẫn tắt header/footer khi in; kiểm tra bằng mắt trên Chrome.
- `navigation.ts`, `paths.ts`, `openapi.yaml` cũng bị TASK-021 sửa → conflict khi merge sau; chỉ thêm khối mới, rebase trước finish.

### Slices
1. `AttachmentFacade` + `doc_attachment` (test tích hợp ảnh). 2. Schema + quyền + loại tài sản + tạo/sửa/sinh mã (AC1, AC2, AC12).
3. Giao/thu hồi/trạng thái/lịch sử + `/assets/mine` (AC3, AC7–AC11). 4. Frontend danh sách, chi tiết, form, quyền (AC5, AC6).
5. Trang in tem (AC4) + dev seed + docs/modules/asset.md. Checkpoint sau mỗi lát.

## 4. Test plan
`docs/qa/TASK-060.md` (TC-01…TC-18): test tích hợp `AssetIntegrationTest`, unit `AssetRulesTest`, component `asset.test.tsx`, ArchitectureTest.

## 5. Implementation steps
1. OpenAPI + apigen. 2. Test đỏ theo TC. 3. Lát 1→5 ở §3 Slices, `kit-run check` + checkpoint mỗi lát. 4. `kit-run testcov`, review, verify, finish.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->

**Đã làm:**
- Backend module mới `asset` (Spring Modulith): bảng `ast_asset_type` / `ast_asset` / `ast_asset_event` (lịch sử chỉ thêm, trigger chặn sửa/xoá, RLS theo công ty), quyền `ASSETS:*`.
  - Mã tự sinh theo tiền tố loại (`LT-0001`, khoá hàng loại khi cấp số).
  - Giao / thu hồi / đặt tại đơn vị. Chuyển trạng thái viết dạng bảng `AssetRules`: thanh lý cần quyền DELETE và tài sản không còn người giữ.
  - Ảnh tài sản lưu qua `AttachmentFacade` mới của module `document` (bảng `doc_attachment`, quét virus).
  - API `GET /assets/mine` cho nhân viên. Seed dữ liệu dev trong `AssetDevSeed`.
- Frontend `features/asset`:
  - Danh sách có bộ lọc, chọn nhiều để in tem.
  - Trang in tem QR A4 (3×8 tem 70×37 mm, lấy dữ liệu theo lô 50 id vì giới hạn header 8 KB).
  - Trang chi tiết có lịch sử và ảnh. Mở link QR mà không có quyền thì hiện màn hình 403.
  - Trang "Tài sản của tôi" chỉ xem.
  - Thêm nhóm menu "Hành chính".
- Sửa sau review: ô tìm kiếm không escape ký tự `\` nên trả lỗi 500 (đã thêm TC-19); `SEQ` của `AssetIntegrationTest` trùng dải với `AttendancePunchIntegrationTest` (đã đổi sang `970_000_000_000L`).

**Kiểm chứng:**
- `kit-run lint`: checkstyle + PMD + eslint, sạch.
- `kit-run testcov`: backend 180 integration test (Failsafe) + JaCoCo xanh. Frontend 161/161 với c8 ≥ 70%: xanh khi chạy riêng; lượt chạy chung có vài test timeout do máy tải nặng, không liên quan module tài sản.
- `AssetIntegrationTest`: 16/16. `AssetRulesTest`: 8/8. `asset.test.tsx`: 5/5.

**Follow-up:** TASK-061 (tạm ứng mua sắm, tạo tài sản từ khoản mua qua `sourceRef`).

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | docs/modules/asset.md (mới), docs/modules/document.md (AttachmentFacade, doc_attachment), docs/modules/README.md |
| Data model (migrations → data-model doc) | docs/architecture/data-model.md (ast_asset_type/ast_asset/ast_asset_event, doc_attachment) |
| API contract | docs/api/openapi.yaml (tag asset, Feature ASSETS) + frontend/src/shared/api/schema.d.ts |
| Security / personal data | docs/security/THREAT-MODEL.md (tài sản, ảnh, tem QR) |
| Glossary (`docs/GLOSSARY.md`) | n/a — thuật ngữ tài sản / tem đã thêm ở TASK-059 |
| Architecture / module boundaries | n/a — ranh giới module asset/document đã ghi ở TASK-059 (modules.md, ADR-0022); ArchitectureTest/ModularityTest xanh |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | docs/ba/RTM.md (FR-47, FR-48, FR-68 → done) |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | .agent/memory/LESSONS.md |
| ADR | n/a — theo ADR-0022 (đã chấp nhận ở TASK-059) |

## Risks / rollback notes

## Progress log
- 2026-12-14 13:22 — checkpoint cp-6: test plan refs and result
- 2026-12-14 13:21 — Review: BLOCKER 0 · MAJOR 1 fixed (asset search did not escape backslash → 500; TC-19) · MINOR 0 — self-review against code-review checklist [code c5ea4a34f4ce]
- 2026-12-14 13:19 — checkpoint cp-5: escape backslash in asset search
- 2026-12-14 13:15 — checkpoint cp-4: fix asset test SEQ clash, merge develop
- 2026-12-14 13:01 — checkpoint cp-3: asset: PMD refactor, docs impact, RTM, ACs ticked
- 2026-12-13 23:20 — checkpoint cp-2: asset: frontend pages, label sheet, dev seed, module docs
- 2026-12-13 23:04 — checkpoint cp-1: backend asset module + AttachmentFacade, OpenAPI, tests xanh
- 2026-12-13 22:55 — Plan approved by Tùng Nguyễn
- 2026-12-13 22:46 — started in worktree ../HRM-TASK-060 on feature/TASK-060-tai-san-danh-muc-in-tem-qr-nguoi-giu-va (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-13 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
