---
id: TASK-095
title: Thu gọn quyền mặc định vai trò Nhân viên và đảm bảo cấp/gỡ quyền động
status: review
type: bugfix
priority: P1
tags: [identity, rbac, navigation, frontend, backend]
size: S
template: 4
goal_ref: G1
change:
depends_on: []
assignee:
branch: bugfix/TASK-095-thu-gon-quyen-mac-dinh-vai-tro-nhan-vien
worktree: ../HRM-TASK-095
issue:
created: 2026-12-18
plan_approved:
started: 2026-12-18
done:
---
# TASK-095 — Thu gọn quyền mặc định vai trò Nhân viên và đảm bảo cấp/gỡ quyền động

## 1. Understand
Source: Yêu cầu trực tiếp của người dùng (Tùng Nguyễn, 2026-12-18) — phản ánh khi đăng nhập tài khoản nhân viên seed (`nhanvien.pig@hrm.local`) thấy nhiều mục giao diện quản trị HR/chấm công/văn thư thừa không nên hiện mặc định, đồng thời yêu cầu cơ chế phân quyền động phải đảm bảo quản trị có thể cấp thêm hoặc gỡ bỏ bất kỳ quyền nào cho bất kỳ tài khoản/nhóm quyền nào mà UI và API đều phản hồi đúng quyền thực tế.

Sự thật đã đo/đọc trực tiếp từ mã nguồn:
- `backend/src/main/java/vn/hrmpig/identity/internal/entity/RoleTemplate.java` (`employee()`, dòng 118–134) đang cấp mặc định 14 quyền, trong đó có 7 quyền quản trị/nghiệp vụ thừa với nhân viên thường: `EMPLOYEES:VIEW`, `ATTENDANCE:VIEW`, `ATTENDANCE:CREATE`, `DOCUMENTS:VIEW`, `ONBOARDING:VIEW`, `CORRESPONDENCE:VIEW`, `CORRESPONDENCE:CREATE`.
- Các endpoint tự phục vụ cá nhân (`/api/v1/employees/me` trong `EmployeeQueries.me`, `/api/v1/attendance/punches` trong `WebPunchService`, `/api/v1/attendance/my-calendar` trong `MyAttendanceService`, `/api/v1/timesheets/mine` trong `TimesheetService.mine`, `/api/v1/companies/{c}/document-folders` trong `DocumentFolderService`) **không cần** các quyền nói trên; riêng `DocumentFolderService` phân quyền theo ACL thư mục (`US-26`).
- `frontend/src/app/navigation.ts` đặt `paths.documentLibrary` (`/library-documents`) trong nhóm `Nhân sự` với `authority: 'DOCUMENTS:VIEW'` và đặt `paths.requests` với `authority: 'REQUESTS:CREATE'` (không nhận `REQUESTS:VIEW`).
- `frontend/src/features/access/api/useAccess.ts` chưa invalidate `identityKeys.me()` khi sửa vai trò hoặc gán/gỡ vai trò tài khoản.
- `RoleTemplateService` chỉ tạo 4 vai trò mẫu khi công ty chưa có vai trò (`!roles.existsByCompanyId(companyId)`), nên các DB đã seed trước đó cần migration an toàn chỉ thu gọn vai trò `template_code = 'EMPLOYEE'` chưa từng bị quản trị chỉnh sửa (`version = 0`).

## 2. Clarifications
- [x] Actor & permission — Quản trị hệ thống (`systemAdmin`) và quản trị công ty (`USERS:*`) có quyền thêm/sửa/xoá vai trò, cấp/gỡ từng quyền hoặc toàn bộ quyền cho bất kỳ vai trò nào và gán/gỡ vai trò cho tài khoản trong phạm vi được phép (`BR-02`, `BR-43`). Nhân viên mặc định chỉ giữ quyền tự phục vụ (`REQUESTS:VIEW/CREATE`, `ANNOUNCEMENTS:VIEW`, `ORGANIZATION:VIEW`, `ADVANCES:VIEW/CREATE`, `CALENDAR:VIEW`).
- [x] Data & validation — `RoleRequest.permissions` nhận danh sách từ 0 đến 100 phần tử (`[]` hợp lệ khi gỡ toàn bộ quyền); migration chỉ đụng `iam_role` có `template_code = 'EMPLOYEE' AND version = 0` để không bao giờ ghi đè cấu hình do người vận hành đã sửa.
- [x] Edge cases — Vai trò có 0 quyền (`permissions = []`); tài khoản bị gỡ vai trò khỏi công ty rồi được gán lại; thay đổi quyền có hiệu lực ngay trên session đang đăng nhập nhờ `AccessChanged` → `@CacheEvict(ROLE_PERMISSIONS, allEntries = true)` và `AccountAccessRefresher`; FE invalidate `identityKeys.me()` sau mutation vai trò/tài khoản.
- [x] Errors — Người dùng không có quyền chức năng nhận `403 COMMON_FORBIDDEN` từ API và không thấy mục menu tương ứng trên sidebar; khi được cấp quyền lại nhận `200`/`201` và menu xuất hiện lại ngay sau khi tải `/auth/me`.
- [x] Numbers — Vai trò `EMPLOYEE` mặc định từ 14 xuống 7 quyền; không thêm truy vấn hay tải mới vào luồng đăng nhập/menu.
- [x] State — Không đổi state machine; giữ nguyên nguyên tắc tách `Feature.PRIVACY` khỏi `systemAdmin` (`BR-43`) và cấm tự leo thang quyền (`BR-02`).
- [x] Integrations — n/a: chỉ trong nội bộ module `identity` và điều hướng frontend, không gọi dịch vụ ngoài.
- [x] Scope — Không cứng hoá ẩn menu theo `scope === SELF` (để khi quản trị cấp thêm quyền cho vai trò `SELF` hoặc vai trò tuỳ chỉnh, người dùng vẫn thấy giao diện và gọi được API bình thường); không thay đổi API contract OpenAPI.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Có giữ khả năng quản trị cấp/gỡ quyền động cho mọi tài khoản và nhóm quyền (kể cả thêm quyền cho nhân viên) thay vì khoá cứng theo `SELF` không? | Có — nhân viên nếu được quản trị gán thêm quyền phải thao tác được chức năng/API đó; chỉ cần đảm bảo có thể set và gỡ quyền cho bất cứ ai, nhóm quyền nào. | Tùng Nguyễn, 2026-12-18 |

## Acceptance criteria
- [x] AC1 — Given một công ty mới hoặc cơ sở dữ liệu đã seed có vai trò mẫu `Nhân viên` chưa bị chỉnh sửa (`version = 0`) When khởi tạo vai trò mẫu hoặc chạy migration Then vai trò `Nhân viên` chỉ chứa đúng 7 quyền tự phục vụ (`REQUESTS:VIEW`, `REQUESTS:CREATE`, `ANNOUNCEMENTS:VIEW`, `ORGANIZATION:VIEW`, `ADVANCES:VIEW`, `ADVANCES:CREATE`, `CALENDAR:VIEW`) và API quản trị HR/chấm công/giấy tờ/checklist/công văn trả về `403`.
- [x] AC2 — Given nhân viên mặc định đăng nhập giao diện web When `visibleMenu` dựng menu theo `/auth/me` Then các nhóm quản trị `Nhân sự`, `Chấm công`, `Lương`, `Phân quyền`, `Báo cáo`, `Hệ thống` và các mục công văn bị ẩn, trong khi nhóm `Cá nhân`, `Đơn từ → Đơn của tôi`, `Văn phòng` (`Đề nghị tạm ứng`, `Lịch`, `Đặt phòng họp`, `Kho tài liệu công ty`) và `Tổ chức` (`Danh bạ nội bộ`, `Sơ đồ tổ chức`) vẫn hiển thị đầy đủ.
- [x] AC3 — Given quản trị viên sửa vai trò (kể cả vai trò mẫu `Nhân viên` hay vai trò tuỳ chỉnh) để cấp thêm quyền (ví dụ `EMPLOYEES:VIEW`, `ATTENDANCE:VIEW`, `DOCUMENTS:VIEW`, `ONBOARDING:VIEW`, `CORRESPONDENCE:VIEW/CREATE`) hoặc gán vai trò mới cho tài khoản When nhân viên tải `/auth/me` và gọi API tương ứng Then quyền mới có hiệu lực ngay (menu tương ứng xuất hiện và API trả `200`/`201` theo đúng phạm vi vai trò).
- [x] AC4 — Given quản trị viên gỡ từng quyền, gỡ toàn bộ quyền (`permissions = []`) khỏi vai trò, hoặc gỡ vai trò khỏi tài khoản trong công ty When nhân viên tải `/auth/me` và gọi API tương ứng Then quyền bị thu hồi ngay (menu tương ứng biến mất, API trả `403`), và quản trị viên có thể gán lại vai trò bất kỳ cho tài khoản đó.
- [x] AC5 — Given quản trị viên đã chỉnh sửa vai trò `Nhân viên` (`version > 0`) trước khi chạy migration Then migration thu gọn quyền mặc định không xoá các quyền đã tuỳ chỉnh đó.

## Out of scope
- Không thay đổi đặc tả OpenAPI, không thêm `Feature`/`Action` mới, không chỉnh cấu trúc `RoleScope` hoặc khoá cứng ẩn menu theo `RoleScope.SELF`.
- Không thay đổi nguyên tắc bảo mật hiện hành: tách `PRIVACY` khỏi `systemAdmin` (`BR-43`) và chống leo thang quyền (`BR-02`, `TASK-015 AC7`).

## 3. Solution
### Approach
1. **Backend — `RoleTemplate.employee()`** (`backend/src/main/java/vn/hrmpig/identity/internal/entity/RoleTemplate.java`):
   - Thu gọn tập quyền mặc định của `EMPLOYEE` từ 14 xuống 7 quyền tự phục vụ (`REQUESTS:VIEW`, `REQUESTS:CREATE`, `ANNOUNCEMENTS:VIEW`, `ORGANIZATION:VIEW`, `ADVANCES:VIEW`, `ADVANCES:CREATE`, `CALENDAR:VIEW`).
   - Giữ nguyên toàn bộ cơ chế phân quyền động ở `RoleService`, `AccountService`, `RoleAssigner`, `AccessService` (`@CacheEvict` sau `AccessChanged`) để quản trị có thể thêm/gỡ bất kỳ quyền nào (kể cả `[]`) cho mọi nhóm quyền và tài khoản.
2. **Backend — Migration an toàn cho DB hiện có** (`backend/src/main/resources/db/migration/V202612181000__trim_employee_template_default_permissions.sql`):
   - Xoá đúng 7 quyền thừa (`EMPLOYEES:VIEW`, `ATTENDANCE:VIEW`, `ATTENDANCE:CREATE`, `DOCUMENTS:VIEW`, `ONBOARDING:VIEW`, `CORRESPONDENCE:VIEW`, `CORRESPONDENCE:CREATE`) khỏi `iam_role_permission` chỉ trên các hàng `iam_role` có `template_code = 'EMPLOYEE' AND version = 0` (chưa từng được người vận hành chỉnh sửa).
3. **Frontend — Điều hướng thuần theo quyền & đồng bộ cache** (`frontend/src/app/navigation.ts`, `frontend/src/features/identity/index.ts`, `frontend/src/features/access/api/useAccess.ts`):
   - Chuyển `paths.documentLibrary` (`/library-documents`, `Kho tài liệu công ty`) sang nhóm `office` (`Văn phòng`) và bỏ `authority: 'DOCUMENTS:VIEW'` vì backend `DocumentFolderService` đã kiểm soát hiển thị theo ACL thư mục (`US-26`), giúp nhân viên mặc định không còn thấy nhóm `Nhân sự` nhưng vẫn đọc được tài liệu công ty được chia sẻ.
   - Đổi `paths.requests` sang `canShow: (me, companyId) => can(me, companyId, 'REQUESTS:VIEW') || can(me, companyId, 'REQUESTS:CREATE')` để cấp chỉ `REQUESTS:VIEW` cũng thấy màn hình đơn từ và gỡ cả hai thì ẩn hẳn.
   - Không khoá menu theo `scope === SELF`: bất kỳ quyền nào được quản trị cấp thêm đều lập tức mở menu tương ứng; bất kỳ quyền nào bị gỡ đều lập tức ẩn menu.
   - Export `identityKeys` qua `frontend/src/features/identity/index.ts` và invalidate `identityKeys.me()` trong `useChangeRole` và `useChangeAccount` (`useAccess.ts`).
4. **Cập nhật test tích hợp & tài liệu sống**:
   - Bổ sung test TDD chứng minh AC1–AC5 trong `AccessIntegrationTest`, `layout.test.tsx`, `access.test.tsx`.
   - Cập nhật các test tích hợp cũ từng mượn vai trò mẫu `Nhân viên` cho hành vi cần quyền đặc thù (`LeaveIntegrationTest`, `AttendanceScheduleIntegrationTest`, `CorrespondenceIncomingIntegrationTest`, `CorrespondenceOutgoingIntegrationTest`) để kiểm tra rõ cả mặc định bị chặn (`403`) lẫn khi được cấp quyền động thì thao tác thành công (`200`/`201`).
   - Cập nhật `docs/modules/identity.md`.

### Alternatives considered
- **Ẩn menu theo `scope === SELF` trong `navigation.ts` và chặn `SELF` trong `AttendanceImportService`/`CorrespondenceRegisterService`**: Bị loại vì nếu quản trị viên chủ động gán thêm quyền chức năng (vd. `ATTENDANCE:VIEW`, `EMPLOYEES:VIEW`, `CORRESPONDENCE:VIEW`) cho vai trò `Nhân viên` hoặc vai trò `SELF` tuỳ chỉnh, người dùng vẫn bị ẩn menu / chặn API trái với yêu cầu quản trị linh hoạt của người vận hành.

### Touches
- `backend/src/main/java/vn/hrmpig/identity/internal/entity/RoleTemplate.java`
- `backend/src/main/java/vn/hrmpig/identity/internal/service/AccessService.java`
- `backend/src/main/resources/db/migration/V202612181000__trim_employee_template_default_permissions.sql`
- `frontend/src/app/navigation.ts`
- `frontend/src/features/identity/index.ts`
- `frontend/src/features/access/api/useAccess.ts`
- `frontend/src/features/workflow/pages/MyRequestsPage.tsx`
- `backend/src/test/java/vn/hrmpig/identity/AccessIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/support/WorkflowNotificationFixture.java`
- `backend/src/test/java/vn/hrmpig/attendance/AttendanceScheduleIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/leave/LeaveIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/correspondence/CorrespondenceIncomingIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/correspondence/CorrespondenceOutgoingIntegrationTest.java`
- `frontend/src/app/__tests__/layout.test.tsx`
- `frontend/src/features/access/__tests__/access.test.tsx`
- `docs/modules/identity.md`, `docs/modules/onboarding.md`, `docs/qa/TASK-095.md`

### Risks
- Các test tích hợp cũ dựa ngầm vào việc `RoleTemplate.EMPLOYEE` có sẵn `ATTENDANCE:VIEW` hoặc `CORRESPONDENCE:VIEW/CREATE` có thể fail — phát hiện ngay khi chạy full `kit-run testcov` và cập nhật chuẩn xác theo quyền động.
- DB đã chạy sẵn trước khi deploy nếu không có migration sẽ vẫn còn quyền cũ trên `iam_role_permission` — xử lý bằng `V202612181000` có điều kiện `version = 0` để an toàn tuyệt đối với cấu hình người dùng đã sửa.

### Slices
1. Viết test plan `docs/qa/TASK-095.md` và cập nhật/bổ sung test TDD (BE + FE) thấy fail đúng lý do.
2. Triển khai thu gọn `RoleTemplate.employee()`, migration `V202612181000`, điều hướng `navigation.ts` + cache sync `useAccess.ts`, và cập nhật `docs/modules/identity.md`.
3. Chạy `kit-run testcov`, `kit-run dup`, `kit-run check`, code review độc lập, `kit-task verify`, `kit-task finish` mở PR.

## 4. Test plan
Xem [docs/qa/TASK-095.md](../../docs/qa/TASK-095.md).

## 5. Implementation steps
1. Hoàn thiện `docs/qa/TASK-095.md` và viết test TDD (red) cho BE & FE.
2. Triển khai thay đổi BE (`RoleTemplate`, Flyway migration) và FE (`navigation.ts`, `identity/index.ts`, `useAccess.ts`).
3. Chạy đầy đủ `kit-run check`, `kit-run testcov`, `kit-run dup`, cập nhật `docs/modules/identity.md`, review và `kit-task finish`.

## 7. Result
- Thu gọn `RoleTemplate.employee()` từ 14 xuống 7 quyền tự phục vụ (`REQUESTS:VIEW/CREATE`, `ANNOUNCEMENTS:VIEW`, `ORGANIZATION:VIEW`, `ADVANCES:VIEW/CREATE`, `CALENDAR:VIEW`) và thêm migration idempotent `V202612181000__trim_employee_template_default_permissions.sql` chỉ áp dụng cho vai trò `EMPLOYEE` chưa từng bị quản trị sửa (`version = 0`).
- Chuyển `Kho tài liệu công ty` (`/library-documents`) sang nhóm `Văn phòng` không phụ thuộc `DOCUMENTS:VIEW` (phân quyền bằng ACL thư mục ở backend), mở `/requests` khi có `REQUESTS:VIEW || REQUESTS:CREATE`, ẩn nút tạo đơn ở `MyRequestsPage` khi thiếu `REQUESTS:CREATE`, và invalidate `identityKeys.me()` trong `useChangeRole`/`useChangeAccount`.
- Bảo toàn 100% cơ chế phân quyền động: không khoá cứng theo `RoleScope.SELF`; quản trị có thể thêm/gỡ từng quyền hoặc xoá hết quyền (`[]`) trên bất kỳ vai trò nào và gán/gỡ vai trò tài khoản với hiệu lực tức thì trên phiên đang mở.
- Đã khắc phục toàn bộ 5 MINOR + 3 NIT từ code review độc lập; cập nhật tài liệu `docs/modules/identity.md`, `docs/modules/onboarding.md` và ca kiểm thử `docs/qa/TASK-095.md`.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/identity.md`, `docs/modules/onboarding.md` |
| Data model (migrations → data-model doc) | n/a — migration `V202612181000` chỉ thu gọn dữ liệu quyền mặc định trên `iam_role_permission`, không thay đổi cấu trúc bảng |
| API contract | n/a — không thay đổi endpoint hay schema OpenAPI |
| Security / personal data | n/a — không thay đổi mô hình đe doạ hay dữ liệu cá nhân, giảm quyền mặc định theo nguyên tắc tối thiểu |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ miền mới |
| Architecture / module boundaries | n/a — không thay đổi ranh giới module (chỉ re-export `identityKeys` qua public API `features/identity/index.ts`) |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — không thay đổi FR/US/BR |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` (CodeRabbit MAJOR: evict `ROLE_PERMISSIONS` on startup & bump `iam_role.version` on permission migration) |
| ADR | n/a — không có quyết định kiến trúc mới |

## Risks / rollback notes
- Rollback an toàn qua `kit-task revert TASK-095`; quản trị viên cũng luôn có thể bật/tắt lại bất kỳ quyền nào trên vai trò `Nhân viên` qua giao diện `Phân quyền → Vai trò`.

## Progress log
- 2026-12-18 22:16 — Review: BLOCKER 0 · MAJOR 1 fixed (CodeRabbit startup cache evict) · MINOR 6 fixed · NIT 3 fixed — by code-reviewer & CodeRabbit [code 813fd10dca66]
- 2026-12-18 22:16 — checkpoint cp-3: vá 2 góp ý CodeRabbit: xoá cache quyền khi khởi động và tăng version migration
- 2026-12-18 22:00 — finished, PR to develop
- 2026-12-18 21:47 — checkpoint cp-2: hoàn thiện ca kiểm thử QA cho TASK-095
- 2026-12-18 21:44 — Review: BLOCKER 0 · MAJOR 0 · MINOR 5 fixed · NIT 3 fixed — by code-reviewer [code 591d36f46c18]
- 2026-12-18 21:44 — checkpoint cp-1: thu gọn quyền mặc định vai trò Nhân viên và đảm bảo cấp/gỡ quyền động
- 2026-12-18 21:24 — started in worktree ../HRM-TASK-095 on bugfix/TASK-095-thu-gon-quyen-mac-dinh-vai-tro-nhan-vien (base: origin/develop)
- 2026-12-18 — created

## Handoff notes
