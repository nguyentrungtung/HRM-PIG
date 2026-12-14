---
id: TASK-061
title: Tạm ứng mua sắm: đề nghị, chi, quyết toán, tạo tài sản từ khoản mua
status: done
type: feature
priority: P2
tags: []
size: M
template: 4
goal_ref: G5
change: 
depends_on: [TASK-060]
assignee:
branch: feature/TASK-061-tam-ung-mua-sam-de-nghi-chi-quyet-toan-t
worktree: ../HRM-TASK-061
issue:
created: 2026-12-13
plan_approved: Tùng Nguyễn 2026-12-14 16:44
started: 2026-12-14
done: 2026-12-14
---
# TASK-061 — Tạm ứng mua sắm: đề nghị, chi, quyết toán, tạo tài sản từ khoản mua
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
Module `advance` mới (M2, E12): nhân viên (thường là hành chính) đề nghị tạm ứng tiền để mua văn phòng phẩm, đồ sinh hoạt, giấy tờ/lệ phí,
thiết bị cho công ty; đề nghị đi luồng duyệt của loại đơn mẫu "Tạm ứng mua sắm" (điều kiện theo số tiền); HR công ty ghi đã chi;
nhân viên nộp quyết toán kèm ảnh chứng từ; HR trả về hoặc xác nhận (đã nhận hoàn / đã chi bù); dòng quyết toán là thiết bị thì
HR tạo tài sản từ dòng đó. Danh sách "Tạm ứng chưa quyết toán" có nhãn Quá hạn.

Source: US-54 (`docs/ba/stories/US-54-de-nghi-tam-ung-mua-sam-va-chi-tien.md`), US-55 (`docs/ba/stories/US-55-quyet-toan-tam-ung-mua-sam.md`),
BR-45, FR-69…FR-73 (`docs/ba/REQUIREMENTS.md`); ADR-0022 (proposed); yêu cầu của người dùng 2026-12-13 (TASK-059).

Đã đọc (TASK-059): `workflow` có loại đơn mẫu (`RequestTypeTemplate`), trường NUMBER/SELECT, luồng duyệt có điều kiện, sự kiện
`RequestDecided` (APPROVED/REJECTED) nhưng chưa có API công khai để module khác gửi đơn → task này thêm `WorkflowFacade.submitSystemRequest`
và mẫu `ADVANCE_PURCHASE` (ADR-0022). Chứng từ lưu qua `AttachmentFacade` (TASK-060). Tạo tài sản qua `AssetFacade` (TASK-060).
Thông báo trong ứng dụng chưa có (TASK-030) → báo bằng email qua job gửi mail sẵn có.

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — chức năng mới `ADVANCES` (`Feature.ADVANCES`, VIEW/CREATE/UPDATE/DELETE/APPROVE) kiểm theo công ty (`CallerAccess.can` + `reaches`): `ADMIN` đủ quyền, `HR` có `VIEW/CREATE/UPDATE/DELETE` (phạm vi `COMPANY`), `MANAGER` (`UNIT`) và `EMPLOYEE` (`SELF`) có `VIEW/CREATE`. Xem chi tiết: người đề nghị, người được giao duyệt trên đơn liên kết, hoặc có `ADVANCES:VIEW` đạt phạm vi; ngoài phạm vi / không quyền → `403`, công ty khác → `404` (RLS). Huỷ trước khi chi & tải chứng từ/nộp quyết toán: chỉ người đề nghị. Chi tiền, trả về / xác nhận quyết toán, cấu hình hạn: `ADVANCES:UPDATE`. Tạo tài sản từ dòng quyết toán: `ADVANCES:UPDATE` + `ASSETS:CREATE`.
- [x] Data & validation — BR-45, US-54, US-55: mã `TU-YYYY-NNNN` tự sinh theo công ty và năm (`adv_code_counter`); tiền VND số nguyên (`bigint > 0`); danh mục cố định 5 giá trị (`STATIONERY`, `SUPPLIES`, `FEES`, `EQUIPMENT`, `OTHER`); mục đích bắt buộc (`1..500` ký tự); ghi chi có số tiền (`> 0`), ngày chi, hình thức (`CASH` | `BANK_TRANSFER`); hạn quyết toán = `disbursedDate + settlementDays` (mặc định 15 ngày, cấu hình theo công ty `1..365`); dòng quyết toán (`1..50` dòng): nội dung (`1..300`), ngày mua, số tiền (`> 0`), bắt buộc có file chứng từ (`JPG`/`PNG`/`PDF` ≤ `10 MB`, magic bytes + ClamAV qua `AttachmentFacade`) hoặc lý do không có chứng từ (`1..500`); chênh lệch = `disbursedAmount - sum(lines.amount)`.
- [x] Edge cases — đề nghị mới khi còn khoản chưa quyết toán chỉ hiện cảnh báo (không chặn); luồng duyệt tự động duyệt ngay (0 bước hoạt động) → chuyển thẳng `PENDING_DISBURSEMENT` + gửi mail HR; huỷ từ màn hình đơn từ (`RequestDecisionService.cancel`) đồng bộ huỷ sang `adv_advance`; sự kiện `RequestDecided` xử lý idempotent dưới khoá hàng `PESSIMISTIC_WRITE` + `@Version` chống duyệt/huỷ hoặc chi/xác nhận đồng thời; nhãn "Quá hạn" tính theo `Asia/Ho_Chi_Minh` khi `status == DISBURSED && today > settlementDueDate`; mỗi dòng quyết toán chỉ tạo được tối đa 1 tài sản (`asset_id` unique).
- [x] Errors — RFC 9457 (`BusinessException`): `400` theo trường (số tiền ≤ 0, mục đích trống, thiếu ngày/hình thức chi, dòng quyết toán trống); `403` không quyền / ngoài phạm vi; `404` không thấy hoặc khác công ty (RLS); `409` (`ADVANCE_CANNOT_CANCEL`, `ADVANCE_INVALID_STATE`, `ADVANCE_LINE_ASSET_EXISTS`, `COMMON_CONFLICT` stale version); `422` (`ADVANCE_RECEIPT_OR_REASON_REQUIRED` kèm `line` lỗi, `WORKFLOW_TYPE_INACTIVE` / `WORKFLOW_INVALID_EMPLOYEE`); `503` (`DOC_VIRUS_SCAN_UNAVAILABLE` khi ClamAV tắt).
- [x] Numbers — vài nghìn khoản/công ty; danh sách phân trang `size` mặc định 20 (tối đa 100); tối đa 50 dòng/quyết toán; file chứng từ ≤ 10 MB; hạn quyết toán `1..365` ngày (mặc định 15); nhắc email sau commit qua Spring Modulith outbox.
- [x] State — BR-45: `PENDING_APPROVAL` → `PENDING_DISBURSEMENT` (đơn APPROVED) | `REJECTED` (đơn REJECTED) | `CANCELLED` (người đề nghị huỷ); `PENDING_DISBURSEMENT` → `DISBURSED` (HR ghi chi) | `CANCELLED` (người đề nghị huỷ); `DISBURSED` → `PENDING_CONFIRMATION` (nhân viên nộp quyết toán); `PENDING_CONFIRMATION` → `DISBURSED` (HR trả về kèm lý do) | `SETTLED` (HR xác nhận và khoá sửa). Tạo tài sản từ dòng: cho phép ở `PENDING_CONFIRMATION` và `SETTLED`.
- [x] Integrations — `advance` phụ thuộc `shared, audit, organization, identity, employee, workflow, document, asset` (đúng `modules.md` & ADR-0022): `WorkflowFacade.submitSystemRequest` / `cancelSystemRequest` / `requestInfo` + nghe `RequestDecided`; `AttachmentFacade.store/read/delete`; `AssetFacade.createFromSource` (`sourceRef = "advance-line:" + lineId`); `IdentityFacade.companyAdvanceHrEmails` & `emailByAccountId`; gửi mail sau commit (`@ApplicationModuleListener` + `JavaMailSender`, log/no-op nếu không có SMTP).
- [x] Scope — xem Out of scope (không tồn kho văn phòng phẩm, không PO/nhà cung cấp, không nhiều đợt chi, không hạch toán kế toán, không trừ lương, không thông báo chuông trong app, không mở trường `FILE` cho mọi đơn từ).

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Luồng tới đâu? | Ứng → duyệt → chi → quyết toán kèm chứng từ → hoàn lại / chi bù; danh sách chưa quyết toán | người dùng, 2026-12-13 |
| 2 | Liên kết với tài sản? | Có: tạo tài sản từ dòng quyết toán | người dùng, 2026-12-13 |
| 3 | Ai chi tiền? | HR công ty (không thêm vai trò Kế toán) | người dùng, 2026-12-13 |
| 4 | Có quản lý tồn kho văn phòng phẩm? | Không — chỉ tiền ứng và chứng từ (non-goal giai đoạn 2) | người dùng, 2026-12-13 |

CONFIRMED: danh mục cố định: Văn phòng phẩm · Đồ sinh hoạt · Giấy tờ/lệ phí · Thiết bị · Khác (chưa cho HR tự thêm). (Tùng Nguyễn, 2026-12-13)
CONFIRMED: hạn quyết toán mặc định 15 ngày sau ngày chi, cấu hình theo công ty. (Tùng Nguyễn, 2026-12-13)
CONFIRMED: được đề nghị tạm ứng mới dù còn khoản chưa quyết toán (chỉ hiện cảnh báo, không chặn). (Tùng Nguyễn, 2026-12-13)
CONFIRMED: chứng từ: ảnh JPG/PNG hoặc PDF, ≤ 10 MB mỗi file, quét virus như giấy tờ nhân viên. (Tùng Nguyễn, 2026-12-13)
CONFIRMED: thông báo (cần chi, đã chi, trả về, đã quyết toán) gửi email; chuông trong ứng dụng thêm khi TASK-030 xong. (Tùng Nguyễn, 2026-12-13)

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tôi gửi đề nghị 2.000.000 đ danh mục "Văn phòng phẩm" mục đích "Mua giấy in quý 1" When người duyệt cuối duyệt Then khoản tạm ứng "Chờ chi" và HR công ty nhận email cần chi
- [x] AC2 — Given khoản "Chờ chi" When HR ghi đã chi 2.000.000 đ chuyển khoản ngày 05/01 Then khoản "Đã chi", hạn quyết toán = 05/01 + số ngày cấu hình và người đề nghị nhận email
- [x] AC3 — Given số tiền 0 đ hoặc mục đích trống When tôi gửi Then báo lỗi tại trường đó, không tạo đề nghị (negative)
- [x] AC4 — Given khoản "Đã chi" When người đề nghị bấm huỷ Then hệ thống không cho (negative)
- [x] AC5 — Given luồng duyệt "Tạm ứng mua sắm" có điều kiện số tiền > 5.000.000 thêm bước Giám đốc When tôi đề nghị 8.000.000 đ Then đơn đi qua bước Giám đốc
- [x] AC6 — Given người duyệt từ chối đơn When tôi mở khoản tạm ứng Then khoản ở trạng thái "Từ chối" kèm lý do
- [x] AC7 — Given đã nhận 2.000.000 đ When tôi nộp quyết toán 1.200.000 đ + 650.000 đ kèm ảnh hoá đơn Then khoản "Chờ xác nhận quyết toán", chênh lệch "Hoàn lại 150.000 đ"
- [x] AC8 — Given quyết toán hoàn lại 150.000 đ When HR xác nhận đã nhận lại tiền Then khoản "Đã quyết toán" và không sửa được nữa
- [x] AC9 — Given đã nhận 2.000.000 đ, chi 2.300.000 đ When HR xác nhận và ghi đã chi bù 300.000 đ Then khoản "Đã quyết toán", chênh lệch "Chi bù 300.000 đ"
- [x] AC10 — Given một dòng không có chứng từ và không có lý do When tôi nộp quyết toán Then báo lỗi ở dòng đó (negative)
- [x] AC11 — Given HR trả quyết toán về với lý do "Thiếu hoá đơn đỏ" When tôi mở khoản tạm ứng Then thấy lý do, sửa và nộp lại được
- [x] AC12 — Given dòng "Máy in Canon LBP 2900, 3.500.000 đ, 06/01" When HR bấm "Tạo tài sản" và lưu Then tài sản mới có tên, giá trị, ngày mua điền sẵn và liên kết với dòng đó
- [x] AC13 — Given HR mở "Tạm ứng chưa quyết toán" When lọc theo người đề nghị Then thấy số đã chi, hạn quyết toán và nhãn "Quá hạn" với khoản quá hạn
- [x] AC14 — Given nhân viên không phải người đề nghị và không có quyền Tạm ứng When gọi API xem khoản tạm ứng Then bị từ chối 403 (negative)

## Out of scope
- Tồn kho văn phòng phẩm, nhà cung cấp, đơn mua hàng (PO), nhiều đợt chi cho một khoản tạm ứng — giai đoạn 2.
- Hạch toán kế toán, xuất phiếu chi/phiếu thu, kết nối phần mềm kế toán — không làm.
- Trừ tạm ứng quá hạn vào lương — phụ thuộc module lương (M2), chưa làm.
- Thông báo trong ứng dụng (chuông) — TASK-030; ở đây chỉ email.
- Trường FILE của đơn từ nói chung — chỉ dùng `AttachmentFacade` cho chứng từ tạm ứng.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
**1. Mở rộng các module nền theo ADR-0022:**
- `identity`: thêm `Feature.ADVANCES`, cập nhật `RoleTemplate` (`ADMIN` đủ quyền, `HR` `VIEW/CREATE/UPDATE/DELETE`, `MANAGER` và `EMPLOYEE` `VIEW/CREATE`), thêm `IdentityFacade.companyAdvanceHrEmails(companyId)` và `emailByAccountId(accountId)`. Migration `V202612141700__iam_add_advances_permission.sql` cấp quyền cho các vai trò mẫu đã có (`on conflict do nothing`).
- `workflow`: thêm `RequestTypeTemplate.ADVANCE_PURCHASE` ("Tạm ứng mua sắm") với 3 trường hệ thống khoá: `amount` (`NUMBER`), `category` (`SELECT`: Văn phòng phẩm, Đồ sinh hoạt, Giấy tờ/lệ phí, Thiết bị, Khác), `purpose` (`TEXT`), luồng mặc định `DIRECT_MANAGER`. Migration `V202612141710__workflow_add_advance_template.sql` mở rộng check constraint `wf_request_type.template_code`. `RequestService.submit` chặn gửi trực tiếp `ADVANCE_PURCHASE` qua `/requests` (buộc đi qua form tạm ứng); `RequestDecisionService.cancel` phát `RequestDecided(..., CANCELLED, Set.of())`. Công bố `WorkflowFacade` (`submitSystemRequest`, `cancelSystemRequest`, `requestInfo`) ở `vn.hrmpig.workflow`.
- `asset`: mở rộng `AssetFacade` thêm `createFromSource(UUID companyId, NewAsset asset)` trả về `CreatedAsset(UUID id, String code)` tái sử dụng `AssetService.create` (tự kiểm `ASSETS:CREATE`, sinh mã, ghi sự kiện `CREATED`, lưu `sourceRef`).

**2. Module mới `advance` (`vn.hrmpig.advance`, `allowedDependencies` đúng `modules.md`):**
- Migration `V202612141720__advance_module.sql`:
  - `adv_settings` (1 dòng/công ty: `settlement_days int not null default 15 check (1..365)`, `@Version`, RLS `app_company_visible`).
  - `adv_code_counter` (`company_id`, `year`, `group_id`, `last_value` — atomic upsert sinh mã `TU-YYYY-0001`, RLS).
  - `adv_advance` (`code` unique trong công ty, `workflow_request_id` unique, `submitter_*`, `category`, `purpose`, `requested_amount` bigint > 0, `needed_date`, `note`, `status`, `disbursed_amount`, `disbursed_date`, `disbursement_method`, `disbursed_by_*`, `disbursement_note`, `settlement_due_date`, `total_spent`, `difference_amount`, `settlement_submitted_at`, `return_reason`, `settled_at`, `settled_by_*`, `settlement_method`, `settlement_note`, `rejection_reason`, `@Version`, RLS `app_company_visible`).
  - `adv_settlement_line` (`advance_id`, `position`, `description`, `purchase_date`, `amount`, `receipt_attachment_id`, `no_receipt_reason`, `asset_id`, `asset_code`; RLS qua `adv_advance`).
  - `adv_receipt` (`advance_id`, `attachment_id` unique, `original_name`, `content_type`, `size_bytes`; theo dõi file chứng từ đã tải cho khoản ứng, RLS qua `adv_advance`).
- Logic thuần `AdvanceRules`: kiểm tra điều kiện chuyển trạng thái, tính `settlementDueDate`, `totalSpent`, `differenceAmount = disbursedAmount - totalSpent`, xác thực mỗi dòng có `receiptAttachmentId` hoặc `noReceiptReason` (lỗi chỉ rõ `line` thứ `i`).
- `AdvanceSettingsService`: lắng nghe `CompanyCreated` + `ApplicationRunner` bù cấu hình mặc định 15 ngày cho công ty cũ; API `GET/PUT /companies/{companyId}/advance-settings`.
- `AdvanceService` + `AdvanceQueryService` + `AdvanceSettlementService`:
  - Đề nghị (`submit`): kiểm tra tồn khoản chưa quyết toán trả kèm ở `my-unsettled-summary`, gọi `WorkflowFacade.submitSystemRequest`, lưu `adv_advance` (`PENDING_APPROVAL` hoặc `PENDING_DISBURSEMENT` nếu luồng không có bước hoạt động).
  - Nghe `RequestDecided` (`AdvanceWorkflowListener`, `@ApplicationModuleListener` + `CurrentTenant` + `REQUIRES_NEW` + `findForUpdateByWorkflowRequestId`): `APPROVED` → `PENDING_DISBURSEMENT` + phát sự kiện gửi mail HR; `REJECTED` → `REJECTED` + lưu lý do từ chối; `CANCELLED` → `CANCELLED`.
  - Huỷ (`cancel`): chỉ người đề nghị khi `PENDING_APPROVAL` hoặc `PENDING_DISBURSEMENT` (gọi `WorkflowFacade.cancelSystemRequest` nếu đơn còn mở). `DISBURSED` trở đi → `409 ADVANCE_CANNOT_CANCEL`.
  - Ghi chi (`disburse`): `ADVANCES:UPDATE`, `PENDING_DISBURSEMENT` → `DISBURSED`, đặt `settlementDueDate = disbursedDate + settlementDays`, phát sự kiện mail người đề nghị.
  - Tải chứng từ (`uploadReceipt` / `readReceipt`): dùng `AttachmentFacade` (`image/jpeg`, `image/png`, `application/pdf`, ≤ 10 MB, ClamAV fail-closed), ghi `adv_receipt`.
  - Nộp quyết toán (`submitSettlement`): chỉ người đề nghị khi `DISBURSED`, xoá và thay dòng cũ (cho sửa khi bị trả về), tính tổng và chênh lệch, chuyển `PENDING_CONFIRMATION`.
  - Trả về (`returnSettlement`): `ADVANCES:UPDATE`, bắt buộc `reason`, `PENDING_CONFIRMATION` → `DISBURSED`, lưu `returnReason`, phát sự kiện mail người đề nghị.
  - Xác nhận (`confirmSettlement`): `ADVANCES:UPDATE`, `PENDING_CONFIRMATION` → `SETTLED` (bắt buộc `method` khi `differenceAmount != 0`), phát sự kiện mail người đề nghị.
  - Tạo tài sản từ dòng (`createAssetFromLine`): `ADVANCES:UPDATE` + `ASSETS:CREATE`, gọi `AssetFacade.createFromSource` với `sourceRef = "advance-line:" + lineId`, lưu `assetId` & `assetCode` vào dòng.
  - `AdvanceMailer` (`@ApplicationModuleListener`): gửi 4 loại email (cần chi, đã chi, trả về, đã quyết toán) sau commit.
  - `AdvanceDevSeed` (`DevSeedStep` order 60): tạo vài khoản tạm ứng mẫu đủ trạng thái (chờ duyệt, chờ chi, đã chi quá hạn, đã quyết toán) để demo/test ngay.

**3. API & Frontend (`docs/api/openapi.yaml`, `kit-run apigen`, `frontend/src/features/advance`):**
- Endpoints REST tiếng Anh: `GET/PUT /companies/{companyId}/advance-settings`, `GET /companies/{companyId}/advances/unsettled-summary`, `GET/POST /companies/{companyId}/advances`, `GET /advances/{id}`, `POST /advances/{id}/cancel`, `POST /advances/{id}/disburse`, `POST /advances/{id}/receipts`, `GET /advances/{id}/receipts/{attachmentId}`, `PUT /advances/{id}/settlement`, `POST /advances/{id}/settlement/return`, `POST /advances/{id}/settlement/confirm`, `POST /advances/{id}/settlement-lines/{lineId}/asset`.
- Frontend `features/advance`:
  - `AdvanceListPage` (`/advances`): tab "Tất cả" | "Chưa quyết toán" (nhãn "Quá hạn" màu đỏ), lọc trạng thái / danh mục / người đề nghị / khoảng ngày, nút "+ Đề nghị tạm ứng" và cấu hình "Hạn quyết toán" (HR).
  - `AdvanceCreateModal`: hiển thị cảnh báo nếu còn khoản chưa quyết toán (không chặn), form `amount`, `category`, `purpose`, `neededDate`, `note`.
  - `AdvanceDetailPage` (`/advances/:id`): thông tin khoản ứng, luồng duyệt (từ `WorkflowFacade`), thao tác Huỷ / Ghi đã chi, bảng dòng quyết toán (tải ảnh/PDF có tiến độ, xem trước inline, lý do không chứng từ, tính tổng & Hoàn lại / Chi bù theo thời gian thực, Trả về / Xác nhận, nút "Tạo tài sản" trên dòng điền sẵn tên/giá trị/ngày mua và link `/assets/:assetId` sau khi lưu).
  - Cập nhật `shared/paths.ts`, `app/router.tsx`, `app/navigation.ts` (nhóm "Hành chính" → `/advances`), `features/workflow/pages/NewRequestPage.tsx` (ẩn `ADVANCE_PURCHASE` khỏi form đơn chung), `features/asset/index.ts` (export `useAssetTypes`), `features/access/api/useAccess.ts` + i18n vi/en.

### Alternatives considered
- Cho `advance` lưu trực tiếp vào bảng `wf_request` hoặc tạo mới bảng phê duyệt riêng thay vì qua `WorkflowFacade`: loại — ADR-0022 đã chốt dùng loại đơn `ADVANCE_PURCHASE` qua `WorkflowFacade` để dùng lại điều kiện theo số tiền, uỷ quyền và nhắc quá hạn mà không trùng lặp logic.
- Tạo tài sản từ frontend bằng cách gọi thẳng `POST /api/v1/assets` rồi gọi API thứ hai gắn `assetId` lên dòng quyết toán: loại — tách 2 transaction dễ tạo tài sản mồ côi hoặc tạo trùng nếu request thứ hai lỗi; `POST /advances/{id}/settlement-lines/{lineId}/asset` gọi `AssetFacade.createFromSource` trong cùng transaction đảm bảo nguyên tử và đúng ranh giới ADR-0022.
- Thêm cột `advance_settlement_days` vào bảng `org_company`: loại — làm phình DTO/schema `organization` đang dùng rộng rãi và dễ xung đột test; bảng `adv_settings` riêng trong `advance` (theo mẫu `lv_policy`) giữ ranh giới sạch.

### Touches
- Mới: `backend/src/main/java/vn/hrmpig/advance/**`, `backend/src/test/java/vn/hrmpig/advance/**`, `frontend/src/features/advance/**`, 3 Flyway migrations (`V202612141700`..`1720`), `docs/modules/advance.md`, `docs/qa/TASK-061.md`.
- Sửa: `identity` (`Feature.java`, `RoleTemplate.java`, `IdentityFacade.java`, `IdentityFacadeImpl.java`), `workflow` (`WorkflowFacade.java`, `RequestTypeTemplate.java`, `RequestService.java`, `RequestDecisionService.java`, `RequestDecided.java`, `WorkflowErrorCode.java`, `internal/service/WorkflowFacadeImpl.java`, `RequestTypeIntegrationTest.java`), `asset` (`AssetFacade.java`, `AssetService.java`), `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts`, `shared/paths.ts`, `app/router.tsx`, `app/navigation.ts`, `app/__tests__/layout.test.tsx`, `features/access/api/useAccess.ts`, `features/asset/index.ts`, `features/workflow/pages/NewRequestPage.tsx`, `shared/i18n/{vi,en}.ts`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`, `docs/modules/{workflow,asset,identity}.md`, `docs/security/THREAT-MODEL.md`.
- Ai phụ thuộc: chưa có module nào phụ thuộc `advance` (lá ở tầng supporting trong `modules.md`).

### Risks
- `@ApplicationModuleListener` (`RequestDecided`, `AdvanceNotificationEvent`) chạy bất đồng bộ sau commit nên trong test/vận hành cần `CurrentTenant` + `REQUIRES_NEW` transaction (nếu quên sẽ đọc 0 dòng do RLS); xử lý theo mẫu `AccountLinker` và dùng `Awaitility` trong `AdvanceIntegrationTest`.
- Thêm `RequestTypeTemplate.ADVANCE_PURCHASE` và `Feature.ADVANCES` làm đổi số lượng template mặc định trong `RequestTypeIntegrationTest` và danh sách menu trong `layout.test.tsx`: kiểm và cập nhật test ngay từ lát đầu.
- Bỏ sót kiểm tra chéo công ty / vai trò phạm vi `GROUP` hoặc `SELF` ở một endpoint `advance`: dùng `AdvanceGuard` kiểm cả `companyId` + `CallerAccess.reaches` và có test leak chéo công ty (RLS) + 403 cho mọi thao tác.
- Dùng `AtomicLong SEQ` trùng dải với test khác khi chạy `kit-run testcov`: chọn dải riêng `980_000_000_000L` và prefix `"AD"`.

### Slices
1. Hợp đồng API & nền tảng cross-module: `Feature.ADVANCES`, `RoleTemplate`, `IdentityFacade`, `RequestTypeTemplate.ADVANCE_PURCHASE`, `WorkflowFacade`, `AssetFacade.createFromSource`, 3 Flyway migrations, cập nhật `docs/api/openapi.yaml` + `kit-run apigen` (giữ `RequestTypeIntegrationTest` & `ModularityTest` xanh).
2. Test đỏ backend (`AdvanceRulesTest`, `AdvanceIntegrationTest`) + backend lõi: tạo đề nghị, luồng duyệt điều kiện theo số tiền, nghe `RequestDecided`, huỷ trước khi chi, cấu hình hạn quyết toán, ghi đã chi, gửi email (AC1–AC6, AC14).
3. Quyết toán, chứng từ qua `AttachmentFacade`, trả về/xác nhận hoàn lại/chi bù, tạo tài sản qua `AssetFacade`, danh sách chưa quyết toán quá hạn, `AdvanceDevSeed` (AC7–AC13).
4. Frontend `features/advance` (danh sách + lọc chưa quyết toán/quá hạn, tạo đề nghị + cảnh báo, chi tiết + luồng duyệt + chi tiền + nộp quyết toán tải chứng từ + trả về/xác nhận + tạo tài sản từ dòng + cài đặt hạn), navigation/router/i18n, component tests (`advance.test.tsx`) + `layout.test.tsx` + `paths.test.ts`.
5. `kit-run testcov`, `kit-review`, cập nhật docs sống (`docs/modules/advance.md`, `data-model.md`, `RTM.md`, …), `kit-task verify` và `kit-task finish`.

## 4. Test plan
`docs/qa/TASK-061.md` (TC-01…TC-20): unit `AdvanceRulesTest`, integration `AdvanceIntegrationTest`, `ModularityTest` + `ArchitectureTest`, component `advance.test.tsx` + `paths.test.ts` + `layout.test.tsx`.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Tạo `docs/qa/TASK-061.md` và chờ người dùng duyệt kế hoạch (`kit-task plan-ok TASK-061`).
2. Thực hiện lần lượt Lát 1 → Lát 5, mỗi lát viết test đỏ trước, chạy `.agent/scripts/kit-run lint` và `.agent/scripts/kit-run check` xanh rồi `kit-task checkpoint`.
3. Chạy `.agent/scripts/kit-run testcov`, rà soát lại diff (`kit-review`), điền §7 Docs impact, chạy `kit-task verify` và `kit-task finish`.

## 7. Result
- **Backend**:
  - Mở rộng `identity` (`Feature.ADVANCES`, `RoleTemplate`, `IdentityFacade.companyAdvanceHrEmails` & `emailByAccountId`), `workflow` (`RequestTypeTemplate.ADVANCE_PURCHASE` systemOnly, `WorkflowFacade`, chặn nộp trực tiếp qua `/requests`, `RequestDecided` hỗ trợ `CANCELLED`), và `asset` (`AssetFacade.createFromSource`).
  - Triển khai module `advance` (`vn.hrmpig.advance`) với 3 Flyway migrations (`V202612141700`..`1720`, RLS `app_company_visible`), cấu hình hạn quyết toán mặc định 15 ngày/công ty (`adv_settings`), sinh mã `TU-YYYY-NNNN` (`adv_code_counter`), vòng đời đề nghị → duyệt điều kiện → chi tiền → nộp chứng từ/quyết toán → trả về/xác nhận hoàn lại/chi bù → tạo tài sản từ dòng quyết toán, `AdvanceWorkflowListener`, `AdvanceMailer`, và `AdvanceDevSeed`.
- **Frontend**:
  - Thêm feature `frontend/src/features/advance/**` (`/advances`, `/advances/:id`) với tab "Chưa quyết toán", nhãn "Quá hạn", modal tạo đề nghị có cảnh báo chưa quyết toán, chi tiết + tiến trình duyệt, ghi đã chi, tải chứng từ + xem trước inline, nộp/trả về/xác nhận quyết toán, tạo tài sản điền sẵn từ dòng, cấu hình hạn quyết toán; cập nhật `router.tsx`, `navigation.ts`, `paths.ts`, `NewRequestPage.tsx`, `useAccess.ts`, i18n `vi.ts`/`en.ts`.
- **Kiểm thử & Độ phủ**:
  - `.agent/scripts/kit-run testcov` đạt 100% pass: backend `mvn verify` (gồm `AdvanceRulesTest`, `AdvanceIntegrationTest`, `DevSeedIntegrationTest`, `RequestTypeIntegrationTest`, `ModularityTest`, `ArchitectureTest`, JaCoCo ≥ 70%) và frontend Vitest (32 files, 168 tests, gồm `advance.test.tsx`, `paths.test.ts`, `layout.test.tsx`, c8 ≥ 70%).
  - `.agent/scripts/kit-run lint`, `typecheck`, `arch` (ArchUnit + depcruise 229 modules, 0 violations) đều xanh.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/advance.md`, `docs/modules/workflow.md`, `docs/modules/asset.md`, `docs/modules/identity.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts` |
| Security / personal data | n/a — dùng lại `AttachmentFacade` (magic bytes + ClamAV fail-closed), `CallerAccess` và RLS `app_company_visible` đã mô tả trong `docs/security/THREAT-MODEL.md`, không thêm trường PII mới |
| Glossary (`docs/GLOSSARY.md`) | n/a — thuật ngữ "Tạm ứng mua sắm" và "Quyết toán tạm ứng" đã có sẵn trong `docs/GLOSSARY.md` |
| Architecture / module boundaries | n/a — module `advance` và `allowedDependencies` đã khai báo sẵn trong `.agent/rules/project/modules.md` và được `ModularityTest` / `ArchitectureTest` kiểm chứng |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` (FR-69..FR-73 → `done`) |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | n/a — review không phát sinh BLOCKER/MAJOR |
| ADR | n/a — dùng lại `docs/adr/0022-tam-ung-mua-sam-dung-workflow-va-attachment.md` đã có |

## Risks / rollback notes

## Progress log
- 2026-12-14 19:24 — finished, PR to develop
- 2026-12-14 19:21 — checkpoint cp-9: Record post-merge review
- 2026-12-14 19:21 — Review: Post-merge review (develop incl. TASK-062/TASK-018): clean auto-merge, no migration version clash, schema.d.ts unchanged; fixed semantic clash in DevSeedIntegrationTest (advance requests excluded from per-status counts). BLOCKER 0 · MAJOR 0 · MINOR 0 — by agent [code 278ee76becc9]
- 2026-12-14 19:09 — checkpoint cp-8: Dev seed test excludes advance requests from per-status request counts after develop merge
- 2026-12-14 19:00 — finished, PR to develop
- 2026-12-14 18:56 — checkpoint cp-7: Record post-format review
- 2026-12-14 18:56 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — verified with testcov, arch, lint, typecheck (post-format) [code 0aa2331a9f8d]
- 2026-12-14 18:54 — checkpoint cp-6: Prettier format on advance.test.tsx
- 2026-12-14 17:45 — checkpoint cp-5: Finalize TASK-061 verify gates and QA matrix
- 2026-12-14 17:44 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — verified with testcov, arch, lint, typecheck [code 86c409f3124d]
- 2026-12-14 17:43 — checkpoint cp-4: Slice 5: DevSeedIntegrationTest, living docs, QA matrix, TASK-061 result
- 2026-12-14 17:33 — checkpoint cp-3: Slice 4: advance frontend UI, routing, i18n, and Vitest suite
- 2026-12-14 17:14 — checkpoint cp-2: Slice 2-3: advance module backend, workflow/asset integration, tests
- 2026-12-14 16:52 — checkpoint cp-1: Slice 1: identity ADVANCES, workflow ADVANCE_PURCHASE + WorkflowFacade, AssetFacade, migrations, OpenAPI + apigen
- 2026-12-14 16:44 — Plan approved by Tùng Nguyễn
- 2026-12-14 16:23 — started in worktree ../HRM-TASK-061 on feature/TASK-061-tam-ung-mua-sam-de-nghi-chi-quyet-toan-t (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-13 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
