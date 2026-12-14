---
id: TASK-040
title: Thư mục và phân quyền kho tài liệu công ty + Phiên bản và thùng rác tài liệu
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G7
change: 
depends_on: [TASK-038]
assignee:
branch: feature/TASK-040-thu-muc-va-phan-quyen-kho-tai-lieu-cong
worktree: ../HRM-TASK-040
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-12 19:54
started: 2026-12-12
done: 2026-12-13
---
# TASK-040 — Thư mục và phân quyền kho tài liệu công ty + Phiên bản và thùng rác tài liệu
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
Thư mục và phân quyền kho tài liệu công ty. Giai đoạn: M1 (docs/plan/ROADMAP.md).

Source: US-26 (Thư mục và phân quyền kho tài liệu công ty, `docs/ba/stories/US-26-thu-muc-va-phan-quyen-kho-tai-lieu-cong-ty.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-041 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Phiên bản và thùng rác tài liệu.
TASK-041 — Source: US-27 (Phiên bản và thùng rác tài liệu, `docs/ba/stories/US-27-phien-ban-va-thung-rac-tai-lieu.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — Người dùng đăng nhập theo công ty (`CallerAccess`). Quyền thư mục gồm 3 mức `VIEW < UPLOAD < MANAGE`, gán cho `ALL_COMPANY`, `ROLE` (vai trò công ty), hoặc `UNIT` (đơn vị và các đơn vị con theo `OrganizationFacade.unitAncestry`). Nếu khớp nhiều ACL lấy mức cao nhất (`MANAGE > UPLOAD > VIEW`). Thư mục con mặc định `inherit_parent = true` kế thừa ACL của cha gần nhất có ACL riêng; nếu `inherit_parent = false` chỉ dùng ACL riêng của chính nó. Người có `SYSTEM_ADMIN` hoặc `DOCUMENTS:UPDATE` + `DOCUMENTS:DELETE` ở công ty có quyền `MANAGE` mặc định trên thư mục công ty đó.
- [x] Data & validation — `doc_folder` (`company_id`, `parent_id`, `name` 1–120 ký tự, duy nhất không phân biệt hoa/thường trong cùng `company_id + parent_id`, `inherit_parent`); `doc_folder_acl` (`folder_id`, `target_type` `ALL_COMPANY|ROLE|UNIT`, `target_id` nullable khi `ALL_COMPANY`, `permission` `VIEW|UPLOAD|MANAGE`); `doc_library_document` (`company_id`, `folder_id`, `name`, `current_version`, `deleted_at`, `deleted_by`); `doc_library_version` (`document_id`, `version_number`, `storage_bucket`, `storage_key`, `original_name`, `content_type`, `size_bytes`, `uploaded_by`, `uploaded_at`). Tải lên vẫn áp dụng `FileValidator` (magic bytes, ≤ 20 MB) và `ClamAvScanner` (`BR-22`).
- [x] Edge cases — Tải lên trùng `name` (case-insensitive) trong cùng thư mục (chỉ xét tài liệu chưa vào thùng rác) tự tăng `current_version` và thêm `doc_library_version`; khôi phục phiên bản cũ `v1` tạo phiên bản mới (`v3`) dùng lại `storage_key` của `v1` để giữ nguyên lịch sử `v2`; không cho chuyển thư mục thành con của chính nó (`DOC_FOLDER_CYCLE`); không cho xoá thư mục khi còn thư mục con hoặc tài liệu chưa xoá (`DOC_FOLDER_NOT_EMPTY`).
- [x] Errors — 403 `DOC_FOLDER_FORBIDDEN` ("Không có quyền") khi truy cập thư mục/tài liệu/phiên bản/thùng rác không đủ quyền; 400 `DOC_UNSUPPORTED_TYPE` / `DOC_FILE_TOO_LARGE` / `DOC_FOLDER_CYCLE` / `DOC_FOLDER_NOT_EMPTY`; 409 `DOC_FOLDER_EXISTS`; 422 `DOC_VIRUS_DETECTED`; 503 `DOC_VIRUS_SCAN_UNAVAILABLE`; 404 khi không tồn tại hoặc khác công ty.
- [x] Numbers — Tối đa 20 MB/file (`20 * 1024 * 1024`); thời hạn thùng rác `30` ngày (`app.document.trash-retention-days: 30`); presigned URL 5 phút (fallback `/content` stream); phân trang danh sách tài liệu/thùng rác mặc định 20 bản ghi/trang.
- [x] State — Tài liệu ở trạng thái `ACTIVE` (`deleted_at IS NULL`) ↔ `TRASH` (`deleted_at IS NOT NULL`) khi xoá mềm/khôi phục trong 30 ngày; quá 30 ngày job hằng ngày (`DocumentTrashPurgeService`) hoặc xoá vĩnh viễn thủ công (`MANAGE`) sẽ xoá hẳn bản ghi và object S3 (chỉ xoá object S3 nếu không còn phiên bản nào khác tham chiếu cùng `storage_key`).
- [x] Integrations — Dùng lại `FileStoragePort` (Garage S3), `VirusScannerPort` (ClamAV), `FileValidator` từ `document`; thêm `IdentityFacade.callerRoleIds(accountId, companyId)` từ `identity`, `EmployeeScopeLookup.findUnitIdByAccount(companyId, accountId)` từ `employee`, và dùng `OrganizationFacade.unitAncestry`/`unitCompanyId` từ `organization`.
- [x] Scope — Không gồm chia sẻ link công khai ra ngoài công ty, bình luận/ký số trên tài liệu, hay chỉnh sửa trực tiếp file Office trên web.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Quy tắc phân quyền mặc định và đối tượng ACL của thư mục (BR-24, AC1–AC3)? | Hỗ trợ 3 đối tượng ACL (`ALL_COMPANY`, `ROLE`, `UNIT` kèm đơn vị con) với 3 mức `VIEW < UPLOAD < MANAGE`; thư mục mới mặc định chỉ người có `DOCUMENTS:UPDATE/DELETE` (HR/Admin) quản lý cho đến khi phân quyền, thư mục con mặc định kế thừa cha (`inherit_parent=true`). | Tùng Nguyễn / 2026-12-12 |
| 2 | Khi một người dùng khớp nhiều ACL trên cùng thư mục? | Lấy quyền cao nhất trong các ACL khớp với người dùng (`MANAGE > UPLOAD > VIEW`); thư mục đặt quyền riêng (`inherit_parent=false`) không gộp ACL của cha. | Tùng Nguyễn / 2026-12-12 |
| 3 | Xử lý khôi phục phiên bản cũ và Thùng rác 30 ngày (US-27, BR-24)? | Khôi phục phiên bản cũ tạo phiên bản mới (`v3` từ nội dung `v1`) để giữ nguyên lịch sử `v2`; Thùng rác giữ 30 ngày rồi job hằng ngày xoá hẳn cả DB & Garage S3. | Tùng Nguyễn / 2026-12-12 |
| 4 | Bố cục giao diện Kho tài liệu công ty (UI)? | Một trang chính `/documents/library` (Cây thư mục + Danh sách tài liệu + nút chuyển chế độ Thùng rác tại chỗ + modal Phân quyền & Lịch sử phiên bản). | Tùng Nguyễn / 2026-12-12 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given thư mục "Quy chế" đặt quyền Xem cho toàn công ty When nhân viên mở kho tài liệu Then thấy thư mục "Quy chế" và các tài liệu trong đó
- [x] AC2 — Given thư mục "Ban giám đốc" chỉ cấp quyền cho vai trò Lãnh đạo When nhân viên mở đường dẫn tài liệu trong thư mục đó Then hệ thống trả "Không có quyền" (negative)
- [x] AC3 — Given thư mục con không đặt quyền riêng When đổi quyền thư mục cha Then thư mục con áp dụng quyền mới
- [x] AC4 — Given thư mục có "Quy che luong.pdf" bản 1 When tôi tải lên file cùng tên Then tài liệu thành bản 2 và bản 1 vẫn xem được trong Lịch sử phiên bản
- [x] AC5 — Given tôi xoá tài liệu When trong vòng 30 ngày tôi mở Thùng rác và khôi phục Then tài liệu về lại thư mục cũ
- [x] AC6 — Given tôi tải file .exe When tải lên Then hệ thống từ chối vì sai định dạng (negative)

## Out of scope

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
Mở rộng module `document` (`vn.hrmpig.document`) theo kiến trúc hiện có (Spring Modulith + PostgreSQL RLS + Garage S3 + ClamAV):
1. **Lược đồ dữ liệu & RLS (`V202612121800__document_library.sql`)**: Tạo 4 bảng `doc_folder`, `doc_folder_acl`, `doc_library_document`, `doc_library_version` đều có `group_id`, `company_id` và chính sách RLS `app_company_visible`.
2. **Đánh giá quyền thư mục (`FolderAccessResolver`)**:
   - Người có `systemAdmin` hoặc giữ cả `DOCUMENTS:UPDATE` + `DOCUMENTS:DELETE` tại công ty có mức `MANAGE` trên toàn bộ thư mục của công ty.
   - Ngược lại, đi từ thư mục hiện tại lên cha gần nhất có `inherit_parent = false` (hoặc đến gốc nếu mọi cha đều `inherit_parent = true`), lấy tập ACL hiệu lực và chọn mức quyền cao nhất trong các ACL khớp (`ALL_COMPANY`, `ROLE` từ `IdentityFacade.callerRoleIds`, `UNIT` từ `EmployeeScopeLookup.findUnitIdByAccount` + `OrganizationFacade.unitAncestry`).
3. **Quản lý tài liệu, phiên bản & thùng rác (`LibraryDocumentService`, `DocumentTrashPurgeService`)**:
   - Tái sử dụng `FileValidator`, `ClamAvScanner`, `FileStoragePort` (luôn thực hiện quét virus và tải S3 **ngoài** DB transaction bằng `TransactionTemplate` như `EmployeeDocumentService`).
   - Upload trùng tên trong cùng thư mục (`deleted_at IS NULL`) tăng `current_version` và thêm dòng `doc_library_version`; khôi phục phiên bản cũ tạo bản mới (`v_next`) dùng lại `storage_key` của bản cũ; xoá tài liệu đặt `deleted_at = now()`, `deleted_by = caller.accountId()`.
   - Job hằng ngày `DocumentTrashPurgeService` xoá hẳn tài liệu quá `30` ngày và chỉ gọi `storage.delete(...)` với `storage_key` không còn phiên bản nào khác tham chiếu.
4. **API & Frontend**:
   - Cập nhật `docs/api/openapi.yaml` trước rồi sinh `frontend/src/shared/api/schema.d.ts` (`kit-run apigen`).
   - Thêm route `/documents/library` (`shared/paths.ts`, `router.tsx`, `navigation.ts`), xây dựng `DocumentLibraryPage` (cây thư mục bên trái, bảng tài liệu/tìm kiếm/chế độ Thùng rác bên phải, các modal Tạo/Sửa thư mục, Phân quyền thư mục, Tải lên, Lịch sử phiên bản).

### Alternatives considered
- **Tạo module mới `library` tách khỏi `document`**: Bị loại vì sẽ phải nhân đôi hoặc phá vỡ đóng gói nội bộ của `FileValidator`, `MagicBytesDetector`, `VirusScannerPort`, `FileStoragePort` và `DocumentProperties`; đặt chung trong `vn.hrmpig.document` giữ đúng ranh giới Spring Modulith (`docs/architecture/modules.md`).
- **Tạo bản sao object trên S3 khi khôi phục phiên bản cũ**: Không cần thiết vì các `storage_key` là bất biến (immutable UUID); dùng chung `storage_key` và chỉ xoá object S3 khi không còn `doc_library_version` nào tham chiếu giúp tiết kiệm dung lượng và tránh I/O thừa.

### Touches
- **DB**: `backend/src/main/resources/db/migration/V202612121800__document_library.sql`
- **Backend (`identity`, `employee`, `document`)**:
  - `IdentityFacade.java`, `IdentityFacadeImpl.java`, `RoleAssignmentRepository.java` (`callerRoleIds`)
  - `EmployeeScopeLookup.java`, `EmployeeScopeLookupImpl.java`, `EmployeeRepository.java` (`findUnitIdByAccount`)
  - `document/internal/entity/{DocumentFolder,DocumentFolderAcl,LibraryDocument,LibraryDocumentVersion}.java`
  - `document/internal/repository/{DocumentFolderRepository,DocumentFolderAclRepository,LibraryDocumentRepository,LibraryDocumentVersionRepository}.java`
  - `document/internal/service/{DocumentFolderService,FolderAccessResolver,LibraryDocumentService,DocumentTrashPurgeService,DocumentLibraryDevSeed}.java`
  - `document/internal/controller/{DocumentFolderController,LibraryDocumentController}.java`, `document/internal/dto/*`, `DocumentErrorCode.java`, `DocumentProperties.java`, `application.yml`
- **API & Docs**: `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts`, `docs/modules/document.md`, `docs/ba/RTM.md`, `docs/qa/TASK-040.md`
- **Frontend**: `shared/paths.ts`, `shared/i18n/{vi,en}.ts`, `app/{router,navigation}.ts`, `features/document/{api/useLibrary.ts,components/{FolderTree,FolderModal,FolderPermissionsModal,LibraryUploadModal,VersionHistoryModal}.tsx,pages/DocumentLibraryPage.tsx,__tests__/library.test.tsx}`

### Risks
- **Rò rỉ quyền ở thư mục con/tài liệu truy cập trực tiếp**: Kiểm tra `FolderAccessResolver` tại mọi endpoint (`/document-folders/{id}/...`, `/library-documents/{id}/...`) + RLS `app_company_visible` và test tích hợp riêng cho AC2, AC3.
- **Xoá nhầm file S3 đang được phiên bản khác dùng chung (sau khôi phục phiên bản cũ)**: Đếm tham chiếu `storage_key` trước khi gọi `storage.delete(...)` trong cả purge tự động lẫn xoá vĩnh viễn.
- **Giữ kết nối DB khi quét ClamAV / tải S3**: Bọc thao tác DB bằng `TransactionTemplate` sau khi `scan` và `put` hoàn tất, có bù trừ xoá file S3 nếu ghi DB thất bại.

### Slices
1. **Slice 1 — Migration, Facade/SPI & Folder ACL**: `V202612121800__document_library.sql`, mở rộng `IdentityFacade`/`EmployeeScopeLookup`, entity/repo, `FolderAccessResolver`, `DocumentFolderService` + `DocumentFolderController` + test tích hợp AC1–AC3.
2. **Slice 2 — Library Documents, Versioning & Trash**: `LibraryDocumentService`, `LibraryDocumentController`, `DocumentTrashPurgeService`, `DocumentLibraryDevSeed` + test tích hợp AC4–AC6 & purge 30 ngày.
3. **Slice 3 — OpenAPI & Frontend Library UI**: Cập nhật `docs/api/openapi.yaml`, `kit-run apigen`, route `/documents/library`, `DocumentLibraryPage` + modals + `library.test.tsx` + `layout.test.tsx`.
4. **Slice 4 — Docs, Review & Verify**: Cập nhật `docs/modules/document.md`, `docs/ba/RTM.md`, `docs/qa/TASK-040.md`, chạy `kit-ci api`, `kit-trace`, `kit-run testcov`, sharded code review.

## 4. Test plan
Xem [docs/qa/TASK-040.md](../../docs/qa/TASK-040.md) (`TC-01`..`TC-08` phủ `AC1`–`AC6`, cô lập công ty, job dọn thùng rác 30 ngày, và UI Kho tài liệu).

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Slice 1: Migration `V202612121800__document_library.sql`, `IdentityFacade`/`EmployeeScopeLookup`, `FolderAccessResolver`, `DocumentFolderService`, `FolderAclService`, `DocumentFolderController` + unit & integration tests (`kit/TASK-040/cp-1`).
2. Slice 2: `LibraryDocument`, `LibraryDocumentVersion`, `LibraryDocumentService`, `DocumentTrashService` (purge 30 ngày), `LibraryDocumentController` + integration tests (`kit/TASK-040/cp-2`).
3. Slice 3: `docs/api/openapi.yaml`, `schema.d.ts`, `DocumentLibraryPage` (`/library-documents`) + modals + `library.test.tsx` (`kit/TASK-040/cp-3`).
4. Slice 4: Cập nhật living docs (`docs/modules/document.md`, `docs/ba/RTM.md`, `docs/qa/TASK-040.md`), code review và verify toàn bộ.

## 7. Result
- **Backend**: Thêm 4 bảng có RLS (`doc_folder`, `doc_folder_acl`, `doc_library_document`, `doc_library_version`), `FolderAccessResolver` (kế thừa cha & lấy mức cao nhất giữa `ALL_COMPANY`, `ROLE`, `UNIT`), `DocumentFolderService`/`FolderAclService`, `LibraryDocumentService` (upload trùng tên tăng phiên bản, khôi phục bản cũ tạo bản mới, quét ClamAV & S3 ngoài DB transaction), và `DocumentTrashService` (xoá mềm 30 ngày, khôi phục, job hằng ngày xoá vĩnh viễn & dọn S3 an toàn theo số tham chiếu).
- **API & Frontend**: Bổ sung endpoint `/api/v1/document-folders*` và `/api/v1/library-documents*` vào `docs/api/openapi.yaml`, sinh `schema.d.ts`, thêm trang `/library-documents` (`DocumentLibraryPage`, `FolderModal`, `FolderPermissionsModal`, `VersionHistoryModal`) cùng bộ test `library.test.tsx`.
- **Living docs**: Cập nhật `docs/modules/document.md`, `docs/ba/RTM.md`, `docs/qa/TASK-040.md`.

## Risks / rollback notes

## Progress log
- 2026-12-12 21:20 — checkpoint cp-8: Increase Postgres max_connections and cap Hikari test pool size
- 2026-12-12 21:06 — checkpoint cp-7: Record cmd_coverage lesson in LESSONS.md
- 2026-12-12 20:35 — finished, PR to develop
- 2026-12-12 20:32 — checkpoint cp-6: Record code review in TASK-040
- 2026-12-12 20:32 — Review: BLOCKER 0 · MAJOR 4 fixed (root move DOCUMENTS:CREATE guard, batch latest-version lookup, VersionHistoryModal download error handling, library.test.tsx coverage) · MINOR 4 fixed — by TASK-040 Code Reviewer [code e571d047c7ed]
- 2026-12-12 20:31 — checkpoint cp-5: Fix sharded code review findings
- 2026-12-12 20:26 — checkpoint cp-4: Slice 4: living docs and QA plan status
- 2026-12-12 20:24 — checkpoint cp-3: Slice 3: OpenAPI and company document library UI
- 2026-12-12 20:08 — checkpoint cp-2: Slice 2: library documents, versioning, and 30-day trash
- 2026-12-12 20:01 — checkpoint cp-1: Slice 1: company document folder tree and ACL inheritance
- 2026-12-12 19:54 — Plan approved by Tùng Nguyễn
- 2026-12-12 19:45 — started in worktree ../HRM-TASK-040 on feature/TASK-040-thu-muc-va-phan-quyen-kho-tai-lieu-cong (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
