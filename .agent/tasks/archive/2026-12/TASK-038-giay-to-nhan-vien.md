---
id: TASK-038
title: Tải và quản lý giấy tờ nhân viên (MinIO + ClamAV) + Nhắc giấy tờ sắp hết hạn
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G7
change: 
depends_on: [TASK-011, TASK-017]
assignee:
branch: feature/TASK-038-tai-va-quan-ly-giay-to-nhan-vien-minio-c
worktree: ../HRM-TASK-038
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-12 18:21
started: 2026-12-12
done: 2026-12-13
---
# TASK-038 — Tải và quản lý giấy tờ nhân viên (MinIO + ClamAV) + Nhắc giấy tờ sắp hết hạn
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
Tải và quản lý giấy tờ nhân viên (MinIO + ClamAV). Giai đoạn: M1 (docs/plan/ROADMAP.md). Ghi chú: Link ký hạn 5 phút (ADR-0006), ClamAV (ADR-0014).

Source: US-24 (Tải và quản lý giấy tờ của nhân viên, `docs/ba/stories/US-24-tai-va-quan-ly-giay-to-cua-nhan-vien.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).

Gộp TASK-039 vào task này (2026-12-09, người dùng yêu cầu task lớn gấp đôi, ngân sách M = 1000 dòng): Nhắc giấy tờ sắp hết hạn.
TASK-039 — Source: US-25 (Nhắc giấy tờ sắp hết hạn, `docs/ba/stories/US-25-nhac-giay-to-sap-het-han.md`); docs/plan/ROADMAP.md (TASK-008, 2026-12-09).


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — HR/Quản trị (`DOCUMENTS:VIEW/CREATE/UPDATE/DELETE`) thao tác trên giấy tờ nhân viên trong `DataScope`; loại nhạy cảm (`sensitive = true`) yêu cầu thêm `SENSITIVE:VIEW`; mỗi lần xem/tải/tải lên/xoá ghi nhật ký qua `AuditFacade` (BR-20, BR-23).
- [x] Data & validation — `doc_type` (mã, tên, `sensitive`, `requiresExpiry`, `active`, theo `companyId`), `doc_file` (`companyId`, `employeeId`, `docTypeId`, `storageKey` UUID, `originalName`, `mimeType`, `sizeBytes`, `issuedDate`, `expiresAt`, `note`, `uploadedBy`, `uploadedAt`, `expiringNotifiedAt`); tối đa 20 MB (`20 * 1024 * 1024`), kiểm tra magic bytes (PDF, JPG, PNG, DOC, DOCX, XLS, XLSX).
- [x] Edge cases — file rỗng (0 byte), file > 20 MB, giả đuôi (vd. `.exe` đổi thành `.pdf`), nhiễm virus (ClamAV `FOUND`), file không có `expiresAt` (không nhắc), quét lại nhiều lần trong ngày không gửi trùng thông báo.
- [x] Errors — RFC 9457 ProblemDetail: `DOC_FILE_TOO_LARGE` (400), `DOC_UNSUPPORTED_TYPE` (400), `DOC_VIRUS_DETECTED` (422), `DOC_VIRUS_SCAN_UNAVAILABLE` (503, fail-closed), `DOC_SENSITIVE_FORBIDDEN` (403), `DOC_NOT_FOUND` (404), `DOC_TYPE_IN_USE` (409).
- [x] Numbers — max file 20 MB; multipart limit 25 MB; presigned URL TTL 5 phút (300s, ADR-0006); lọc sắp hết hạn 30/60/90 ngày (mặc định 30 ngày); phân trang 20–100 dòng.
- [x] State — `doc_type`: `active` ↔ `inactive`; `doc_file`: tải lên (sau quét ClamAV sạch) → lưu kho + metadata; xoá mềm/xoá cứng kèm xoá object S3 hoặc dọn nền; trạng thái hiển thị: `NORMAL` | `EXPIRING_SOON` (≤ 30 ngày) | `EXPIRED` (< hôm nay).
- [x] Integrations — Garage S3 (`software.amazon.awssdk:s3` + `S3Presigner`, ADR-0018), ClamAV (`clamd` TCP `INSTREAM` port 3310, ADR-0014), `EmployeeFacade` (kiểm phạm vi nhân viên), `AuditFacade` (BR-20), `JavaMailSender` + Spring Modulith event `DocumentExpiring` (BR-19).
- [x] Scope — Kho tài liệu chung công ty, phiên bản nhiều bản ghi của cùng tài liệu, thùng rác (US-26, US-27) và bảng `ntf_notification` trong ứng dụng (TASK-030) nằm ngoài scope task này.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Quyền xem/tải lên/xoá giấy tờ nhân viên (AC1, AC3) | Dùng `DOCUMENTS:VIEW/CREATE/DELETE` theo phạm vi hồ sơ + `SENSITIVE:VIEW` cho loại nhạy cảm | Tùng Nguyễn / 2026-12-12 |
| 2 | Nhắc HR khi giấy tờ sắp hết hạn (AC4) khi chưa có `notification` (TASK-030) | Phát sự kiện `DocumentExpiring` + gửi email nhắc HR công ty + trang Giấy tờ sắp hết hạn (30/60/90 ngày) | Tùng Nguyễn / 2026-12-12 |
| 3 | Cách trình duyệt xem trước PDF/ảnh và tải file từ Garage | Trả presigned URL 5 phút qua `S3_PUBLIC_ENDPOINT`, fallback proxy `/api/v1/documents/{id}/content` nếu chưa cấu hình | Tùng Nguyễn / 2026-12-12 |
| 4 | Danh mục loại giấy tờ theo công ty (BR-22) | Tạo sẵn danh mục mặc định cho mỗi công ty + API/UI cho HR thêm, sửa, ẩn loại giấy tờ | Tùng Nguyễn / 2026-12-12 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tôi là HR có quyền với hồ sơ X When tôi tải file PDF 3 MB loại "Bằng cấp" Then file hiện trong tab Giấy tờ của X, xem trước được trên web
- [x] AC2 — Given tôi chọn file 25 MB When tôi tải lên Then hệ thống báo vượt 20 MB và không lưu (negative)
- [x] AC3 — Given loại "CCCD scan" đánh dấu nhạy cảm và tôi là Quản lý không có quyền xem dữ liệu nhạy cảm When tôi mở tab Giấy tờ của nhân viên đơn vị mình Then không xem/tải được file CCCD (negative)
- [x] AC4 — Given chứng chỉ của X hết hạn 30/06 When tới ngày 31/05 Then giấy tờ có nhãn "Sắp hết hạn" và HR công ty nhận thông báo
- [x] AC5 — Given giấy tờ không có ngày hết hạn When hệ thống quét hằng ngày Then không có nhắc nào (negative)

## Out of scope
- Kho tài liệu chung công ty, thư mục lồng nhau, quản lý nhiều phiên bản (`doc_folder`, `doc_document`, `doc_version`) và thùng rác (US-26, US-27).
- Bảng thông báo trong ứng dụng `ntf_notification` (TASK-030 — sẽ lắng nghe sự kiện `DocumentExpiring` ở task đó).

## 3. Solution
### Approach
1. **Database (`V202612121400__document_module.sql`)**: Tạo bảng `doc_type` (danh mục loại giấy tờ theo công ty, `sensitive`, `requires_expiry`, `active`, unique `(company_id, code)`) và `doc_file` (metadata file gắn `employee_id`, `doc_type_id`, `storage_bucket`, `storage_key` UUID, `original_name`, `content_type`, `size_bytes`, `issued_date`, `expires_at`, `note`, `uploaded_by`, `uploaded_at`, `expiry_notified_at`) kèm RLS `app_company_visible` và index cho truy vấn theo nhân viên & ngày hết hạn.
2. **Backend module `document` (`vn.hrmpig.document`)**:
   - Public API: `DocumentFacade`, `DocumentExpiring` (domain event cho `notification`), `package-info.java`.
   - Storage & Virus scan ports (`FileStoragePort`, `VirusScannerPort`): triển khai `GarageS3Storage` (`software.amazon.awssdk:s3` + `S3Presigner`, bucket `employee-docs`, presigned URL 5 phút khi có `S3_PUBLIC_ENDPOINT`, fallback stream qua `/api/v1/documents/{id}/content`) và `ClamAvScanner` (giao thức `INSTREAM` tới `clamd:3310`, fail-closed).
   - `FileValidator`: kiểm tra kích thước (`1..20 MB`), tên file an toàn và magic bytes (PDF, JPG, PNG, DOC, DOCX, XLS, XLSX).
   - `DocumentTypeService`: seed danh mục mặc định khi công ty chưa có (`CCCD_SCAN` nhạy cảm, `DEGREE`, `CERTIFICATE`, `CONTRACT_SCAN` nhạy cảm, `DECISION`, `HEALTH_CERT`), CRUD/ẩn loại giấy tờ (`DOCUMENTS:UPDATE`).
   - `EmployeeDocumentService`: kiểm tra quyền theo phạm vi hồ sơ (`EmployeeFacade.profile` + `CallerAccess`), kiểm `SENSITIVE:VIEW` cho loại nhạy cảm, tải lên (quét virus → lưu Garage → lưu DB → audit), xem/tải (presigned URL hoặc `/content` → audit), xoá (xoá DB + object S3 → audit).
   - `DocumentExpiryService`: quét hằng ngày (`@Scheduled`), tìm giấy tờ có `expires_at` trong vòng 30 ngày chưa nhắc (`expiry_notified_at IS NULL` hoặc quá 30 ngày), phát `DocumentExpiring` + gửi email tới HR công ty qua `JavaMailSender`, và API truy vấn danh sách sắp hết hạn (30/60/90 ngày).
   - `DocumentDevSeed`: `@DevSeedOnly` seed loại giấy tờ & giấy tờ mẫu (có bản ghi sắp hết hạn và bản ghi nhạy cảm).
3. **API & Frontend (`docs/api/openapi.yaml`, `features/document`)**:
   - Khai báo endpoints `/api/v1/document-types`, `/api/v1/employees/{employeeId}/documents`, `/api/v1/documents/{id}/download-url`, `/api/v1/documents/{id}/content`, `/api/v1/documents/{id}`, `/api/v1/documents/expiring` trong `openapi.yaml` và sinh `schema.d.ts`.
   - Tab **Giấy tờ** trong trang hồ sơ nhân viên (`EmployeePage`), kéo-thả/chọn file tải lên, xem trước PDF/ảnh trong modal/tab, tải về loại khác, badge "Sắp hết hạn" / "Đã hết hạn", ẩn/chặn loại nhạy cảm khi thiếu `SENSITIVE:VIEW`.
   - Trang **Giấy tờ sắp hết hạn** (`/documents/expiring`, lọc 30/60/90 ngày) và quản lý **Loại giấy tờ** trên menu.

### Alternatives considered
- **Dùng `EMPLOYEES:VIEW/UPDATE` thay cho `DOCUMENTS:*`**: Bị loại vì `Feature.DOCUMENTS` và `RoleTemplate` đã tách riêng quyền tài liệu; tách `DOCUMENTS:*` khớp mô hình RBAC hiện có.
- **Lưu file trên local disk**: Bị loại vì ADR-0006 & ADR-0018 bắt buộc dùng Garage S3 + ClamAV để tách lưu trữ khỏi app server và có presigned URL.

### Touches
- `compose.yaml`, `.env.example`, `deploy/garage/init-garage.sh` (hoặc script khởi tạo bucket/key dev)
- `backend/pom.xml`, `backend/src/main/resources/application.yml`
- `backend/src/main/resources/db/migration/V202612121400__document_module.sql`
- `backend/src/main/java/vn/hrmpig/document/**` (module mới)
- `.agent/rules/project/modules.md`, `docs/architecture/data-model.md`, `docs/modules/document.md`, `docs/ba/RTM.md`, `docs/api/openapi.yaml`
- `frontend/src/shared/api/schema.d.ts`, `frontend/src/shared/{paths,i18n/*}.ts`, `frontend/src/app/{router,navigation}.ts`, `frontend/src/features/document/**`, `frontend/src/features/employee/pages/EmployeePage.tsx`

### Risks
- **ClamAV/Garage không chạy trong unit test hoặc CI**: dùng `VirusScannerPort` và `FileStoragePort` với fake/stub cho integration test nhanh và có unit test riêng cho `ClamAvScanner` (mock socket `INSTREAM`) & `FileValidator` (magic bytes, EICAR).
- **File > 20 MB bị Spring multipart chặn trước controller**: cấu hình `spring.servlet.multipart.max-file-size=25MB` và xử lý `MaxUploadSizeExceededException` trả RFC 9457 `400`/`413`.
- **Phụ thuộc vòng Spring Modulith giữa `document` và `employee`**: `document` phụ thuộc `employee` (`EmployeeFacade`); giữ `employee` không phụ thuộc `document` trên backend (cập nhật `modules.md`), còn frontend `features/employee` chỉ import từ `features/document/index.ts`.

### Slices
1. **Slice 1 — Hạ tầng & DB + Cốt lõi module `document`**: `V202612121400__document_module.sql`, `pom.xml` (AWS S3 SDK), `application.yml`, `FileValidator`, `ClamAvScanner`, `GarageS3Storage`, `DocumentTypeService`, `DocumentExpiring`, `ModularityTest` + unit tests (`FileValidatorTest`, `ClamAvScannerTest`).
2. **Slice 2 — API tài liệu nhân viên, phân quyền nhạy cảm & nhắc hết hạn**: `EmployeeDocumentService`, `DocumentExpiryService`, `DocumentController`, `DocumentDevSeed`, `DocumentIntegrationTest` (AC1–AC5, audit log, ClamAV reject, magic bytes).
3. **Slice 3 — OpenAPI & Client Types**: cập nhật `docs/api/openapi.yaml`, chạy `kit-ci api` & `kit-run apigen`.
4. **Slice 4 — Frontend `features/document` & Tab Giấy tờ**: `EmployeeDocumentsTab` gắn vào `EmployeePage`, xem trước PDF/ảnh, trang `ExpiringDocumentsPage` (30/60/90 ngày), modal cấu hình `DocumentTypesModal`, Vitest tests.
5. **Slice 5 — Living Docs & Verification**: `docs/modules/document.md`, `data-model.md`, `RTM.md`, `docs/qa/TASK-038.md`, `compose`/`.env.example`, code review & verify.

## 4. Test plan
Xem chi tiết tại `docs/qa/TASK-038.md` (TC-01 đến TC-10). Viết test trước khi implement từng slice.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Slice 1 (`kit/TASK-038/cp-1`): DB migration `V202612121400__document_module.sql`, `FileValidator`, `ClamAvScanner`, `GarageS3Storage`, `DocumentTypeService`, `EmployeeScopeLookupImpl`.
2. Slice 2 (`kit/TASK-038/cp-2`): `EmployeeDocumentService`, `DocumentExpiryService`, `DocumentDevSeed`, `DocumentController`, `DocumentIntegrationTest`.
3. Slice 3 (`kit/TASK-038/cp-3`): cập nhật `docs/api/openapi.yaml`, sinh `schema.d.ts`, `kit-ci api`.
4. Slice 4 (`kit/TASK-038/cp-4`): frontend `features/document`, tab Giấy tờ trong `EmployeePage`, `ExpiringDocumentsPage`, `DocumentTypesModal`, `document.test.tsx`.
5. Slice 5: tài liệu `docs/modules/document.md`, `RTM.md`, `docs/qa/TASK-038.md`, `.env.example`, `deploy/garage/init-garage.sh`.

## 7. Result
- **Đã triển khai**:
  - Module mới `document` (`vn.hrmpig.document`) với bảng `doc_type`, `doc_file` (RLS `app_company_visible`), lưu trữ S3 Garage (`software.amazon.awssdk:s3`), quét mã độc ClamAV (`zINSTREAM`, fail-closed), kiểm tra magic bytes + giới hạn 20 MB, phân quyền `DOCUMENTS:*` + `SENSITIVE:VIEW`, ghi nhật ký `AuditFacade`, và quét nhắc hết hạn hằng ngày (`DocumentExpiring` + email HR).
  - Giao diện tab **Giấy tờ** trên hồ sơ nhân viên (`EmployeePage`), xem trước PDF/ảnh, trang **Giấy tờ sắp hết hạn** (30/60/90 ngày) và modal **Loại giấy tờ**.
- **Kiểm thử**: `FileValidatorTest` (5/5), `ClamAvScannerTest` (3/3), `DocumentIntegrationTest` (4/4), `ModularityTest` (1/1), `ArchitectureTest` (9/9), `DevSeedIntegrationTest` (8/8), frontend Vitest `document.test.tsx` + toàn bộ 24 files (146/146 tests), `kit-ci api` (0 warnings), `kit-ops-lint`.
- **Tài liệu đã cập nhật**: `docs/modules/document.md`, `docs/modules/README.md`, `docs/ba/RTM.md`, `docs/qa/TASK-038.md`, `docs/api/openapi.yaml`, `.agent/rules/project/modules.md`.

## Risks / rollback notes

## Progress log
- 2026-12-12 19:29 — finished, PR to develop
- 2026-12-12 19:26 — checkpoint cp-10: Record review for DocumentIntegrationTest SEQ fix
- 2026-12-12 19:26 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — verified 1-line SEQ seed update (900_000_000_000L) in DocumentIntegrationTest.java and full kit-run testcov pass [code 1ca768366e02]
- 2026-12-12 19:25 — checkpoint cp-9: Avoid nationalId SEQ collision in DocumentIntegrationTest
- 2026-12-12 19:04 — finished, PR to develop
- 2026-12-12 19:01 — checkpoint cp-8: Fix QA test plan paths in docs/qa/TASK-038.md
- 2026-12-12 19:00 — checkpoint cp-7: Record code review in TASK-038
- 2026-12-12 19:00 — Review: BLOCKER 0 · MAJOR 9 fixed (tx I/O isolation, cross-company/unit-scope tests, batch expiring lookup, useConfirm, mutateAsync catch, form reset on success, ExpiringDocumentsPage sensitive mask, inactive label, frontend test coverage) · MINOR 7 fixed — by sharded code-reviewer [code 1ffd1e4aa153]
- 2026-12-12 18:59 — checkpoint cp-6: Fix sharded code review findings
- 2026-12-12 18:44 — checkpoint cp-5: Slice 5: living docs, QA test plan, RTM, and Garage bootstrap script
- 2026-12-12 18:43 — checkpoint cp-4: Slice 4: frontend document feature, EmployeePage tab, ExpiringDocumentsPage, DocumentTypesModal
- 2026-12-12 18:34 — checkpoint cp-3: Slice 3: OpenAPI 3.1 contract and generated client types for document
- 2026-12-12 18:33 — checkpoint cp-2: Slice 2: employee documents API, sensitive hiding, audit log, daily expiry scan
- 2026-12-12 18:25 — checkpoint cp-1: Slice 1: document module core, Flyway schema, FileValidator, ClamAvScanner, GarageS3Storage
- 2026-12-12 18:21 — Plan approved by Tùng Nguyễn
- 2026-12-12 17:07 — started in worktree ../HRM-TASK-038 on feature/TASK-038-tai-va-quan-ly-giay-to-nhan-vien-minio-c (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
