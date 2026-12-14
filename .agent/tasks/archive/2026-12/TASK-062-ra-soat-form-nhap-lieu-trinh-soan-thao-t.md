---
id: TASK-062
title: Ra soat form nhap lieu, trinh soan thao TipTap va bo sung du lieu mau
status: done
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G?
change: 
depends_on: []
assignee:
branch: feature/TASK-062-ra-soat-form-nhap-lieu-trinh-soan-thao-t
worktree: ../HRM-TASK-062
issue:
created: 2026-12-14
plan_approved: Tùng Nguyễn 2026-12-14 15:09
started: 2026-12-14
done: 2026-12-14
---
# TASK-062 — Ra soat form nhap lieu, trinh soan thao TipTap va bo sung du lieu mau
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
Source: yêu cầu của Tùng Nguyễn trong phiên làm việc 2026-12-14 (sau khi merge TASK-018): rà soát kiểu và kiểm tra dữ liệu của mọi ô nhập, dùng chọn khoảng ngày khi cần, có trình soạn thảo văn bản cho ô dài, có dấu * và tooltip (?), và thêm dữ liệu mẫu chạy cùng container.

Hiện trạng (đã đọc code trên `develop` `8abf51f`):
- 154 `Form.Item` ở frontend; 0 ô có `tooltip`; khoảng 62 quy tắc `required`.
- Ô ngày/giờ đang là input HTML thô hoặc ô chữ:
  - `NewRequestPage.fieldControl`: trường `DATE` / `DATE_RANGE` của đơn là `Input` chữ, người dùng phải gõ `yyyy-MM-dd` hoặc `yyyy-MM-dd/yyyy-MM-dd` (backend `FieldValueFormats.parseDate/parseRange`).
  - `Input type="date"` ở `attendance/AssignmentsTab` (từ ngày/đến ngày), `attendance/ScheduleTab`, `asset/AssetFormModal` (ngày mua), `asset/AssetActionModal`; `Input type="time"` ở `attendance/ShiftModal`.
- Cặp ngày bắt đầu/kết thúc dùng 2 `DatePicker` riêng, chưa kiểm tra kết thúc ≥ bắt đầu trên form: hợp đồng (`ContractForm`), kiêm nhiệm (`AssignmentForm`), tài liệu (`UploadDocumentForm` ngày cấp/hết hạn).
- 10 `TextArea`; các ô mô tả/ghi chú dài: ghi chú hợp đồng (`emp_contract.note` varchar 1000), ghi chú tài sản (`ast_asset.note` varchar 1000), mô tả loại đơn (`wf_request_type.description` varchar 500), trường `TEXT` của đơn (`FieldValueFormats.MAX_TEXT` 1000).
- Dữ liệu mẫu (`DevSeedStep`, chỉ dev với `APP_SEED_DEMO=true`, chỉ chạy khi DB chưa có công ty): đã có tổ chức, tài khoản, nhân sự, hợp đồng, trường tuỳ chỉnh, điều chuyển/kiêm nhiệm, ca/ngày lễ, tài sản, loại tài liệu, 1 đơn nghỉ phép. Chưa có: dữ liệu chấm công, đơn ở nhiều trạng thái, quỹ phép, thư mục/tài liệu mẫu.

## 2. Clarifications
- [x] Actor & permission — không đổi quyền; mọi form giữ quyền hiện có. Seed chạy bằng tài khoản quản trị hệ thống như các bước seed hiện có.
- [x] Data & validation — frontend kiểm tra khớp ràng buộc backend (bắt buộc, độ dài, định dạng email/điện thoại, số ≥ 0, ngày kết thúc ≥ ngày bắt đầu); backend vẫn là nơi kiểm tra cuối.
- [x] Edge cases — HTML rỗng (`<p></p>`) coi như trống; HTML độc (script, onerror, javascript:) bị lọc ở backend; dán văn bản từ Word giữ định dạng cơ bản.
- [x] Errors — lỗi kiểm tra hiện ngay dưới ô bằng tiếng Việt/Anh theo i18n; lỗi backend giữ cách hiện như cũ.
- [x] Numbers — ô văn bản định dạng lưu tối đa 5000 ký tự HTML; giới hạn ký tự nhìn thấy giữ như cũ (1000 / 500).
- [x] State — n/a: không thêm trạng thái mới; seed tạo đơn qua service nên trạng thái đi đúng luồng duyệt.
- [x] Integrations — n/a: không có hệ thống ngoài mới; seed tài liệu dùng lưu trữ Garage S3 và ClamAV sẵn có của môi trường dev.
- [x] Scope — xem mục Out of scope.

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Trình soạn thảo nào? | TipTap (MIT, viết cho React). | Tùng Nguyễn, 2026-12-14 |
| Q2 | Ô nào dùng trình soạn thảo? | Chỉ ô mô tả/ghi chú dài; ô "lý do" ngắn (từ chối, chấm dứt, điều chỉnh phép) giữ textarea. | Tùng Nguyễn, 2026-12-14 |
| Q3 | Thêm dữ liệu mẫu nào? | Chấm công, đơn nhiều trạng thái, quỹ phép, tài liệu mẫu. | Tùng Nguyễn, 2026-12-14 |
| Q4 | Phạm vi rà soát form? | Tất cả form của mọi module, làm trong 1 task. | Tùng Nguyễn, 2026-12-14 |

## Acceptance criteria
- [x] AC1 — Given một loại đơn có trường DATE và DATE_RANGE, When người dùng mở form tạo đơn, Then trường DATE là DatePicker và DATE_RANGE là RangePicker, và giá trị gửi lên đúng dạng `yyyy-MM-dd` / `yyyy-MM-dd/yyyy-MM-dd`.
- [x] AC2 — Given các form phân ca, lịch ca, ca làm, tài sản, When người dùng nhập ngày/giờ, Then ô dùng DatePicker/RangePicker/TimePicker của antd (không còn `Input type="date|time"`), và "từ ngày – đến ngày" của phân ca là một RangePicker.
- [x] AC3 — Given form có cặp ngày bắt đầu/kết thúc (hợp đồng, kiêm nhiệm, tài liệu, phân ca), When ngày kết thúc trước ngày bắt đầu, Then form báo lỗi ngay dưới ô và không gửi lên server.
- [x] AC4 — Given bất kỳ form nào, When form hiện ra, Then mọi ô bắt buộc có dấu *, các ô có quy tắc không hiển nhiên (mã, định dạng, đơn vị, ảnh hưởng nghiệp vụ) có tooltip (?), và lỗi bắt buộc/độ dài/định dạng hiện trước khi gửi.
- [x] AC5 — Given ô ghi chú hợp đồng, ghi chú tài sản, mô tả loại đơn hoặc trường TEXT của đơn, When người dùng soạn với đậm/nghiêng/danh sách/liên kết, Then nội dung lưu và hiển thị lại đúng định dạng.
- [x] AC6 — Given nội dung HTML chứa script, thuộc tính sự kiện hoặc liên kết `javascript:`, When gửi lên API, Then backend lọc bỏ phần độc trước khi lưu và trang hiển thị không chạy mã đó.
- [x] AC7 — Given DB trống và `APP_SEED_DEMO=true`, When container backend khởi động, Then có thêm dữ liệu mẫu: chấm công 2 tháng gần nhất (có đi muộn/về sớm/thiếu công), quỹ phép năm của nhân sự mẫu, đơn ở trạng thái chờ duyệt/đã duyệt/từ chối/đã huỷ, thư mục và tài liệu mẫu trong kho tài liệu và hồ sơ nhân sự.
- [x] AC8 — Given DB đã có dữ liệu, When container khởi động lại, Then seed không chạy lại và không nhân đôi dữ liệu.

## Out of scope
- Không đổi quyền, luồng duyệt hay API nghiệp vụ (trừ lọc HTML và nới độ dài cột chứa HTML).
- Không seed cho staging/prod; không tự xoá volume DB local (người chạy `docker compose down -v`).
- Không dùng trình soạn thảo cho ô "lý do" ngắn, không hỗ trợ chèn ảnh/bảng trong trình soạn thảo.
- Không đổi trường tuỳ chỉnh kiểu TEXT của hồ sơ nhân sự (TASK-018) sang HTML.

## 3. Solution
### Approach
1. **Thành phần dùng chung ở `frontend/src/shared/ui/`:**
   - `RichTextEditor`: TipTap (`@tiptap/react`, `@tiptap/starter-kit`, `@tiptap/extension-link`, `@tiptap/extension-placeholder`), thanh công cụ đậm/nghiêng/gạch chân/danh sách/liên kết/hoàn tác; dùng được như ô của antd `Form.Item` (`value`/`onChange`), đếm ký tự nhìn thấy, HTML rỗng → `undefined`.
   - `RichTextView`: hiển thị HTML qua TipTap ở chế độ chỉ đọc (schema của TipTap tự bỏ thẻ/thuộc tính lạ), không dùng `dangerouslySetInnerHTML`.
   - `DateRangeField`: RangePicker dùng cho cặp ngày, đổi qua lại `[Dayjs, Dayjs]` ↔ 2 trường `from`/`to` hoặc chuỗi `a/b`.
   - Bộ quy tắc kiểm tra chung `formRules.ts`: `required`, `maxLen`, `email`, `phone`, `nonNegative`, `endNotBefore(startField)`; thông báo qua i18n.
2. **Rà từng form theo module** (access, identity, organization, employee, attendance, leave, workflow, document, asset, system): sửa kiểu ô, thêm quy tắc khớp backend (Bean Validation và cột DB), thêm `tooltip` cho ô có quy tắc không hiển nhiên; chữ tooltip đặt trong i18n `vi`/`en`.
3. **Backend lọc HTML:** thêm `shared/text/HtmlSanitizer` dùng OWASP Java HTML Sanitizer (chính sách: p, br, strong, em, u, s, ul, ol, li, a[href http/https/mailto] + `rel=noopener`); áp dụng khi ghi ghi chú hợp đồng, ghi chú tài sản, mô tả loại đơn, giá trị trường TEXT của đơn. Migration nới `emp_contract.note`, `ast_asset.note` lên varchar(5000), `wf_request_type.description` lên varchar(5000); `MAX_TEXT` của trường TEXT lên 5000 (HTML). Dữ liệu cũ là văn bản thường vẫn hiển thị đúng (TipTap bọc thành đoạn).
4. **Seed mới (mỗi module seed dữ liệu của mình qua service, như TASK-050):**
   - `leave`: quỹ phép năm hiện tại cho nhân sự mẫu (order 35).
   - `attendance`: bản ghi chấm công 2 tháng gần nhất cho nhân sự mẫu của đơn vị có phân ca, có ca đi muộn/về sớm/thiếu công (order 45).
   - `workflow`: thêm đơn ở trạng thái đã duyệt, từ chối, đã huỷ bên cạnh đơn đang chờ (order 60).
   - `document`: thư mục mẫu (Quy chế, Biểu mẫu) với 2–3 file PDF/DOCX nhỏ đóng gói trong `resources/devseed/`, và 1 tài liệu trong hồ sơ của nhân sự mẫu (order 55).
5. API contract: cập nhật `maxLength` và mô tả "HTML đã lọc" của các trường trên trong `docs/api/openapi.yaml`, chạy `kit-run apigen`.

### Alternatives considered
- **React Quill / CKEditor 5 / Summernote:** người dùng chọn TipTap. Quill bản React ít bảo trì; CKEditor 5 license GPL; Summernote cần jQuery.
- **Lưu Markdown thay vì HTML:** an toàn hơn khi hiển thị nhưng cần thêm thư viện chuyển đổi ở cả 2 phía và khó dán từ Word; HTML + lọc whitelist ở backend + hiển thị qua schema TipTap là đủ.
- **DOMPurify ở frontend:** không cần vì `RichTextView` hiển thị qua schema TipTap, không chèn HTML thô vào DOM.
- **Tách thành nhiều task (form / editor / seed):** người dùng muốn làm thành 1 task.

### Touches
- Frontend: `shared/ui` (RichTextEditor, RichTextView, DateRangeField, formRules), `shared/i18n` (vi, en), form của mọi feature (khoảng 40 file component/page), test của các form bị sửa.
- Backend: `shared/text/HtmlSanitizer` (mới); `employee` (ContractService), `asset` (AssetService), `workflow` (RequestTypeService, FieldValueFormats); dev seed ở `leave`, `attendance`, `workflow`, `document`; migration nới cột; `resources/devseed/` (file mẫu).
- Dependency mới: frontend `@tiptap/react`, `@tiptap/pm`, `@tiptap/starter-kit`, `@tiptap/extension-link`, `@tiptap/extension-placeholder`, `@tiptap/extension-underline` (MIT); backend `com.googlecode.owasp-java-html-sanitizer:owasp-java-html-sanitizer` (Apache 2.0). Lý do ghi ở mục này.
- API: `docs/api/openapi.yaml` (maxLength, mô tả), `schema.d.ts`.
- Docs: module docs (employee, asset, workflow, document, attendance, leave), data-model, security (lọc HTML), `docs/qa/TASK-062.md`.

### Risks
- **Kích thước diff lớn** (rà mọi form): làm theo từng module, mỗi module một checkpoint, test xanh sau mỗi bước.
- **Test frontend cũ dựa vào `Input type="date"`/ô chữ:** cập nhật test theo picker mới; không xoá test.
- **XSS** qua ô HTML: lọc whitelist ở backend, có test ca độc; hiển thị qua schema TipTap.
- **Seed tài liệu cần Garage và ClamAV sẵn sàng:** compose đợi healthy; nếu upload lỗi thì bước tài liệu ghi cảnh báo và bỏ qua, không làm hỏng các seed khác.
- **Dung lượng bundle:** TipTap khoảng 100 KB gzip; chỉ tải ở trang có ô soạn thảo (lazy import).
- Rollback: `kit-task rollback`; migration chỉ nới độ dài cột (không mất dữ liệu).

### Slices
1. Shared: `formRules`, `DateRangeField`, `RichTextEditor`/`RichTextView` + test; dependency TipTap.
2. Backend: `HtmlSanitizer` + áp dụng 4 trường + migration nới cột + OpenAPI/apigen + integration test lọc HTML.
3. Form workflow (DATE/DATE_RANGE/TEXT, loại đơn) + attendance (ca, phân ca, lịch, vị trí).
4. Form employee (hồ sơ, hợp đồng, kiêm nhiệm, trường tuỳ chỉnh, nhập Excel) + asset.
5. Form access, identity, organization, document, leave, system.
6. Seed: leave, attendance, workflow, document + `DevSeedIntegrationTest`.
7. Docs, test plan, review.

## 4. Test plan
Xem [docs/qa/TASK-062.md](../../docs/qa/TASK-062.md). Test viết trước và thấy đỏ trước khi code.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Shared frontend (`formRules`, `dates`, `RichTextEditor`/`RichTextView`) & backend `HtmlSanitizer` (cp-1).
2. Backend lọc HTML cho 4 trường văn bản dài + migration `V202612141500__formatted_text_columns.sql` + OpenAPI/apigen (cp-2).
3. Rà soát form `workflow` và `attendance` (cp-3).
4. Rà soát form `employee` và `asset` (cp-4).
5. Rà soát form `access`, `organization`, `leave`, `document`, `identity` (cp-5).
6. Bổ sung dữ liệu mẫu `LeaveDevSeed`, `AttendanceDevSeed`, `DocumentDevSeed`, `RequestDevSeed` + `DevSeedIntegrationTest` (cp-6).
7. Cập nhật docs, QA test plan, review và chạy `kit-run testcov` + `kit-task verify`.

## 7. Result
- **Frontend:** thay toàn bộ `Input type="date|time"` và trường ngày/khoảng ngày dạng chữ sang `DatePicker`/`RangePicker`/`TimePicker` của antd; bổ sung `RichTextEditor`/`RichTextView` (TipTap) cho ghi chú hợp đồng, ghi chú tài sản, mô tả loại đơn và trường `TEXT` của đơn; bổ sung `formRules.ts` (`endNotBefore`, `richTextMax`, `rangeStartRequired`, `allOrNone`, `notBeforeDay`) và `tooltip` i18n (`vi`/`en`) cho các form.
- **Backend:** thêm `HtmlSanitizer` (OWASP Java HTML Sanitizer) áp dụng cho 4 trường văn bản định dạng; migration `V202612141500__formatted_text_columns.sql` nới cột lên `varchar(5000)`; cập nhật `docs/api/openapi.yaml` + `schema.d.ts`.
- **Dữ liệu mẫu dev:** thêm `LeaveDevSeed` (quỹ phép + điều chỉnh mẫu), mở rộng `AttendanceDevSeed` (chấm công 2 tháng gần nhất có đi muộn/về sớm/thiếu checkout), `DocumentDevSeed` (thư mục Quy chế/Biểu mẫu + file PDF/DOCX mẫu + tài liệu hồ sơ), `RequestDevSeed` (đơn ở 4 trạng thái PENDING/APPROVED/REJECTED/CANCELLED).
- **Kiểm thử:** `kit-run testcov` (backend `mvn verify` + JaCoCo ≥ 70%, frontend `vitest` + `c8` ≥ 70%) và `kit-run lint` xanh.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/shared.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml` |
| Security / personal data | `docs/security/THREAT-MODEL.md` |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ miền mới |
| Architecture / module boundaries | n/a — không đổi ranh giới module hay kiến trúc tổng thể |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — rà soát UX/validation form và dữ liệu mẫu dev trên các yêu cầu hiện có |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | n/a — chưa phát sinh BLOCKER/MAJOR mới |
| ADR | n/a — không có quyết định kiến trúc mới |

## Risks / rollback notes

## Progress log
- 2026-12-14 16:17 — finished, PR to develop
- 2026-12-14 16:14 — checkpoint cp-9: Record final review after formatting
- 2026-12-14 16:14 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — by agent (after spotless/prettier) [code 9042d16f3884]
- 2026-12-14 16:12 — checkpoint cp-8: Format AttendanceDevSeed and i18n/en.ts
- 2026-12-14 16:02 — checkpoint cp-7: Docs, QA test plan, and task verification
- 2026-12-14 16:01 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — by agent [code 935ff5cd7d98]
- 2026-12-14 15:56 — checkpoint cp-6: Dev seed: leave balances, 2-month attendance punches, 4-state requests, sample folders and documents
- 2026-12-14 15:49 — checkpoint cp-5: Access, organization, leave, and document forms: tooltips, validation rules, and lint fixes
- 2026-12-14 15:33 — checkpoint cp-4: Employee and asset forms: rich text notes, date pickers, end-date rules, tooltips; guard rich text against destroyed editors
- 2026-12-14 15:27 — checkpoint cp-3: Request form date/range pickers and rich text, attendance time/range pickers, tooltips and limits
- 2026-12-14 15:21 — checkpoint cp-2: Backend cleans formatted text (contract note, asset note, request type description, TEXT values), 5000-char columns, OpenAPI
- 2026-12-14 15:17 — checkpoint cp-1: Shared form rules, date helpers, TipTap rich text editor and view, backend HTML sanitizer
- 2026-12-14 15:09 — Plan approved by Tùng Nguyễn
- 2026-12-14 15:05 — started in worktree ../HRM-TASK-062 on feature/TASK-062-ra-soat-form-nhap-lieu-trinh-soan-thao-t (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-14 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
