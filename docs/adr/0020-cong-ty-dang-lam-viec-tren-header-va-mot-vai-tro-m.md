---
id: ADR-0020
title: Công ty đang làm việc trên header và một vai trò mỗi công ty
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-11
task: TASK-057
---
# ADR-0020: Công ty đang làm việc trên header và một vai trò mỗi công ty

## Context
Tập đoàn có nhiều công ty; quyền luôn tính theo từng công ty (`CallerAccess.can(companyId, …)`, BR-02). Trước TASK-057:
- một tài khoản giữ được nhiều vai trò, kể cả nhiều vai trò trong cùng một công ty (quyền = hợp các vai trò), và hộp
  "Đổi vai trò" cho thêm nhiều dòng công ty × vai trò. Người dùng thấy cách này dễ sai và khó hiểu;
- mỗi trang (Cơ cấu tổ chức, Nhân sự, Vai trò) có ô chọn công ty riêng, còn Tài khoản liệt kê mọi công ty;
- menu và nút đọc tập quyền gộp của mọi công ty, nên có thể hiện nút mà backend từ chối ở công ty đang xem.

Người dùng quyết định (2026-12-11): một vai trò mỗi công ty, và chọn công ty làm việc một lần trên header.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| A. Một vai trò mỗi công ty + công ty đang làm việc trên header (chọn) | Đúng cách người dùng nghĩ: "tôi đang làm cho công ty X với vai trò Y"; một nguồn sự thật cho mọi trang; nút khớp quyền backend | Đổi hợp đồng `/auth/me`, `/accounts`; người làm nhiều công ty phải chuyển công ty để làm việc ở công ty kia | M (TASK-057) |
| B. Một vai trò duy nhất cho mỗi tài khoản | Đơn giản nhất | Người làm cho cả PIG và FEED không có vai trò riêng ở từng nơi; phải dựa vào vai trò phạm vi tập đoàn | M |
| C. Giữ nhiều vai trò, chỉ thêm ô công ty trên header | Ít đổi backend | Vẫn còn lỗi logic khi một người có hai vai trò cùng công ty | S |
| D. Gửi công ty đang làm việc trong header HTTP để backend giới hạn mọi API | Backend biết ngữ cảnh | Nguồn sự thật thứ hai bên cạnh `companyId` trên đường dẫn/query, không thêm an toàn | M |

## Decision
Mỗi tài khoản có tối đa một vai trò trong mỗi công ty (unique index `(account_id, company_id)`; API
`PUT|DELETE /accounts/{id}/companies/{companyId}/role`). Frontend có "công ty đang làm việc" chọn trên header
(`features/workspace`); mọi trang theo công ty và mọi kiểm tra quyền ở giao diện dùng công ty này; `/auth/me` trả quyền
theo từng công ty. Backend giữ nguyên cách kiểm quyền theo `companyId` của từng request.

## Consequences
- Tốt: hộp sửa tài khoản chỉ một ô vai trò; không còn quyền "gộp" khó đoán; nút ẩn/hiện khớp quyền thật.
- Xấu: client cũ (bundle trước TASK-057) không đọc được `/auth/me` mới → nginx gửi `Cache-Control: no-cache` cho `index.html`.
- Theo sau: người không phải quản trị hệ thống thêm tài khoản đã có ở công ty khác vào công ty mình → TASK-023; báo cáo hợp
  nhất nhiều công ty → TASK-025.

## Enforcement
- DB: unique index `uq_iam_role_assignment_company` (test `AccountIntegrationTest::databaseKeepsOneRolePerCompany`).
- API: vai trò phải thuộc công ty trên đường dẫn (`refusesRoleOfAnotherCompany`).
- Frontend: `can(me, companyId, authority)` bắt buộc truyền công ty (TypeScript); `features/workspace` không import trang
  (dependency-cruiser + kiểm chunk khi build).
