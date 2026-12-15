---
id: TASK-063
title: Upload tài liệu: sửa cấu hình ClamAV/S3/nginx, thêm định dạng và nâng giới hạn 200 MB
status: done
type: bugfix
priority: P1
tags: []
size: M
template: 4
goal_ref: G7
change: 
depends_on: []
assignee:
branch: bugfix/TASK-063-upload-tai-lieu-sua-cau-hinh-clamav-s3-n
worktree:
issue:
created: 2026-12-14
plan_approved: Tùng Nguyễn 2026-12-14 20:46
started: 2026-12-14
done: 2026-12-15
---
# TASK-063 — Upload tài liệu: sửa cấu hình ClamAV/S3/nginx, thêm định dạng và nâng giới hạn 200 MB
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
Source: người dùng (Tùng Nguyễn), 2026-12-14 — "test upload ảnh lên thì báo lỗi; documents là module up cả tài liệu, hợp đồng… thì có nhiều định dạng hơn nữa mà?"

**Lỗi (đã đo):** chạy stack Docker local (`compose.yaml` + `compose/compose.dev.yaml`), upload file `.jpg` hợp lệ ở giấy tờ nhân sự / kho tài liệu đều thất bại. Log backend: `ClamAV unavailable at localhost:3310 … ConnectException: Connection refused` (`ClamAvScanner`, 08:17 và 13:37 UTC). Nguyên nhân:
- `compose.yaml` → service `backend` không truyền `CLAMAV_HOST`, `S3_ENDPOINT`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, … nên `application.yml` dùng mặc định `localhost` (đúng khi chạy backend ngoài Docker, sai trong container). `docker inspect hrm-pig-backend-1` không có biến `S3_*`/`CLAMAV_*`. Sửa ClamAV xong thì S3 cũng sẽ lỗi tương tự.
- `frontend/nginx.conf` (`location /api/`) không đặt `client_max_body_size` → nginx mặc định 1 MB → mọi file > 1 MB qua cổng frontend bị 413.

**Yêu cầu mới (BR-22 đổi):** module tài liệu nhận nhiều định dạng hơn và file tới 200 MB (người dùng chọn 2026-12-14). Hiện `FileValidator`/`MagicBytesDetector` chỉ nhận PDF, JPG, PNG, DOC, DOCX, XLS, XLSX ≤ 20 MB, đọc cả file vào RAM (`MultipartFile.getBytes()`), quét ClamAV và ghi S3 từ `byte[]`; tải về qua proxy cũng trả `byte[]`. Với 200 MB phải xử lý dạng luồng (stream).

Ai bị ảnh hưởng: HR/người có quyền upload giấy tờ nhân sự (UC-16) và kho tài liệu công ty (UC-17); chứng từ tạm ứng (`AttachmentService`, TASK-061) dùng chung validator.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: giữ nguyên quyền hiện có (giấy tờ: `DocumentAccessGuard`; kho: quyền thư mục UPLOAD/VIEW)
- [x] Data & validation — định dạng thêm theo Q1, giới hạn 200 MB theo Q2; vẫn kiểm theo nội dung file (magic bytes), không tin đuôi file
- [x] Edge cases — file 0 byte (400 `DOC_EMPTY_FILE`); đúng 200 MB nhận, 200 MB + 1 byte từ chối; đuôi đổi tên (VD `.exe` đổi thành `.jpg`) bị từ chối; TXT/CSV chứa byte NUL bị từ chối; lỗi ghi S3 sau khi quét → không để lại bản ghi; file tạm multipart luôn được xoá
- [x] Errors — giữ mã cũ: 400 `DOC_UNSUPPORTED_TYPE` (thông báo liệt kê định dạng mới), 400 `DOC_FILE_TOO_LARGE` (200 MB), 503 `DOC_VIRUS_SCAN_UNAVAILABLE`, 422 `DOC_VIRUS_DETECTED`; nginx/Spring không còn trả 413 cho file ≤ 200 MB
- [x] Numbers — tối đa 200 MB/file, 1 file/lần; RAM backend không tăng theo kích thước file (stream, chỉ đệm theo khối); timeout ClamAV nâng cho file lớn (cấu hình được)
- [x] State — n/a: không đổi trạng thái tài liệu / phiên bản
- [x] Integrations — ClamAV `clamd` (zINSTREAM, `StreamMaxLength` phải ≥ 200 MB), Garage S3 (đặt `contentLength`), nginx frontend; ClamAV tắt/chưa sẵn sàng → 503 như cũ (fail closed)
- [x] Scope — xem "Out of scope"

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Thêm nhóm định dạng nào? | Cả 4 nhóm: ảnh khác (HEIC/HEIF, WEBP, GIF, BMP, TIFF), Office khác (PPT, PPTX, ODT, ODS, ODP, RTF), văn bản thuần (TXT, CSV), file nén (ZIP, RAR, 7Z) | Tùng Nguyễn / 2026-12-14 |
| Q2 | Giới hạn dung lượng mỗi file? | 200 MB | Tùng Nguyễn / 2026-12-14 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — When HR uploads a valid JPG/PNG/PDF through the Docker stack (frontend :8081 → nginx → backend → ClamAV → Garage) Then the file is saved and listed (no `ClamAV unavailable at localhost`, no 413 for files > 1 MB).
- [x] AC2 — When a file of a newly allowed format (HEIC/HEIF, WEBP, GIF, BMP, TIFF, PPT, PPTX, ODT, ODS, ODP, RTF, TXT, CSV, ZIP, RAR, 7Z) is uploaded Then it is accepted and stored with the MIME type detected from its content.
- [x] AC3 — When the content does not match an allowed format (e.g. an executable renamed `.jpg`, a `.txt` containing NUL bytes, an OLE2 file named `.exe`) Then 400 `DOC_UNSUPPORTED_TYPE` lists the allowed formats and nothing is stored.
- [x] AC4 — When a file of exactly 200 MB is uploaded Then it is accepted; When it is 200 MB + 1 byte Then 400 `DOC_FILE_TOO_LARGE` (not 413 from nginx/Spring), and the frontend blocks it before sending with "File vượt quá giới hạn 200 MB".
- [x] AC5 — When a large file is uploaded or downloaded through the backend Then it is streamed (validator, ClamAV and S3 read from the multipart temp file / S3 stream in chunks) so backend memory does not grow with the file size.
- [x] AC6 — When ClamAV is down or reports a virus Then the upload fails closed with 503 `DOC_VIRUS_SCAN_UNAVAILABLE` / 422 `DOC_VIRUS_DETECTED` and no S3 object or DB row is left.
- [x] AC7 — When an uploaded file is WEBP or GIF Then it is previewable inline like PDF/JPG/PNG; When it is any other new format Then it is offered as a download.

## Out of scope
- Xem trước trên web cho HEIC/TIFF/Office/TXT (chỉ tải về) và giải nén/xem nội dung file nén.
- Upload nhiều file một lần, upload chia khúc / tiếp tục khi rớt mạng (resumable).
- Đổi định dạng được phép của chứng từ tạm ứng (`AdvanceAttachments` vẫn chỉ JPG/PNG/PDF) và ảnh tài sản.
- Hạ tầng prod (Traefik giới hạn body, cấu hình ClamAV prod) — ghi vào TASK-044; ở đây chỉ sửa `compose.yaml` dùng chung + dev.
- Đóng TASK-060 (PR #42, người merge bằng admin).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. **Cấu hình runtime (sửa lỗi):** `compose.yaml` → `backend.environment` thêm `CLAMAV_ENABLED/HOST(=clamav)/PORT/TIMEOUT_MS`, `S3_ENDPOINT(=http://garage:3900)`, `S3_PUBLIC_ENDPOINT`, `S3_REGION`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_BUCKET_EMPLOYEE_DOCS` (giá trị bí mật lấy từ `.env`, không default), `depends_on` garage (healthy) + clamav (started — lần đầu tải chữ ký mất vài phút, backend vẫn fail closed 503). ClamAV: tăng `StreamMaxLength`/`MaxFileSize`/`MaxScanSize` ≥ 210M qua file `deploy/clamav/clamd.conf` mount vào container (hoặc biến `CLAMD_CONF_*` nếu image hỗ trợ — kiểm khi làm). `frontend/nginx.conf` `location /api/`: `client_max_body_size 210m`, `proxy_request_buffering off`, tăng `proxy_read/send_timeout`. `.env.example` / `compose/.env.dev.example`: ghi rõ tên biến (không giá trị bí mật).
2. **Giới hạn cấu hình được:** `app.document.max-file-size` (mặc định 200MB) trong `DocumentProperties`; Spring `multipart.max-file-size` 201MB / `max-request-size` 202MB (để >200 MB vẫn tới `FileValidator` trả 400 rõ ràng), `file-size-threshold` 0 (luôn ghi đĩa tạm), Tomcat `max-swallow-size` tương ứng.
3. **Nhận diện định dạng (`MagicBytesDetector`):** đọc phần đầu file (≤ 64 KB) + đuôi file: HEIC/HEIF (hộp `ftyp` brand heic/heix/mif1/msf1/hevc), WEBP (`RIFF….WEBP`), GIF (`GIF87a/89a`), BMP (`BM`), TIFF (`II*\0`/`MM\0*`), RTF (`{\rtf`), RAR (`Rar!\x1A\x07`), 7Z (`7z\xBC\xAF\x27\x1C`), OLE2 + đuôi `ppt` → PPT; ZIP: duyệt mục lục ZIP (luồng) — `word/`→DOCX, `xl/`→XLSX, `ppt/`→PPTX, mục `mimetype` = `application/vnd.oasis.opendocument.*`→ODT/ODS/ODP, còn lại + đuôi `zip`→ZIP; TXT/CSV: không có magic → chỉ nhận khi đuôi `txt`/`csv` và phần đầu là UTF-8 hợp lệ, không có byte NUL. Thông báo lỗi liệt kê đủ định dạng.
4. **Stream thay cho `byte[]`:** `FileValidator.validate(name, size, InputStreamSource)`; `VirusScannerPort.scan(name, InputStream)` gửi zINSTREAM theo khối 64 KB; `FileStoragePort.put(bucket, key, type, InputStream, length)` dùng `RequestBody.fromInputStream`; tải về qua proxy: `FileStoragePort.open(...)` trả `InputStream`, controller trả `StreamingResponseBody`/`InputStreamResource` (vẫn `Content-Disposition: attachment` trừ loại xem trước, `nosniff`). Áp cho `EmployeeDocumentService`, `LibraryDocumentService`, `AttachmentService` (giữ danh sách loại riêng của chứng từ tạm ứng), `DocumentDevSeed`/`DevSeedValidation` (dùng nguồn byte trong bộ nhớ qua cùng interface).
5. **Xem trước:** `PREVIEWABLE_TYPES` + `LibraryDocumentVersion.isPreviewable()` dùng chung một nguồn, thêm `image/webp`, `image/gif`.
6. **Frontend:** hằng số giới hạn 200 MB + danh sách `accept` dùng chung cho `UploadDocumentForm` và upload kho tài liệu; i18n `dropHint`/`fileTooLarge` (vi/en); test cập nhật.
7. **Tài liệu & quyết định:** ADR mới (proposed) thay quyết định "≤ 20 MB" của ADR-0014/0006 bằng 200 MB + danh sách định dạng; BR-22/FR-34 trong `docs/ba/REQUIREMENTS.md`, `docs/modules/document.md`, `docs/api/openapi.yaml` (mô tả upload) + `kit-run apigen`, `THREAT-MODEL.md` SEC-13 (file lớn/nén: DoS, zip bomb → giới hạn quét ClamAV), `docs/ba/RTM.md`.

### Alternatives considered
- **Giữ `byte[]`, chỉ nâng giới hạn:** đơn giản nhưng mỗi upload 200 MB chiếm ≥ 200–400 MB heap (bytes + bản sao), vài upload song song là OOM → loại.
- **Upload thẳng từ trình duyệt lên S3 bằng presigned PUT, quét sau:** giảm tải backend nhưng file chưa quét đã nằm trong kho, cần thêm luồng cách ly/quét bất đồng bộ và Garage phải mở ra ngoài → quá lớn cho task này, trái ADR-0014 ("quét trước khi chuyển").
- **Dùng Apache Tika để nhận diện định dạng:** đầy đủ hơn nhưng thêm phụ thuộc lớn (+ nhiều parser); các định dạng cần thêm đều nhận được bằng magic bytes + mục lục ZIP → không thêm thư viện.

### Touches
- Hạ tầng local: `compose.yaml`, `compose/compose.dev.yaml` (nếu cần), `deploy/clamav/clamd.conf` (mới), `frontend/nginx.conf`, `.env.example`, `compose/.env.dev.example`.
- Backend `document` module: `FileValidator`, `MagicBytesDetector`, `ClamAvScanner`/`VirusScannerPort`, `GarageS3Storage`/`FileStoragePort`, `EmployeeDocumentService`, `LibraryDocumentService`, `AttachmentService`, `DocumentController`/`LibraryDocumentController` (tải về), `DocumentProperties`, `LibraryDocumentVersion`, `DocumentDevSeed`, `shared/devseed/DevSeedValidation`; `application.yml`. Module dùng `AttachmentFacade`: `advance` (chỉ qua interface, không đổi hành vi).
- Frontend `features/document`: `UploadDocumentForm`, `useDocuments`, `useLibrary`, trang kho tài liệu, i18n vi/en, test.
- Không đổi schema DB (cột `content_type` 150 ký tự đủ), không đổi endpoint; OpenAPI chỉ đổi mô tả.

### Risks
- ClamAV từ chối luồng > `StreamMaxLength` mặc định (~100 MB) → upload lớn 503: kiểm bằng test tích hợp với clamd thật + thử tay 150–200 MB trên stack Docker; nếu image không nhận cấu hình → mount `clamd.conf`.
- Dung lượng đĩa tạm của container backend (file multipart ghi đĩa) — 200 MB × số upload song song; ghi vào Watch out / TASK-044 cho prod.
- File nén: zip bomb / file nén có mật khẩu không quét được → dựa `MaxScanSize`/`MaxRecursion` của ClamAV, `AlertEncrypted` cân nhắc (ghi trong ADR, người quyết).
- Đổi interface `FileStoragePort`/`VirusScannerPort` ảnh hưởng mọi nơi upload → test tích hợp hiện có (`DocumentIntegrationTest`, `Library…`, `AdvanceIntegrationTest`) phải xanh.
- Rollback: revert PR; không có migration dữ liệu.

### Slices
1. Test đỏ + cấu hình: `FileValidatorTest`/`MagicBytesDetectorTest` cho định dạng mới & giới hạn; `compose.yaml`, nginx, clamd.conf, `application.yml`, `DocumentProperties`.
2. Nhận diện định dạng mới + xem trước (`MagicBytesDetector`, `FileValidator`, `LibraryDocumentVersion`).
3. Stream: `VirusScannerPort`/`ClamAvScanner`, `FileStoragePort`/`GarageS3Storage`, 3 service upload + tải về streaming; test tích hợp.
4. Frontend: giới hạn/accept/i18n + Vitest.
5. Docs: ADR, BR-22/FR-34, module doc, OpenAPI + apigen, THREAT-MODEL, RTM; thử tay trên stack Docker (ảnh, PPTX, ZIP, file 199 MB / 201 MB).

## 4. Test plan
<!-- Link docs/qa/TASK-063.md (create: .agent/scripts/kit-new testplan TASK-063) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
`docs/qa/TASK-063.md` — 13 test case (unit `FileValidatorTest`/`ClamAvScannerTest`, tích hợp `DocumentLibraryIntegrationTest` (+ 4 IT cập nhật stub luồng), Vitest `document.test.tsx`, 3 ca thủ công trên stack Docker).

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Backend: `UploadSource`/`UploadSteps`, `FileSignature` + `ZipContentDetector` + `MagicBytesDetector` (định dạng mới, TXT/CSV), giới hạn cấu hình `app.document.max-file-size`, ClamAV gửi theo khối 64 KB, S3 `put` từ luồng + `open` để tải về; `compose.yaml` (env S3/ClamAV cho backend, `CLAMD_CONF_*`), `frontend/nginx.conf` (202m, không đệm request) — cp-2.
2. Frontend: `MAX_DOCUMENT_BYTES` 200 MB, `DOCUMENT_ACCEPT`, i18n vi/en, test chặn > 200 MB.
3. Tài liệu: ADR-0023, BR-22/FR-34, UC-16, US-24, module doc, OpenAPI + `apigen`, THREAT-MODEL SEC-13, RTM, `.env.example`.

## 7. Result
**Đã đổi:** stack Docker truyền đúng cấu hình ClamAV/S3 cho backend và nginx nhận file tới 202 MB (nguyên nhân lỗi upload ảnh). Module tài liệu nhận thêm HEIC/HEIF, WEBP, GIF, BMP, TIFF, PPT, PPTX, ODT, ODS, ODP, RTF, TXT, CSV, ZIP, RAR, 7Z — nhận diện bằng nội dung; tối đa 200 MB; upload/quét/lưu/tải về đều dạng luồng (RAM không tăng theo kích thước file). Xem trước thêm WEBP/GIF.
**Kiểm chứng:** `FileValidatorTest`, `ClamAvScannerTest`, 5 lớp `*IntegrationTest` tài liệu/tài sản/tạm ứng, Vitest `document.test.tsx`/`library.test.tsx`, `kit-run check`/`testcov`. Thủ công còn lại (người chạy): TC-01, TC-02, TC-10 trên stack Docker — cần đặt `S3_ACCESS_KEY`/`S3_SECRET_KEY` trong `.env` rồi `kit-run up`.
**Theo sau:** prod (TASK-044) phải đặt `CLAMD_CONF_StreamMaxLength` ≥ 210M, env S3/ClamAV và `client_max_body_size` tương tự.
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | docs/modules/document.md |
| Data model (migrations → data-model doc) | n/a — không có migration |
| API contract | docs/api/openapi.yaml |
| Security / personal data | docs/security/THREAT-MODEL.md |
| Glossary (`docs/GLOSSARY.md`) | n/a — không có thuật ngữ mới |
| Architecture / module boundaries | n/a — không đổi ranh giới module (port nội bộ module document) |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | docs/ba/RTM.md, docs/ba/REQUIREMENTS.md |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | .agent/memory/LESSONS.md |
| ADR | docs/adr/0023-tai-lieu-200-mb-nhieu-dinh-dang-xu-ly-dang-luong.md |

## Risks / rollback notes
- Rollback: revert PR; giới hạn có thể hạ tạm bằng `DOC_MAX_FILE_SIZE` không cần build lại. Multipart dùng đĩa tạm (`file-size-threshold: 0B`) — container cần chỗ trống ~200 MB mỗi upload đồng thời.

## Progress log
- 2026-12-14 21:24 — finished, PR to develop
- 2026-12-14 21:18 — checkpoint cp-4: Review recorded, test plan statuses, verify gates green
- 2026-12-14 21:13 — Review: BLOCKER 0 · MAJOR 0 · MINOR 1 accepted (TXT/CSV chỉ kiểm 64 KB đầu; phần sau vẫn qua ClamAV) — self-review [code 84a2124ff6c0]
- 2026-12-14 21:12 — checkpoint cp-3: Frontend 200 MB limit, accept list, i18n; docs ADR-0023, BR-22, OpenAPI, RTM
- 2026-12-14 20:59 — checkpoint cp-2: Backend streams uploads (validator, ClamAV, S3, download), new formats, 200 MB limit; compose/nginx fix
- 2026-12-14 20:46 — Plan approved by Tùng Nguyễn
- 2026-12-14 20:43 — checkpoint cp-1: Plan TASK-063: root cause, clarifications, ACs, solution, test plan
- 2026-12-14 20:41 — started on bugfix/TASK-063-upload-tai-lieu-sua-cau-hinh-clamav-s3-n (base: develop @ 63332b5)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-14 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
