---
title: Module identity — tài khoản, đăng nhập, vai trò và quyền
category: reference
status: draft
owner: backend
updated: 2026-12-18
---
# Module identity — tài khoản, đăng nhập, vai trò và quyền

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Đăng nhập bằng phiên máy chủ; tài khoản mời qua email rồi tự đặt mật khẩu; vai trò theo từng công ty với quyền và phạm vi
dữ liệu; cung cấp cho module khác "người gọi được làm gì, thấy tới đâu". Đã làm: US-10 (TASK-012), US-08, US-09 (TASK-015),
khoá lạc quan khi sửa vai trò (TASK-049), tài khoản mẫu cho dev (TASK-050), đổi mật khẩu, quản lý phiên, cảnh báo thiết bị lạ và tự khoá khi nghỉ việc (TASK-023, TASK-078).
Chưa làm: quên mật khẩu / đặt lại mật khẩu qua email, MFA (R-01).

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/identity/` (API công khai ở gốc package; `internal/{config,controller,service,repository,entity,dto}`) |
| Frontend | `frontend/src/features/identity/` (`/login`, `/activate`); `frontend/src/features/access/` (`/roles`, `/accounts`) |
| Migration | `V202612092200__identity_account.sql`, `V202612101500__iam_roles.sql`, `V202612111500__iam_one_role_per_company.sql`, `V202612181000__trim_employee_template_default_permissions.sql` |
| Test | `AuthIntegrationTest`, `AccessIntegrationTest`, `AccountIntegrationTest`, `PasswordChangeIntegrationTest`, `SessionManagementIntegrationTest`, `LoginAlertIntegrationTest`, `AccountDeactivationIntegrationTest`, `ReidentificationIntegrationTest`; ca kiểm thử `docs/qa/TASK-012.md`, `TASK-015.md`, `TASK-023.md`, `TASK-049.md`, `TASK-057.md`, `TASK-073.md`, `TASK-078.md`, `TASK-095.md` |

## Dữ liệu
Bảng `iam_account`, `iam_role`, `iam_role_permission`, `iam_role_assignment`, `iam_one_time_token`, `iam_known_device` — chi tiết cột, ERD:
[data-model](../architecture/data-model.md). `iam_account` không thuộc công ty nào (email duy nhất toàn hệ thống); vai trò
và gán vai trò thuộc một công ty, có RLS (ADR-0003).

| Ràng buộc | Cách làm | Lỗi trả về |
|---|---|---|
| Email tài khoản duy nhất (BR-04, US-09 AC3), so không phân biệt hoa thường | unique `lower(email)` (`uq_iam_account_email`) | 409 `EMAIL_EXISTS` |
| Tên vai trò duy nhất trong công ty, không phân biệt hoa thường | `RoleService.create/update` | 409 `ROLE_NAME_EXISTS` |
| Không xoá vai trò còn người giữ (US-08 AC3) | `RoleService.delete`; body có `accounts` (email người đang giữ) | 409 `ROLE_IN_USE` |
| Gán vai trò của công ty khác, hoặc đơn vị không thuộc công ty của vai trò | `RoleAssigner.assign` | 422 `INVALID_ASSIGNMENT` |
| Vai trò phạm vi UNIT phải kèm đơn vị gốc | `RoleAssigner.assign` | 422 `INVALID_ASSIGNMENT` |
| Sửa vai trò trên bản cũ | `version` (`StaleEdits.check`) | 409 |

Mỗi công ty có sẵn 4 vai trò mẫu (`RoleTemplate`, TASK-015 Q1), tạo cùng transaction với công ty (sự kiện `CompanyCreated`)
và bổ sung khi khởi động cho công ty có trước:

| Vai trò | Phạm vi | Xem nhạy cảm |
|---|---|---|
| Quản trị | COMPANY | có |
| HR | COMPANY | có |
| Quản lý | UNIT | không |
| Nhân viên | SELF | không |

Người dùng sửa các vai trò này hoặc tạo vai trò mới (không có "Nhân bản" — TASK-057); không có vai trò "cứng" nào khác ngoài quản trị hệ thống. Vai trò mẫu `Nhân viên` (`RoleTemplate.EMPLOYEE`, TASK-095) chỉ cấp mặc định 7 quyền tự phục vụ (`REQUESTS:VIEW/CREATE`, `ANNOUNCEMENTS:VIEW`, `ORGANIZATION:VIEW`, `ADVANCES:VIEW/CREATE`, `CALENDAR:VIEW`) để tránh lộ giao diện/API quản trị HR, chấm công hay công văn; migration `V202612181000` chỉ thu gọn các vai trò `EMPLOYEE` chưa từng bị quản trị chỉnh sửa (`version = 0`). Quản trị viên có thể tự do thêm hoặc gỡ bất kỳ quyền nào (kể cả gỡ hết `[]`) trên bất kỳ vai trò nào và gán/gỡ vai trò cho tài khoản; thay đổi có hiệu lực ngay trên phiên đang mở nhờ sự kiện `AccessChanged` xoá cache `ROLE_PERMISSIONS` và frontend tự làm mới `/auth/me`.

## Quyền và phạm vi dữ liệu (BR-02)
- `REQUESTS` = gửi / xem / duyệt đơn; `REQUEST_TYPES` = cấu hình loại đơn và luồng duyệt (TASK-026; mẫu HR có VIEW/CREATE/UPDATE/DELETE). `CALENDAR` = quản lý sự kiện công ty trên lịch (TASK-069; mẫu ADMIN đủ 5 action, HR có VIEW/CREATE/UPDATE/DELETE, MANAGER & EMPLOYEE có VIEW). `PRIVACY` = cấu hình thời hạn bút danh hoá (`PRIVACY:UPDATE`) và tra lại danh tính (`PRIVACY:VIEW` / `privacy.reidentify`, TASK-073) — tách khỏi `RoleTemplate.ADMIN`.
- **Tách biệt Quản trị dữ liệu & Quản trị hệ thống (`BR-43`, `SEC-18`, TASK-073):** `CallerAccess.canReidentify(companyId)` và `CallerAccess.can(companyId, Feature.PRIVACY, ...)` (cũng như `can()` ở frontend) luôn trả `false` khi `systemAdmin == true`; `RoleAssigner` và `RoleService` từ chối (`403 IDENTITY_PRIVILEGE_ESCALATION`) nếu gán vai trò chứa `Feature.PRIVACY` cho tài khoản `systemAdmin` hoặc thêm `Feature.PRIVACY` vào vai trò đang gán cho `systemAdmin`.
- **Quyền** = `FEATURE:ACTION` (`Feature` × `Action`: VIEW, CREATE, UPDATE, DELETE, APPROVE), cộng `SENSITIVE:VIEW` khi vai trò
  có cờ xem nhạy cảm (BR-03). Quyền **luôn tính theo từng công ty**: `CallerAccess.can(companyId, feature, action)`.
- **Một vai trò mỗi công ty** (BR-02, TASK-057): unique index `uq_iam_role_assignment_company (account_id, company_id)`.
  Người làm cho nhiều công ty có một vai trò ở từng công ty; giao diện đọc quyền của **công ty đang làm việc** (header,
  `features/workspace`), `/auth/me` trả `companies[].permissions` theo từng công ty.
- **Phạm vi dữ liệu** = SELF < UNIT (đơn vị gán và mọi đơn vị con) < COMPANY < GROUP; vai trò ở nhiều công ty → hợp các phạm vi
  (`DataScopes.union`). Kiểm bằng `CallerAccess.reaches(companyId, unitId, ownerAccountId)`.
- **Quyền và phạm vi là hai trục riêng**: vai trò GROUP mở rộng phạm vi đọc ra mọi công ty, nhưng **không** mang quyền sang
  công ty chưa được giao quyền (LESSONS 2026-12-10).
- **Quản trị hệ thống** (`systemAdmin`) làm được mọi thứ trong tập đoàn; tài khoản đầu tiên tạo từ `ADMIN_EMAIL` +
  `ADMIN_INITIAL_PASSWORD` khi chưa có tài khoản nào (`AdminSeeder`), code không chứa mật khẩu mặc định.
- **Không leo thang quyền** (`RoleGuard`, TASK-015 AC7): người không phải quản trị hệ thống chỉ quản lý người dùng ở công ty
  mình có `USERS:*`; chỉ cấp (hoặc sửa vai trò cấp) những gì mình đang có ở chính công ty đó, trong đơn vị của mình; không
  cấp phạm vi GROUP; không sửa tài khoản của chính mình; chỉ khoá/mở/gán lại/gửi lời mời cho tài khoản mà **mọi** quyền nó
  giữ, ở **mọi** công ty, nằm trong quyền của mình → nếu không: 403 `PRIVILEGE_ESCALATION`.

Quyền được tính lại **mỗi request** (`AccountAccessFilter`): đổi vai trò có hiệu lực ngay, không cần đăng nhập lại. Bản tính
sẵn nằm trong cache `role-permissions`, xoá khi có `AccessChanged` (vai trò, gán vai trò, trạng thái tài khoản) hoặc
`UnitTreeChanged` (cây đơn vị đổi thì phạm vi UNIT đổi). Trạng thái tài khoản đọc thẳng từ DB mỗi request, không qua cache.

## Đăng nhập và phiên (US-10, ADR-0004, ADR-0013)
- Phiên máy chủ lưu Redis (Spring Session); CSRF dạng cookie → header cho SPA (`GET /api/v1/auth/csrf` lấy cookie).
- Đăng nhập thành công đổi session id (chống session fixation). Sai email hay sai mật khẩu đều trả cùng một lỗi 401
  `BAD_CREDENTIALS`; email không tồn tại vẫn chạy so hash giả để thời gian trả lời như nhau.
- Sai 5 lần liên tiếp → khoá tạm 15 phút, 401 `ACCOUNT_LOCKED`; bộ đếm cập nhật dưới khoá dòng (LESSONS 2026-12-09).
- Mật khẩu băm Argon2id (`shared/crypto/PasswordHashingConfig`), dài 10–128 ký tự, không nằm trong ~10.000 mật khẩu phổ
  biến (`PasswordPolicy`, tệp `identity/common-passwords.txt` từ SecLists — MIT, so không phân biệt hoa thường), áp cho
  cả kích hoạt và đổi mật khẩu (BR-39, TASK-023). Từ chối → 400 `WEAK_PASSWORD` kèm `reason` `TOO_SHORT|TOO_LONG|COMMON|SAME_AS_CURRENT`.
- Dev chạy http: đặt `APP_COOKIE_SECURE=false`, nếu không trình duyệt không giữ phiên (LESSONS 2026-12-10).

## Đổi mật khẩu, phiên, thiết bị lạ (US-49, BR-39, BR-40, TASK-023)
- **Kho phiên có chỉ mục** (`spring.session.data.redis.repository-type: indexed`, namespace `hrm:session`): lúc đăng nhập
  `AccountSessions.register` ghi id tài khoản vào chỉ mục principal, IP và User-Agent vào phiên. Nhờ đó tra/xoá được mọi
  phiên của một tài khoản. Ra ngoài một phiên chỉ có **handle** = 32 ký tự hex đầu của SHA-256 id phiên, không bao giờ trả id thật.
- **Đổi mật khẩu** `POST /auth/password`: mật khẩu hiện tại sai → 400 `WRONG_PASSWORD`, tính vào bộ đếm khoá tạm như đăng nhập
  sai. Đúng → băm mới, xoá mọi phiên khác **trước**, rồi `changeSessionId()` cho phiên này (Spring Session chỉ lưu id mới khi
  request kết thúc — làm ngược lại sẽ xoá nhầm phiên hiện tại). Đồng thời phát `PasswordChanged` → `LoginAlertMailer` gửi email
  thông báo sau commit (thời điểm giờ VN, link `/me/sessions`; lỗi SMTP chỉ ghi log WARN, không làm fail đổi mật khẩu — `TASK-078`).
- **Phiên của tôi**: `GET /auth/sessions` (trình duyệt/HĐH tách bằng `UserAgents`, IP, lúc đăng nhập, hoạt động cuối,
  `current`), `DELETE /auth/sessions/{handle}` (404 nếu không phải phiên của mình). Quản trị: `POST /accounts/{id}/sessions/revoke`
  (cùng quyền với khoá tài khoản).
- **Thiết bị lạ**: cookie `HRM_DEVICE` (32 byte ngẫu nhiên, HttpOnly, SameSite=Lax, path `/api/v1/auth`, 1 năm; Secure theo
  `server.servlet.session.cookie.secure`). Bảng `iam_known_device` chỉ lưu SHA-256. Đăng nhập đúng từ trình duyệt không khớp →
  thêm thiết bị; nếu tài khoản **đã có** thiết bị khác thì phát `NewDeviceLogin` → `LoginAlertMailer` gửi email (thời điểm giờ VN,
  IP, trình duyệt, link `/me/sessions`). Lần đăng nhập đầu tiên không gửi. Lỗi SMTP chỉ ghi log WARN, không thử lại, không chặn đăng nhập.

## Khoá khi nghỉ việc (US-50, BR-41, TASK-023)
- employee ghi nhận ngày làm việc cuối → gọi `IdentityFacade.scheduleDeactivation(accountId, lastDay)` (cùng transaction) →
  `iam_account.deactivate_after`. Huỷ nghỉ việc gọi lại với `null`. Khi tạo tài khoản (`AccountService`), `identity` tra SPI
  `EmployeeLeavingLookup` (do `employee` cài đặt): nếu hồ sơ đã nghỉ (`TERMINATED` hoặc `leavingOn < hôm nay`) → từ chối
  422 `IDENTITY_EMPLOYEE_LEFT`; nếu có `leavingOn` (hôm nay/tương lai) → gán sẵn `deactivate_after = leavingOn` (`TASK-078`).
  `ActivationService` cũng chặn kích hoạt nếu tài khoản đã quá hạn nghỉ (`403 ACCOUNT_DEACTIVATED`).
- `Account.isActiveOn(today)` (giờ VN, `Dates.today`): `ACTIVE` và chưa qua `deactivate_after`. Dùng ở đăng nhập và kiểm mỗi
  request (`AccessService.isActive`) → từ 00:00 ngày hôm sau tài khoản đã bị chặn dù job chưa chạy.
- Job `AccountDeactivationScheduler` 00:05 giờ VN (`app.identity.deactivation-cron`): tài khoản `ACTIVE` quá hạn → `DISABLED`,
  `disabled_reason = LEFT`, xoá mọi phiên; chạy lại không đổi gì.
- Đăng nhập: mật khẩu **đúng** + đã nghỉ → 403 `ACCOUNT_DEACTIVATED` "Tài khoản không còn hiệu lực"; sai mật khẩu vẫn 401
  `BAD_CREDENTIALS` (không lộ trạng thái cho người không biết mật khẩu).
- "Mở khoá" xoá cả `deactivate_after` và `disabled_reason` (nhận lại người cũ, Q5). Danh sách tài khoản trả `disabledReason`,
  `deactivateAfter` → UI hiện "Đã khoá (nghỉ việc)".

## Vòng đời tài khoản (US-09)
`PENDING` (được mời) → `ACTIVE` (đặt mật khẩu từ link) → `DISABLED` (bị khoá) → mở khoá về `ACTIVE`, hoặc về `PENDING`
nếu chưa từng kích hoạt. Chỉ `ACTIVE` đăng nhập được.
- **Mời:** tạo tài khoản kèm vai trò → sự kiện `AccountInvited` (outbox, ADR-0005) chỉ mang id; listener `InvitationMailer`
  sinh token khi gửi, nên token thô không bao giờ nằm trong outbox (LESSONS 2026-12-10). Gửi lỗi (SMTP) → rollback token, sự
  kiện ở lại outbox, thử lại theo `OutboxRetryConfig`.
- **Link kích hoạt:** 32 byte ngẫu nhiên, DB chỉ lưu SHA-256, dùng một lần, sống 72 giờ; gửi lời mời mới thu hồi link cũ.
  Link sai, đã dùng hay hết hạn đều trả cùng 400 `TOKEN_INVALID`.
- **Khoá:** phiên của tài khoản bị khoá kết thúc ở request kế tiếp (401), dù quyền còn trong cache.

## API
Hợp đồng: tag `identity` (đăng nhập, kích hoạt) và `access` (tài khoản, vai trò) trong [openapi.yaml](../api/openapi.yaml).

| Endpoint | Quyền |
|---|---|
| `GET /api/v1/auth/csrf`, `POST /api/v1/auth/login`, `POST /api/v1/auth/activate` | không cần đăng nhập |
| `POST /api/v1/auth/logout`, `GET /api/v1/auth/me` (id, email, quản trị hệ thống, quyền theo từng công ty `companies[]`; trường `permissions` giữ deprecated tới 2027-03-31, phạm vi) | đã đăng nhập |
| `GET /api/v1/companies/{companyId}/accounts` | `USERS:VIEW` ở công ty đó; mỗi dòng kèm vai trò ở công ty đó (quản trị hệ thống: mọi tài khoản, `role` null nếu chưa có) |
| `POST /api/v1/companies/{companyId}/accounts` | `USERS:CREATE` ở công ty đó + quy tắc không leo thang; đúng một vai trò thuộc công ty đó (422 `IDENTITY_INVALID_ASSIGNMENT` nếu khác công ty) |
| `PUT`/`DELETE /api/v1/accounts/{id}/companies/{companyId}/role` | `USERS:UPDATE` + `RoleGuard.checkCovers`; vai trò phải thuộc `companyId` (422 `IDENTITY_INVALID_ASSIGNMENT`); vai trò ở công ty khác giữ nguyên |
| `GET`/`POST /api/v1/accounts`, `PUT /api/v1/accounts/{id}/assignments` *(deprecated, sunset 2027-03-31)* | giữ tương thích ngược cho phiên cũ (`oasdiff`), vẫn bắt buộc tối đa 1 vai trò mỗi công ty (`RoleAssigner`) |
| `POST …/{id}/lock`, `…/unlock`, `…/invitation`, `…/sessions/revoke` | `USERS:UPDATE` + `RoleGuard.checkCovers` |
| `POST /api/v1/auth/password`, `GET /api/v1/auth/sessions`, `DELETE /api/v1/auth/sessions/{handle}` | đã đăng nhập; chỉ phiên của chính mình |
| `GET /api/v1/companies/{companyId}/roles` | `USERS:VIEW`; công ty không thấy → 404 |
| `POST /api/v1/companies/{companyId}/roles` | `USERS:CREATE` ở công ty đó + không leo thang |
| `PUT /api/v1/roles/{id}` | `USERS:UPDATE` + không leo thang + `version` |
| `DELETE /api/v1/roles/{id}` | `USERS:DELETE` |

`@PreAuthorize` chỉ là lớp ngoài (có quyền ở **một** công ty nào đó); kiểm thật theo công ty nằm trong service (`RoleGuard`).

## API cho module khác
- `CurrentAccess.get()` → `CallerAccess` (quyền theo công ty, phạm vi, `systemAdmin`): module nghiệp vụ dùng cái này để kiểm
  quyền, không đọc `SecurityContext` trực tiếp.
- `IdentityFacade.accountIdByEmail(email)`.
- `IdentityFacade.companyApprovers(companyId)`: tài khoản đang hoạt động có `REQUESTS:APPROVE` với vai trò phạm vi
  COMPANY hoặc GROUP trong công ty — "HR công ty" của luồng duyệt (TASK-026 Q3, [workflow](workflow.md)).
- `IdentityFacade.companyAdvanceHrEmails(companyId)` và `emailByAccountId(accountId)`: phục vụ gửi email thông báo tạm ứng cho HR công ty và người đề nghị (TASK-061, [advance](advance.md)).
- Sự kiện `AccountCreated(accountId, email)`: employee gắn hồ sơ cùng email ([employee](employee.md)).
- `IdentityFacade.scheduleDeactivation(accountId, lastDay | null)` và `deactivateForLeaving(accountId)`: employee đặt/huỷ ngày khoá khi ghi nhận/huỷ nghỉ việc hoặc khi liên kết tài khoản (`TASK-023`, `TASK-078`).
- SPI `EmployeeLeavingLookup`: `employee` cài đặt để `AccountService` kiểm tra trạng thái nghỉ việc theo email trước khi tạo tài khoản (`TASK-078`).
- `SessionTenantResolver` cài `TenantResolver` của shared: ngữ cảnh công ty lấy từ phiên, không truy vấn DB.

## Liên quan module khác
- organization: công ty hiển thị, cây đơn vị (`unitSubtree` cho phạm vi UNIT), sự kiện `CompanyCreated`, `UnitTreeChanged`.
- shared: tenant context và RLS, cache, mã hoá mật khẩu, outbox, dữ liệu mẫu dev (`DevSeedRunner` chạy mọi `DevSeedStep`
  với quyền của quản trị hệ thống cũ nhất).

## Điểm dễ sai
- Kiểm quyền theo công ty của **bản ghi**, không dùng tập quyền gộp mọi công ty (LESSONS 2026-12-10, TASK-015 BLOCKER).
- Phạm vi GROUP không phải quyền (TASK-017 BLOCKER): test chéo công ty cho mỗi endpoint mới.
- Đọc toàn tập đoàn (vd. tính quyền của một tài khoản) phải chạy transaction mới với ngữ cảnh cả tập đoàn
  (`AccessService.load`, `REQUIRES_NEW`): RLS gắn vào connection lúc lấy.
- Bí mật (token, mật khẩu) không đi qua sự kiện outbox; sự kiện chỉ mang id.
- Property Spring Session là `spring.session.data.redis.*` (Boot 4); `spring.session.redis.*` cũ bị bỏ qua lặng lẽ → namespace
  về mặc định (TASK-023).
- Ngày "đã nghỉ" luôn tính theo giờ VN (`Dates.today`), không theo múi giờ máy chủ.
- SPA: đăng nhập chỉ xong khi đã tải lại `GET /auth/me` vào cache (`useLogin`): cache có thể còn `null` từ lần 401 / đăng
  xuất và không ai theo dõi nó ở trang đăng nhập; `/auth/me` vẫn 401 sau 204 (cookie bị bỏ, vd. cookie Secure qua http) →
  báo "Không đăng nhập được", không lặng lẽ quay lại `/login` (TASK-056).
