---
id: TASK-042
title: Danh bạ nội bộ và sơ đồ tổ chức trực quan
status: done
type: feature
priority: P2
tags: [ui]
size: M
template: 3
goal_ref: G9
change: 
depends_on: [TASK-013, TASK-017]
assignee:
branch: feature/TASK-042-danh-ba-noi-bo-va-so-do-to-chuc-truc-qua
worktree: ../HRM-TASK-042
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-16 11:38
started: 2026-12-16
done: 2026-12-16
---
# TASK-042 — Danh bạ nội bộ và sơ đồ tổ chức trực quan
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish. -->

## 1. Understand
Xây dựng hai màn hình tra cứu chung cho toàn thể người dùng đã đăng nhập: **Danh bạ nội bộ** (tìm kiếm cả không dấu, lọc theo công ty/đơn vị, hiển thị cả thông tin kiêm nhiệm, liên hệ nhanh 1 chạm, ẩn người chưa vào làm hoặc đã nghỉ việc và tuyệt đối ẩn thông tin nhạy cảm) và **Sơ đồ tổ chức trực quan** (hiển thị nút gốc công ty + cây đơn vị toàn tập đoàn kèm trưởng đơn vị, số nhân sự đang làm việc không đếm trùng kiêm nhiệm, tìm nhanh đơn vị, mở rộng/thu gọn, chuyển sang cây dọc trên màn nhỏ ≥ 360 px và bấm vào nút để xem danh sách thành viên).

Source: `docs/ba/stories/US-28-danh-ba-noi-bo.md`, `docs/ba/stories/US-29-so-do-to-chuc-truc-quan.md`, `docs/ba/use-cases/UC-18-danh-ba-noi-bo-va-so-do-to-chuc.md`, `docs/ba/REQUIREMENTS.md` (FR-39, BR-05, BR-25, NFR-01, NFR-05), `docs/ba/BRIEF.md`, `docs/security/PII-REGISTER.md`, `docs/ba/RTM.md`, `docs/plan/ROADMAP.md` (TASK-008, 2026-12-09).

Sự thật đã đọc/đo trên worktree `HRM-TASK-042` (2026-12-16):
- **BR-25 (`docs/ba/REQUIREMENTS.md`, `docs/ba/BRIEF.md`)**: đã được người dùng xác nhận (2026-12-08) rằng danh bạ và sơ đồ tổ chức **xem được trên toàn tập đoàn bởi mọi người dùng**; chỉ hiển thị ảnh/chữ cái đầu, họ tên, chức danh, đơn vị, công ty, email công việc, SĐT công việc; không hiển thị dữ liệu nhạy cảm/cá nhân (CCCD, địa chỉ nhà, lương, ngày sinh, tài khoản ngân hàng, MST, BHXH, ngày dự kiến nghỉ việc…); nhân viên đã nghỉ việc (`TERMINATED`) không xuất hiện.
- **BR-05 & `emp_assignment`**: hệ thống đã hỗ trợ kiêm nhiệm (`AssignmentKind.CONCURRENT`, `start_date`, `end_date` trong cùng công ty), nhưng `emp_employee.unit_id` chỉ lưu đơn vị chính. Nếu không xét `emp_assignment` khi lọc theo đơn vị B hoặc đếm nhân sự, người đang kiêm nhiệm ở đơn vị B sẽ bị thiếu trong danh bạ đơn vị B hoặc bị đếm trùng nếu gộp trực tiếp vào headcount.
- **Biên ngày làm việc (`emp_employee`)**: nhân viên mới có `hire_date` ở tương lai hoặc nhân viên `ACTIVE` đã ghi `leaving_on >= today` (đang bàn giao trước ngày nghỉ việc cuối theo `WorkDay.ZONE = Asia/Ho_Chi_Minh`) đều cần xử lý nhất quán trên danh bạ và số nhân sự.
- **RLS & phạm vi dữ liệu**: `org_company`, `org_unit` và `emp_employee` đều bật PostgreSQL RLS + Hibernate filter theo công ty của phiên (`SessionTenantResolver`). Mẫu đã kiểm chứng trong codebase là `EmployeeQueries.me()`: đặt phương thức đọc ngoài `@Transactional` và bọc bằng `currentTenant.callAs(TenantContext.wholeGroup(groupId), () -> readOnlyTx.execute(...))` (`PROPAGATION_REQUIRES_NEW`, `readOnly = true`) để đọc toàn tập đoàn trong đúng `groupId` của người gọi.
- **Ranh giới module (`.agent/rules/project/modules.md`, `ModularityTest`)**: `organization` chỉ được phép phụ thuộc `shared`; `employee` được phép phụ thuộc `organization` và đang cài SPI `UnitHeadDirectory` và `UnitMembershipCounter`. `UnitMembershipCounter.countEmployees(unitId)` hiện đếm cả lịch sử công tác để chặn xoá đơn vị (không dùng cho headcount hiện tại). `UnitHeadDirectory.names()` hiện không lọc `status == ACTIVE` và `hire_date <= today`.
- **Dữ liệu hiện có (`emp_employee`) & `org_company`**: `emp_employee` hiện chưa có cột ảnh đại diện (`avatar`); `org_company` không có cột giám đốc công ty (`director_employee_id`). `DevSeed` đã tạo sẵn 2 công ty (`PIG`, `FEED`), mỗi công ty 4 đơn vị (2 đơn vị có trưởng đơn vị, 2 đơn vị chưa có) và 20 nhân viên `ACTIVE`/công ty.
- **Frontend (`frontend/package.json`)**: không cài thư viện đồ thị bên ngoài; sử dụng React 19 + Ant Design 6 + Tailwind CSS 4 + token màu sẵn có. `frontend/src/app/__tests__/paths.test.ts` đối chiếu segment URL với `docs/api/openapi.yaml`, nên thêm `/directory` và `/org-chart` vào OpenAPI sẽ tự hợp lệ cho `paths.directory` và `paths.orgChart`.

## 2. Clarifications
- [x] Actor & permission — Mọi người dùng đã đăng nhập (`isAuthenticated()` / `OrganizationPermissions.READ`), bất kể vai trò hay công ty được gán, xem được Danh bạ và Sơ đồ tổ chức trên toàn tập đoàn (BR-25 CONFIRMED 2026-12-08); chưa đăng nhập trả 401.
- [x] Data & validation — `DirectoryEntry` chỉ gồm trường công khai (`id, fullName, jobTitle, unitId, unitName, companyId, companyName, email, phone, concurrentPosts`), không chứa trường nhạy cảm hay PII cá nhân (`leavingOn`, `nationalId`, `address`, `dateOfBirth`, `bankAccount`, `taxCode`, `socialInsuranceNo`); `q` tìm không phân biệt hoa thường và tiếng Việt không dấu (qua PostgreSQL `unaccent`, escape `%`, `_`, `\`), phân trang `size` mặc định 20 và tối đa 100 (`PageResponse.MAX_SIZE`); `companyId`/`unitId` sai UUID trả 400.
- [x] Edge cases — Nhân viên `TERMINATED` hoặc có `hire_date > hôm nay` (giờ VN) bị loại khỏi danh bạ và `employeeCount`; nhân viên `ACTIVE` đã ghi `leaving_on >= hôm nay` vẫn hiện bình thường và không lộ `leaving_on`; đơn vị chưa có trưởng đơn vị (hoặc trưởng đơn vị `TERMINATED` / chưa vào làm) hiện `"Chưa có trưởng đơn vị"` (AC29.2); kiêm nhiệm hiệu lực hiện nhãn phụ mà không đếm trùng vào headcount sơ đồ; tìm kiếm rỗng hiện trạng thái rỗng kèm nút xoá bộ lọc; cây tổ chức hỗ trợ tìm đơn vị, mở rộng/thu gọn tất cả, cuộn ngang và chuyển sang cây dọc thụt lề ở màn hình `< 640 px` (NFR-05 ≥ 360 px).
- [x] Errors — Chưa đăng nhập → 401; tham số UUID/trang sai định dạng → 400 (RFC 9457); lỗi API/mạng trên giao diện dùng `QueryError` kèm nút thử lại.
- [x] Numbers — Tối đa 5.000 nhân sự; danh bạ phân trang server (`size <= 100`), sơ đồ tổ chức đếm nhân sự toàn bộ đơn vị bằng 1 truy vấn `GROUP BY unit_id` (tránh N+1) và cộng dồn cây con trên bộ nhớ để đạt p95 < 1s (NFR-01).
- [x] State — Chỉ đọc (`read-only`), không thay đổi trạng thái dữ liệu.
- [x] Integrations — Giao tiếp nội bộ `organization` ↔ `employee` qua `OrganizationFacade` và SPI `UnitHeadDirectory` / `UnitMembershipCounter` (giữ nguyên DAG, không gọi hệ thống ngoài).
- [x] Scope — Xem mục Out of scope.

| # | Question | Answer | Who / date |
|---|---|---|---|

CONFIRMED: Bảng `emp_employee` chưa có tính năng tải ảnh đại diện, nên M1 hiển thị avatar chữ cái đầu từ họ tên (`<Avatar>` của Ant Design); việc tải ảnh đại diện tách sang task sau để giữ đúng ngân sách size M. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Luồng phụ A1 của UC-18 (xuất danh bạ đơn vị ra Excel) nằm ngoài phạm vi AC của US-28/US-29 và `TASK-042`; tách sang task sau nếu cần. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Trên Sơ đồ tổ chức, mỗi nút hiển thị tổng số nhân sự đang làm việc của đơn vị đó cộng các đơn vị con (kèm số trực thuộc nếu có đơn vị con); khi bấm vào nút mở ngăn kéo danh sách thành viên cũng lọc cả đơn vị con (đồng nhất với bộ lọc đơn vị của hồ sơ). (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Nếu trưởng đơn vị (`head_employee_id`) đã chuyển sang trạng thái `TERMINATED` hoặc có `hire_date > hôm nay` thì Sơ đồ tổ chức hiển thị `"Chưa có trưởng đơn vị"` để tuân thủ BR-25 ("nhân viên đã nghỉ việc không hiện"). (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Ô tìm kiếm `q` trên Danh bạ hỗ trợ tiếng Việt không dấu (`unaccent`), khớp theo họ tên, chức danh, email, SĐT và tên đơn vị (kết hợp dropdown lọc Công ty và Đơn vị); Danh bạ (`/directory`) và Sơ đồ tổ chức (`/org-chart`) là 2 mục trong nhóm menu "Tổ chức" hiển thị cho mọi người dùng đã đăng nhập. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Với nhân viên kiêm nhiệm (`emp_assignment` `kind = CONCURRENT` còn hiệu lực tại hôm nay theo giờ VN): số nhân sự trên Sơ đồ tổ chức chỉ đếm theo đơn vị chính để không cộng trùng; trên thẻ Danh bạ hiển thị thêm nhãn phụ `"Kiêm nhiệm: <Chức danh> — <Đơn vị>"`; khi lọc theo đơn vị B hoặc mở ngăn kéo thành viên đơn vị B thì hiển thị cả nhân viên đang kiêm nhiệm tại B kèm nhãn `"Kiêm nhiệm"`. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Nhân viên có `hire_date > hôm nay` (giờ VN) được ẩn khỏi Danh bạ và không cộng vào số nhân sự; nhân viên `ACTIVE` đã ghi `leaving_on >= hôm nay` vẫn hiển thị bình thường nhưng tuyệt đối không trả về hay hiển thị `leaving_on`. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Nút gốc cấp Công ty trên Sơ đồ tổ chức hiển thị `Tên công ty + tổng số nhân sự đang làm việc toàn công ty`, kèm bộ chọn Công ty, ô tìm nhanh đơn vị (tự mở nhánh cha + highlight), nút Mở rộng / Thu gọn tất cả, và ở màn hình hẹp `< 640 px` sơ đồ chuyển sang dạng cây dọc thụt lề để dùng tốt ở ≥ 360 px (NFR-05). Trên thẻ Danh bạ có liên kết `mailto:`, `tel:` và nút Sao chép 1 chạm cho email/SĐT. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Cập nhật `docs/security/PII-REGISTER.md` (dòng 14–15) cho khớp thực tế BR-25 xem danh bạ toàn tập đoàn và M1 chưa lưu ảnh chân dung. (Tùng Nguyễn, 2026-12-16)

## Acceptance criteria
- [x] AC28.1 — Given đồng nghiệp Nguyễn Văn A đang làm việc When tôi tìm "Văn A" Then thấy thẻ có chức danh, đơn vị, email, số điện thoại công việc và liên kết/sao chép nhanh email, SĐT
- [x] AC28.2 — Given thẻ danh bạ của A When tôi xem Then không thấy CCCD, địa chỉ nhà, lương hay ngày dự kiến nghỉ việc (negative)
- [x] AC28.3 — Given B đã nghỉ việc When tôi tìm B Then B không xuất hiện (negative)
- [x] AC28.4 — Given tôi là nhân viên chỉ thuộc công ty A (phạm vi SELF) When tôi mở Danh bạ hoặc Sơ đồ tổ chức Then tôi vẫn thấy đồng nghiệp đang làm việc và cây đơn vị của công ty B trong cùng tập đoàn mà không thấy bất kỳ trường nhạy cảm nào (BR-25)
- [x] AC28.5 — Given nhân viên A có vị trí kiêm nhiệm hiệu lực ở đơn vị B, nhân viên C có `hire_date` ở tương lai, và nhân viên D tên "Nguyễn Văn Ánh" When tôi tìm "van anh" hoặc lọc theo đơn vị B Then thấy D (tìm không dấu), thấy A kèm nhãn "Kiêm nhiệm" ở đơn vị B (số nhân sự sơ đồ không đếm trùng A), và không thấy C
- [x] AC29.1 — Given cây tổ chức đã dựng When tôi mở Sơ đồ tổ chức Then thấy nút gốc công ty cùng các đơn vị dạng cây, mỗi nút có tên đơn vị, trưởng đơn vị và số nhân sự
- [x] AC29.2 — Given đơn vị chưa có trưởng đơn vị When hiển thị Then nút ghi "Chưa có trưởng đơn vị" (negative)
- [x] AC29.3 — Given tôi đang xem Sơ đồ tổ chức When tôi bấm vào một nút đơn vị Then mở danh sách thành viên đang làm việc (gồm cả kiêm nhiệm tại đơn vị đó) kèm liên kết sang Danh bạ đã lọc sẵn đơn vị
- [x] AC29.4 — Given sơ đồ tổ chức có nhiều cấp đơn vị When tôi tìm tên một đơn vị trên thanh tìm kiếm hoặc mở ở màn hình rộng 360 px Then nhánh cha tự mở và làm nổi bật đơn vị khớp, và ở màn hình hẹp `< 640 px` sơ đồ chuyển sang cây dọc thụt lề (NFR-05)

## Out of scope
- Tải lên/lưu trữ ảnh đại diện nhân viên (`avatar_attachment_id`).
- Xuất Excel danh bạ đơn vị (luồng phụ A1 của UC-18).
- Thêm, sửa, kéo-thả cây đơn vị trực tiếp trên màn Sơ đồ tổ chức (đã có ở `/organization/units` cho `SYSTEM_ADMIN`).
- Cài thêm thư viện vẽ sơ đồ bên ngoài vào `frontend/package.json`.

## 3. Solution
### Approach
1. **Migration (`V202612161100__enable_unaccent.sql`) & Hợp đồng OpenAPI (`docs/api/openapi.yaml`, `kit-run apigen`):**
   - Tạo migration `V202612161100__enable_unaccent.sql` (`create extension if not exists unaccent;`) để hỗ trợ tìm kiếm tiếng Việt không dấu (đặt timestamp `1100` lệch hẳn `1010` của `TASK-067` và `1200` của `TASK-025`).
   - Thêm `GET /directory` (tham số `q`, `companyId`, `unitId`, `includeSubunits`, `page`, `size` → `DirectoryPage` gồm `DirectoryEntry`: 9 trường cơ bản + danh sách `concurrentPosts` gồm `unitId`, `unitName`, `jobTitle`) và `GET /org-chart` (tham số tuỳ chọn `companyId` → `OrgChartResponse` gồm `companies` có tổng số nhân sự toàn công ty và danh sách phẳng `units` có `headName`, `directEmployeeCount`, `totalEmployeeCount`).
2. **Backend module `organization` (`OrgChartController`, `OrgChartService`):**
   - `@PreAuthorize(OrganizationPermissions.READ)`. Thực thi qua `currentTenant.callAs(TenantContext.wholeGroup(groups.groupId()), () -> readOnlyTx.execute(...))` (`PROPAGATION_REQUIRES_NEW`, `readOnly = true`) để đọc toàn tập đoàn bất kể công ty phiên hiện tại.
   - Truy vấn `CompanyRepository.findAllByOrderByNameAsc()` và `UnitRepository.findAllByOrderByNameAsc()`, lấy tên trưởng đơn vị `ACTIVE` có `hire_date <= hôm nay` (giờ VN) qua `UnitHeadDirectory.activeNames(Collection<UUID>, LocalDate)`, lấy số nhân sự chính `ACTIVE` (`hire_date <= hôm nay`) theo từng đơn vị qua `UnitMembershipCounter.countActiveByUnits(Collection<UUID>, LocalDate)` (1 truy vấn `GROUP BY`), rồi cộng dồn `totalEmployeeCount` theo cây đơn vị và tổng toàn công ty trên bộ nhớ.
   - Bổ sung `OrganizationFacade.companyNames(Collection<UUID>)` để module `employee` gắn tên công ty vào thẻ danh bạ.
3. **Backend module `employee` (`DirectoryController`, `DirectoryService`):**
   - `@PreAuthorize("isAuthenticated()")`. Chạy trong `currentTenant.callAs(TenantContext.wholeGroup(organization.groupId()), () -> readOnlyTx.execute(...))`.
   - Luôn lọc `status = EmployeeStatus.ACTIVE` và `hireDate <= today` (theo `WorkDay.ZONE = Asia/Ho_Chi_Minh`); cho phép `leavingOn >= today` xuất hiện nhưng không trả `leavingOn` ra DTO.
   - Khi lọc `unitId`: lấy cây đơn vị `targetUnits = includeSubunits ? organization.unitSubtree(unitId) : Set.of(unitId)`, khớp các nhân viên có `unitId in targetUnits` **HOẶC** có bản ghi kiêm nhiệm (`AssignmentKind.CONCURRENT`, `startDate <= today`, `endDate == null || endDate >= today`) với `unitId in targetUnits`.
   - Tìm kiếm từ khoá `q`: escape ký tự LIKE, đối chiếu không phân biệt hoa thường và bỏ dấu qua PostgreSQL `unaccent(...)` trên `fullName`, `jobTitle`, `email`, `phone`, chức danh kiêm nhiệm hiệu lực, hoặc `unitId` thuộc danh sách đơn vị có tên khớp `q` (cũng chuẩn hoá bỏ dấu).
   - Phân trang sắp xếp ổn định `fullName asc, id asc`, lấy hàng loạt vị trí kiêm nhiệm hiệu lực (`AssignmentRepository`) và gắn `companyName`, `unitName`.
4. **Frontend (`frontend/src/features/organization/`):**
   - Đặt cả `DirectoryPage` (`/directory`) và `OrgChartPage` (`/org-chart`) trong `features/organization/` (dùng chung `useOrgChart` và `UnitMembersDrawer` mà không tạo phụ thuộc chéo feature).
   - `DirectoryCard`: hiển thị `<Avatar>` chữ cái đầu, họ tên, chức danh, đơn vị chính, công ty, nhãn phụ kiêm nhiệm (nếu có), liên kết `mailto:`/`tel:` + nút Sao chép 1 chạm cho email/SĐT (kèm phản hồi đã sao chép).
   - `OrgChartTree`: nút gốc Công ty (`tên công ty + tổng nhân sự`), thanh tìm nhanh đơn vị (tự mở nhánh cha và highlight nút khớp), nút Mở rộng / Thu gọn tất cả, đường nối bằng token `border-border` trên màn rộng (`>= 640 px`) và tự chuyển thành cây dọc thụt lề trên màn `< 640 px` (NFR-05 ≥ 360 px); đạt WCAG/axe ở cả light và dark mode.
   - Cập nhật `paths.ts`, `router.tsx`, `navigation.ts` (2 mục không đòi `authority` trong nhóm `organization`), `shared/i18n/vi.ts` & `en.ts`.

### Alternatives considered
- Đếm cả kiêm nhiệm vào `employeeCount` của Sơ đồ tổ chức: loại vì một nhân viên kiêm nhiệm 2 đơn vị sẽ làm tổng nhân sự toàn công ty bị phình sai so với thực tế.
- Chuẩn hoá không dấu thuần trên Java bằng cách tải toàn bộ bảng nhân viên về bộ nhớ: loại vì vi phạm phân trang server và không mở rộng tốt tới 5.000 nhân sự; dùng `unaccent` của PostgreSQL chạy thẳng trong JPA `Specification`.
- Đặt `DirectoryController` trong `organization` qua SPI mới hoặc cài `reactflow`/`d3`: loại vì phình SPI, tăng bundle và khó đạt axe light/dark + responsive 360 px.

### Touches
- Migration: `backend/src/main/resources/db/migration/V202612161100__enable_unaccent.sql` (mới)
- Hợp đồng & client: `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts`
- Backend `organization`: `OrganizationFacade.java`, `OrganizationFacadeImpl.java`, `UnitHeadDirectory.java`, `UnitMembershipCounter.java`, `UnitRepository.java`, `OrgChartResponse.java` (mới), `OrgChartService.java` (mới), `OrgChartController.java` (mới)
- Backend `employee`: `EmployeeRepository.java`, `AssignmentRepository.java`, `EmployeeMembershipCounter.java`, `EmployeeFacadeImpl.java`, `DirectoryEntry.java` (mới), `DirectoryFilter.java` (mới), `DirectoryService.java` (mới), `DirectoryController.java` (mới)
- Backend tests: `DirectoryServiceTest.java`, `OrgChartServiceTest.java`, `DirectoryAndOrgChartIntegrationTest.java` (dùng `SEQ = 990_000_000_000L`, mã công ty `DIRA`/`DIRB` tách biệt hoàn toàn)
- Frontend: `shared/paths.ts`, `app/router.tsx`, `app/navigation.ts`, `shared/i18n/{vi,en}.ts`, `features/organization/index.ts`, `api/useDirectory.ts`, `api/useOrgChart.ts`, `components/{DirectoryCard,OrgChartTree,UnitMembersDrawer}.tsx`, `pages/{DirectoryPage,OrgChartPage}.tsx`, `__tests__/{directory,orgChart}.test.tsx`, `e2e/directory-org-chart.spec.ts`
- Docs: `.agent/rules/project/modules.md`, `docs/modules/{organization,employee}.md`, `docs/architecture/ui-design-system.md`, `docs/security/PII-REGISTER.md`, `docs/ba/RTM.md`, `docs/qa/TASK-042.md`.

### Risks
- Gọi `TenantContext.wholeGroup` bên trong method đã có `@Transactional` sẽ không đổi được kết nối PostgreSQL RLS → luôn chạy `currentTenant.callAs` bên ngoài `readOnlyTx` (`PROPAGATION_REQUIRES_NEW`) và chứng minh bằng IT.
- Kết hợp tìm kiếm kiêm nhiệm (JOIN/EXISTS `emp_assignment`) dễ gây trùng dòng nhân viên khi phân trang nếu nhân viên có ≥ 2 kiêm nhiệm trong cùng nhánh → dùng `distinct` hoặc subquery `EXISTS` trong `Specification` để mỗi nhân viên chỉ xuất hiện đúng 1 lần trên danh bạ.
- Lộ trường nhạy cảm (`leavingOn`, `nationalId`, …) qua JSON danh bạ → DTO `DirectoryEntry` tách riêng hoàn toàn và kiểm bằng test JSON.
- Xung đột nhẹ file vỏ (`openapi.yaml`, `router.tsx`, `navigation.ts`, `paths.ts`, `OrganizationFacade.java`, `AssignmentRepository.java`, `PII-REGISTER.md`) với `TASK-025` chạy song song → kéo `origin/develop`, chạy lại `kit-run apigen` và `kit-run testcov` trước khi push.

### Slices
1. Migration `unaccent` + cập nhật `docs/api/openapi.yaml` (`/directory`, `/org-chart`) + `kit-run apigen` + `kit-run api` → checkpoint.
2. Backend Org Chart (`organization` SPI + `OrgChartService`/`Controller` + `EmployeeMembershipCounter` batch + lọc `hireDate <= today` + unit/IT tests) → checkpoint.
3. Backend Directory (`employee` `DirectoryService`/`Controller` + tìm không dấu + kiêm nhiệm `CONCURRENT` + `OrganizationFacade.companyNames` + unit/IT tests BR-25/BR-05) → checkpoint.
4. Frontend `DirectoryPage` (`mailto:`/`tel:`/copy/nhãn kiêm nhiệm), `OrgChartPage` (nút công ty/tìm đơn vị/mở rộng-thu gọn/responsive <640px), `UnitMembersDrawer`, routing/nav/i18n + Vitest tests (đủ 4 trạng thái + a11y) → checkpoint.
5. Playwright e2e + axe light/dark (kể cả viewport 360 px) + cập nhật living docs (`modules.md`, `docs/modules/*`, `PII-REGISTER.md`, `RTM.md`) + `kit-run testcov` + review → finish.

## 4. Test plan
docs/qa/TASK-042.md

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Slice 1: Migration `V202612161100__enable_unaccent.sql`, OpenAPI `/directory` & `/org-chart`, `kit-run api`, `kit-run apigen` → `kit/TASK-042/cp-1`.
2. Slice 2: Backend `organization` (`OrgChartController`, `OrgChartService`, `OrgChartResponse`, `UnitRepository.findAllByOrderByNameAsc()`) + batch SPIs (`UnitHeadDirectory.activeNames`, `UnitMembershipCounter.countActiveByUnits`) + `OrgChartServiceTest` & `DirectoryAndOrgChartIntegrationTest` → `kit/TASK-042/cp-2`.
3. Slice 3: Backend `employee` (`DirectoryController`, `DirectoryService`, `DirectoryEntry`, `DirectoryFilter`, `OrganizationFacade.companyNames` & `unitIdsMatchingName`) + `DirectoryServiceTest` & full integration tests (AC28.1–AC28.5, AC29.1–AC29.2) → `kit/TASK-042/cp-3`.
4. Slice 4: Frontend `features/organization/` (`DirectoryPage`, `OrgChartPage`, `OrgChartTree`, `UnitMembersDrawer`, `DirectoryCard`, `useDirectory`, `useOrgChart`), `paths.ts`, `router.tsx`, `navigation.ts`, `i18n/{vi,en}.ts`, Vitest suites (`directory.test.tsx`, `orgChart.test.tsx`, `layout.test.tsx`, `router.test.tsx`) → `kit/TASK-042/cp-4`.
5. Slice 5: Playwright e2e + axe light/dark & 360px (`frontend/e2e/directory-org-chart.spec.ts`) + living docs (`modules.md`, `docs/modules/{organization,employee}.md`, `ui-design-system.md`, `PII-REGISTER.md`, `RTM.md`) → `kit/TASK-042/cp-5`.

## 7. Result
- **Backend:**
  - Migration `backend/src/main/resources/db/migration/V202612161100__enable_unaccent.sql` bật extension PostgreSQL `unaccent`.
  - Module `organization`: thêm `GET /api/v1/org-chart` (`OrgChartController`, `OrgChartService`, `OrgChartResponse`), đọc toàn tập đoàn qua `CurrentTenant.callAs(TenantContext.wholeGroup(...))` bên ngoài `@Transactional` với `PROPAGATION_REQUIRES_NEW` + `readOnly = true`, lấy hàng loạt tên trưởng đơn vị đang làm (`UnitHeadDirectory.activeNames`) và số nhân sự chính đang làm (`UnitMembershipCounter.countActiveByUnits`, lọc `status = ACTIVE` và `hireDate <= today` theo `Asia/Ho_Chi_Minh`), cộng dồn cây con trên bộ nhớ không đếm trùng kiêm nhiệm. Bổ sung `OrganizationFacade.companyNames` và `OrganizationFacade.unitIdsMatchingName`.
  - Module `employee`: thêm `GET /api/v1/directory` (`DirectoryController`, `DirectoryService`, `DirectoryEntry`, `DirectoryFilter`), đọc toàn tập đoàn với `TenantContext.wholeGroup`, lọc `ACTIVE` + `hireDate <= today`, hỗ trợ tìm tiếng Việt không dấu (`unaccent`, escape `\`, `%`, `_`) trên tên, chức danh, email, SĐT, tên đơn vị và chức danh kiêm nhiệm hiệu lực; hỗ trợ lọc `unitId` gồm cả `AssignmentKind.CONCURRENT` đang hiệu lực bằng `EXISTS` không trùng dòng khi phân trang; không trả về `leavingOn` hay bất kỳ trường nhạy cảm nào.
- **Frontend:**
  - `frontend/src/features/organization/`: thêm `DirectoryPage` (`/directory`), `OrgChartPage` (`/org-chart`), `DirectoryCard`, `OrgChartTree`, `UnitMembersDrawer`, `useDirectory`, `useOrgChart`; cập nhật `paths.ts`, `router.tsx`, `navigation.ts` (2 mục công khai cho mọi người dùng đã đăng nhập trong nhóm `Tổ chức`), `shared/i18n/{vi,en}.ts`.
- **Verification:**
  - Backend unit + modularity + architecture tests (`DirectoryServiceTest`, `OrgChartServiceTest`, `ModularityTest`, `ArchitectureTest`) và integration tests (`DirectoryAndOrgChartIntegrationTest`: 7/7 tests trên PostgreSQL 16 RLS + `unaccent` + Redis 7).
  - Frontend Vitest (`directory.test.tsx`, `orgChart.test.tsx`, `layout.test.tsx`, `router.test.tsx`, `paths.test.ts`, toàn bộ 44 file / 236 tests) và Playwright + axe-core (`directory-org-chart.spec.ts`: 2/2 pass ở desktop light/dark và 360px mobile).
- **Docs:** `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts`, `.agent/rules/project/modules.md`, `docs/modules/organization.md`, `docs/modules/employee.md`, `docs/architecture/ui-design-system.md`, `docs/security/PII-REGISTER.md`, `docs/ba/RTM.md`, `docs/qa/TASK-042.md`.

## Risks / rollback notes
- Migration `V202612161100__enable_unaccent.sql` chỉ chạy `create extension if not exists unaccent;` (idempotent, không sửa bảng dữ liệu). Nếu rollback toàn bộ task, dùng `.agent/scripts/kit-task rollback` hoặc xoá extension khi không còn module nào dùng (`drop extension if exists unaccent;`).

## Progress log
- 2026-12-16 15:24 — finished, PR to develop
- 2026-12-16 15:19 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — post-develop sync & testcov verified [code 9bd254260a1f]
- 2026-12-16 14:11 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — code & security review against kit/TASK-042/base (synced origin/develop TASK-067) — by code-reviewer [code 1a7a48ce3ca1]
- 2026-12-16 13:32 — checkpoint cp-7: Slice 6: resolve QA test refs and verify testcov
- 2026-12-16 13:03 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — code & security review against kit/TASK-042/base [code 778da1af3053]
- 2026-12-16 13:00 — checkpoint cp-6: Slice 6: update QA matrix, task ACs, and result
- 2026-12-16 12:57 — checkpoint cp-5: Slice 5: Playwright axe e2e and living docs
- 2026-12-16 12:50 — checkpoint cp-4: Slice 4: frontend directory, org chart, navigation, i18n, and Vitest tests
- 2026-12-16 12:39 — checkpoint cp-3: Slice 3: backend directory with unaccent, concurrent posts, and BR-25/BR-05 tests
- 2026-12-16 12:28 — checkpoint cp-2: Slice 2: backend org chart, batch SPIs, unit and IT tests
- 2026-12-16 12:14 — checkpoint cp-1: Slice 1: unaccent migration, OpenAPI /directory & /org-chart, schema.d.ts
- 2026-12-16 11:38 — Plan approved by Tùng Nguyễn
- 2026-12-16 11:04 — started in worktree ../HRM-TASK-042 on feature/TASK-042-danh-ba-noi-bo-va-so-do-to-chuc-truc-qua (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
