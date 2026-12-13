---
id: ADR-0022
title: Module advance cho tạm ứng mua sắm, duyệt qua loại đơn workflow
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-13
task: TASK-059
---
# ADR-0022: Module advance cho tạm ứng mua sắm, duyệt qua loại đơn workflow

## Context
Người dùng (2026-12-13) thêm nghiệp vụ tạm ứng mua sắm: đề nghị → duyệt → HR chi → quyết toán kèm chứng từ → hoàn lại / chi bù
(US-54, US-55, BR-45). Đồng thời tài sản (US-37, US-39) làm theo luồng đơn giản, và một dòng quyết toán có thể tạo ra tài sản.

Code hiện có:
- `workflow` đã có loại đơn cấu hình được, luồng duyệt có điều kiện và người duyệt tính theo cây đơn vị (ADR-0021). Module này chỉ
  công bố sự kiện `RequestSubmitted`, `RequestDecided` (mang id, ADR-0005) và port do module khác cài (`LeaveBalancePort`, `PeriodLockPort`).
  Các loại đơn mẫu nằm ở `RequestTypeTemplate`, trường có `systemKey` thì HR không xoá được.
- Trường kiểu `FILE` của đơn chưa nhận file (`RequestRules.parseField`: "Files cannot be attached yet").
- Lưu file (Garage S3) và quét virus nằm trong `document` (`FileStoragePort`, internal) — module khác chưa dùng được.

Cần quyết: tạm ứng nằm ở đâu, duyệt bằng gì, file chứng từ và ảnh tài sản lưu thế nào.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| A. Module mới `advance` có form riêng; khi gửi thì gọi `workflow` tạo đơn loại mẫu `ADVANCE_PURCHASE` (trường hệ thống `amount`, `category`, `purpose`); nghe `RequestDecided` để chuyển trạng thái. Chi, quyết toán, chứng từ do `advance` sở hữu | Dùng lại luồng duyệt có điều kiện theo số tiền; dữ liệu tiền có kiểu rõ ràng; trạng thái sau duyệt (chi, quyết toán) không làm phình `workflow` | Phải thêm một API công khai cho `workflow` (gửi đơn hệ thống + đọc trạng thái) | M |
| B. Chỉ là một loại đơn trong `workflow`, thêm trạng thái chi/quyết toán vào đơn | Không thêm module | Đơn từ mang nghiệp vụ tiền, chứng từ, chênh lệch — sai ranh giới; mọi loại đơn gánh trạng thái thừa | M, nợ kỹ thuật lớn |
| C. `advance` tự làm luồng duyệt đơn giản (một bước HR) | Độc lập hoàn toàn | Viết lại logic duyệt, mất điều kiện theo số tiền, uỷ quyền (TASK-030) không áp dụng | M, trùng lặp |

## Decision
Chọn **A**.
- Module `advance` (`backend/src/main/java/vn/hrmpig/advance/`, `frontend/src/features/advance`), được phụ thuộc: shared, audit,
  organization, identity, employee, workflow, document, asset.
- `workflow` công bố `WorkflowFacade.submitSystemRequest(template, values, submitter)` và loại đơn mẫu `ADVANCE_PURCHASE`;
  `advance` nghe `RequestDecided` (APPROVED → Chờ chi, REJECTED → Từ chối). `workflow` không biết gì về tạm ứng.
- `document` công bố `AttachmentFacade` (lưu file đã quét virus, đọc, xoá theo id, chủ sở hữu là module gọi) dùng chung cho
  ảnh tài sản và chứng từ quyết toán; `FileStoragePort` vẫn internal.
- `asset` công bố `AssetFacade` (tạo tài sản từ nguồn ngoài, tài sản đang giữ của nhân viên — US-47 dùng sau).

## Consequences
- (+) Điều kiện duyệt theo số tiền, người duyệt theo cây đơn vị, uỷ quyền và nhắc quá hạn (TASK-030) áp dụng cho tạm ứng mà không viết lại.
- (+) `AttachmentFacade` mở đường cho trường FILE của đơn và công văn (M2) dùng cùng một chỗ lưu.
- (−) Thêm 2 API công khai (`WorkflowFacade`, `AttachmentFacade`) phải giữ ổn định; `modules.md` thêm dòng `advance`,
  `asset` thêm phụ thuộc `document`.
- Việc kéo theo: TASK-060 (tài sản, dựng `AttachmentFacade`, `AssetFacade`), TASK-061 (tạm ứng, dựng `WorkflowFacade`).

## Enforcement
Spring Modulith `ApplicationModules.verify()` (ModularityTest): `allowedDependencies` trong `package-info.java` của `advance`, `asset`
khớp bảng `.agent/rules/project/modules.md`.
