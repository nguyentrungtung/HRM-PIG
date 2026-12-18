---
id: TASK-094
title: Gỡ MapStruct, backend hygiene và tách service trang lớn
status: done
type: refactor
priority: P1
tags: [refactor,backend,frontend]
size: M
template: 4
goal_ref: G1
change: 
depends_on: []
assignee:
branch: refactor/TASK-094-go-mapstruct-backend-hygiene-va-tach-ser
worktree: ../HRM-TASK-094
issue:
created: 2026-12-18
plan_approved: Tùng Nguyễn 2026-12-18 08:45
started: 2026-12-18
done: 2026-12-18
---
# TASK-094 — Gỡ MapStruct, backend hygiene và tách service trang lớn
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
Source: `docs/plan/ROADMAP.md` (mục *Kế hoạch Wave 2 — Luồng Wave 2B*, dòng 89) và `.agent/memory/STATE.md` (mục *Next up #2b*, 2026-12-17).

**Vấn đề & tác động:** Sau khi hoàn tất các tính năng M1–M2 và Wave 1, mã nguồn tồn đọng 4 nhóm nợ kỹ thuật làm chậm thời gian biên dịch, tăng chi phí đọc/sửa code và làm sai lệch giữa tài liệu kiến trúc với thực tế:
1. Phụ thuộc biên dịch `MapStruct 1.6.3` (+ annotation processor) vẫn khai báo trong `backend/pom.xml` và tài liệu kiến trúc (`ADR-0010`), dù toàn bộ codebase không hề dùng.
2. Nhiều dấu vết vệ sinh mã nguồn (11 `@SuppressWarnings` cho luật PMD chưa bật, hàm `trimToNull` nhân bản, Javadoc copy-paste sai trên `AssetService.heldByCaller`, 3 vòng `group*ByCompany` lặp lại trong `EmployeeFacadeImpl`).
3. Ba lớp service backend đã phình gần 500–565 dòng (`RoomBookingService` phải tắt `PMD.GodClass` & `PMD.CyclomaticComplexity`; `AssetService` ôm cả CRUD, Specification truy vấn lẫn I/O ClamAV/S3 ảnh bên trong `@Transactional` và đọc `file.getBytes()` trước khi chặn giới hạn 5 MB; `EmployeeFacadeImpl` chứa trực tiếp logic truy vấn và gộp cả SPI `UnitHeadDirectory`, vi phạm Luật 3 `ADR-0010`).
4. Ba file frontend vượt 420–738 dòng (`DocumentLibraryPage.tsx`, `OutgoingLetterDetailPage.tsx`, `SettlementSection.tsx` nhân bản 2 modal `ReturnModal`/`ConfirmModal`), khó bảo trì và làm tăng độ lặp mã (`jscpd`).

**Kết quả kỳ vọng:** Gỡ sạch `MapStruct` (đồng bộ ADR & tài liệu sống), dọn vệ sinh mã nguồn backend, tách 3 hot-service backend (kèm tách I/O ảnh tài sản khỏi DB TX & chặn dung lượng trước `file.getBytes()`) và tách 3 trang/thành phần frontend lớn theo đúng ranh giới Spring Modulith / ArchUnit / dependency-cruiser, giữ nguyên 100% hành vi API, i18n, route, DOM contract và không xung đột bất kỳ file nào với nhánh Wave 2A song song.

**Dữ liệu đo đạc trực tiếp trong worktree `../HRM-TASK-094` (`2026-12-18`):**
1. **`MapStruct` (0 lần sử dụng):**
   - `grep -rn "mapstruct\|@Mapper" backend/src/` → **0 kết quả**.
   - `find backend/src/main -name "*Mapper*.java"` → **8 lớp mapper Java thuần** nằm trong `internal/service/` (không lớp nào dùng `internal/mapper/` hay annotation MapStruct): `AdvanceMapper`, `CorrespondenceMapper`, `EmployeeMapper`, `importing/EmployeeRowMapper`, `ChecklistResponseMapper`, `TemplateResponseMapper`, `RequestMapper`, `RequestTypeMapper`.
   - `backend/pom.xml`: `<mapstruct.version>1.6.3</mapstruct.version>` (dòng 22), dependency `org.mapstruct:mapstruct` (dòng 103–107), `maven-compiler-plugin` gồm `annotationProcessorPaths` cho `org.mapstruct:mapstruct-processor` (dòng 197–203) và 2 `compilerArgs` (`-Amapstruct.defaultComponentModel=spring`, `-Amapstruct.unmappedTargetPolicy=ERROR`, dòng 204–207); không có annotation processor nào khác trong `pom.xml`.
   - Tài liệu sống còn nhắc `MapStruct`: `docs/adr/0010-cau-truc-code-trong-module-phan-lop-controller-ser.md` (dòng 41, 50, 56), `.agent/rules/project/backend.md` (dòng 37), `.agent/context/ARCHITECTURE.md` (dòng 22), `docs/architecture/project-structure.md` (dòng 51). `docs/architecture/SOLUTION.md` không nhắc `MapStruct` (chỉ có bảng quyết định ở dòng 266 liệt kê `ADR-0010`).
2. **Backend hygiene:**
   - `backend/config/pmd-ruleset.xml` chỉ bật 9 luật: `CognitiveComplexity` (15), `CyclomaticComplexity` (10), `ExcessiveParameterList` (6), `NcssCount` (40), `GodClass`, `EmptyCatchBlock`, `AvoidCatchingThrowable`, `UnusedPrivateMethod`, `UnusedLocalVariable`. Hai luật `PMD.ExcessiveImports` và `PMD.CouplingBetweenObjects` **không được bật**.
   - **11 annotation `@SuppressWarnings` chết** tại:
     - `vn/hrmpig/employee/internal/service/DashboardStatsCalculator.java:29` (`PMD.ExcessiveImports`)
     - `vn/hrmpig/employee/internal/service/DirectoryService.java:48` (`PMD.ExcessiveImports`)
     - `vn/hrmpig/employee/internal/service/EmployeeFacadeImpl.java:49` (`PMD.ExcessiveImports`)
     - `vn/hrmpig/employee/internal/service/assignment/AssignmentService.java:44` (`PMD.ExcessiveImports`, `PMD.CouplingBetweenObjects`)
     - `vn/hrmpig/employee/internal/service/contract/ContractImportService.java:45` (`PMD.ExcessiveImports`)
     - `vn/hrmpig/employee/internal/service/contract/ContractService.java:44` (`PMD.ExcessiveImports`)
     - `vn/hrmpig/onboarding/internal/service/OnboardingChecklistService.java:46` (`PMD.ExcessiveImports`)
     - `vn/hrmpig/onboarding/internal/service/OnboardingLifecycleService.java:39` (`PMD.ExcessiveImports`)
     - `vn/hrmpig/reporting/internal/service/AuditLogQueryService.java:40` (`PMD.ExcessiveImports`)
     - `vn/hrmpig/reporting/internal/service/HeadcountReportService.java:35` (`PMD.ExcessiveImports`)
     - `vn/hrmpig/reporting/internal/service/HrDashboardService.java:54` (`PMD.ExcessiveImports`)
   - `vn/hrmpig/calendar/internal/service/CalendarEventService.java` (255 dòng) khai báo `private static String trimToNull(String)` (dòng 248–254) trùng hoàn toàn với package-private `Texts.trimToNull(String)` trong `vn/hrmpig/calendar/internal/service/Texts.java` (16 dòng).
   - `vn/hrmpig/asset/internal/service/AssetService.java:297` có Javadoc sai trên `heldByCaller(Asset)`: `/** Creates an asset In stock; generates the code when none is given. */`.
   - `vn/hrmpig/employee/internal/service/EmployeeFacadeImpl.java:459–482` lặp 3 phương thức gom nhóm theo `companyId` (`groupEmployeesByCompany`, `groupAssignmentsByCompany`, `groupContractsByCompany`).
3. **3 Hot-Service backend (`wc -l` & grep caller):**
   - `vn/hrmpig/calendar/internal/service/RoomBookingService.java` (**563 dòng**): gắn `@SuppressWarnings({"PMD.GodClass", "PMD.CyclomaticComplexity"})` (dòng 53) và `@SuppressWarnings("PMD.ExcessiveParameterList")` (dòng 76, 9 dependency). Người gọi: `MeetingRoomController`, `RoomBookingWorkflowListener`, `MeetingRoomService`; 0 unit test gọi trực tiếp constructor.
   - `vn/hrmpig/asset/internal/service/AssetService.java` (**493 dòng**): `uploadPhoto` (dòng 253–279, `@Transactional`) gọi `file.getBytes()` trước khi kiểm tra `PHOTO_MAX_BYTES` (5 MB) và giữ DB TX mở trong lúc `attachments.store(...)` quét ClamAV + đẩy S3 và `attachments.delete(previous)`; `photo` (dòng 282–295, `@Transactional(readOnly = true)`) giữ DB TX mở khi `attachments.read(...)` đọc S3. Người gọi: `AssetController`, `AssetFacadeImpl` (chỉ gọi `create`); 0 unit test gọi trực tiếp constructor. Frontend `frontend/src/features/asset/api/errors.ts:15-17` đã ánh xạ sẵn `DOC_FILE_TOO_LARGE`, `DOC_UNSUPPORTED_TYPE`, `DOC_EMPTY_FILE`.
   - `vn/hrmpig/employee/internal/service/EmployeeFacadeImpl.java` (**507 dòng**): cài đồng thời `EmployeeFacade` (15 phương thức) và `UnitHeadDirectory` (3 phương thức), chứa trực tiếp truy vấn và tổng hợp báo cáo (vi phạm Luật 3 `ADR-0010`). Người gọi: 0 caller gọi trực tiếp `EmployeeFacadeImpl`; các module khác chỉ inject `EmployeeFacade` hoặc `List<UnitHeadDirectory>` (`UnitService`, `OrgChartService`).
4. **3 file Frontend lớn (`wc -l` & grep caller):**
   - `frontend/src/features/document/pages/DocumentLibraryPage.tsx` (**738 dòng**): xuất qua `features/document/index.ts`, lazy-load từ `app/router.tsx:163`, có `data-testid="library-file-input"` (dòng 239), test tại `features/document/__tests__/library.test.tsx`.
   - `frontend/src/features/correspondence/pages/OutgoingLetterDetailPage.tsx` (**463 dòng**): xuất qua `features/correspondence/index.ts`, lazy-load từ `app/router.tsx:148`, test tại `features/correspondence/__tests__/outgoing.test.tsx`.
   - `frontend/src/features/advance/components/SettlementSection.tsx` (**423 dòng**): được dùng bởi `features/advance/pages/AdvanceDetailPage.tsx:171`, chứa 2 component gần giống hệt `ReturnModal` (dòng 92–129) và `ConfirmModal` (dòng 131–168), test tại `features/advance/__tests__/advance.test.tsx`.
5. **Ranh giới sở hữu file với Wave 2A song song:** `TASK-094` sở hữu độc quyền `AssetService.java` (bao gồm tách TX ảnh tài sản & chặn `file.getSize()` trong `AssetPhotoService`) và không chạm bất kỳ file nào thuộc Wave 2A (`FileUploadPipeline`/`AttachmentService`, `*Mailer`, `application.yml`, `CacheConfig`, `compose*.yaml`, migration Flyway, các lớp `@Scheduled`, `failed.resubmit` ITs, `LoginPage.test.tsx`).

## 2. Clarifications
- [x] Actor & permission — Giữ nguyên 100% cơ chế phân quyền và phạm vi dữ liệu hiện có: `RoomBooking*` dùng `CalendarGuard` (`CALENDAR:VIEW`, `CALENDAR:DELETE`, người đặt/người được mời); `Asset*` dùng `AssetGuard` (`ASSETS:VIEW/CREATE/UPDATE/DELETE`, người giữ tài sản xem ảnh); `Employee*` dùng `CurrentAccess`/`CallerAccess` và RLS hai lớp (Hibernate `autoEnabled` `TenantFilters` + `TenantAwareDataSource`); FE giữ nguyên kiểm tra `can(me, companyId, ...)` và quyền thư mục `effectivePermission`.
- [x] Data & validation — Không đổi schema DB, không thêm migration Flyway, không đổi request/response DTO hay giới hạn dữ liệu. Riêng `AssetPhotoService.uploadPhoto` bổ sung kiểm tra sớm `file == null || file.isEmpty()` và `file.getSize() > PHOTO_MAX_BYTES` (`5 * 1024 * 1024` byte) **trước** `file.getBytes()` để tránh nạp file quá cỡ vào heap JVM trong khi vẫn trả cùng mã lỗi nghiệp vụ.
- [x] Edge cases — Bảo toàn toàn bộ xử lý biên đã đo: (a) `RoomBookingSlotGuard` giữ khoá hàng `cal_room` (`PESSIMISTIC_WRITE`) sắp xếp theo thứ tự `UUID` khi đổi phòng (`lockTargetRoom`) chống deadlock GiST `40P01` và giữ bẫy `DataIntegrityViolationException` (`SQLState 23P01` / `ex_cal_booking_room_overlap`); (b) `AssetService.update` giữ kiểm tra `version` ném `OptimisticLockingFailureException` → 409; (c) `AssetPhotoService.uploadPhoto` dọn best-effort `attachments.delete(stored.id())` nếu `writeTx` thất bại (tránh file mồ côi khi tài sản bị xoá/lỗi đồng thời) và xoá ảnh cũ `previous` best-effort sau khi `writeTx` commit (log `WARN` nếu xoá S3 lỗi, không rollback bản ghi đã commit); (d) `EmployeeReportingQueryService` và `EmployeeLookupService` giữ nguyên xử lý `null`/rỗng trả `List.of()` / `Map.of()` / `Set.of()`; (e) FE giữ nguyên trạng thái loading/empty/error/success và `data-testid="library-file-input"`.
- [x] Errors — Không đổi hợp đồng lỗi RFC 9457 (`docs/api/openapi.yaml`) hay khóa i18n frontend. Khi `AssetPhotoService` từ chối sớm file rỗng / quá 5 MB trước `file.getBytes()`, dùng hằng mới trong `AssetErrorCode` với `status = 400` và `code() = "DOC_EMPTY_FILE"` / `"DOC_FILE_TOO_LARGE"` (khớp hoàn toàn mã lỗi cũ từ `AttachmentFacade.store` và bảng ánh xạ `frontend/src/features/asset/api/errors.ts:15-17` mà không vi phạm ranh giới module `document.internal`).
- [x] Numbers — Không đổi ngưỡng phân trang (`AssetService.MAX_PAGE_SIZE = 240`), giới hạn ảnh (`PHOTO_MAX_BYTES = 5 MB`), chân trời đặt phòng (`UPCOMING_HORIZON = 400 ngày`, `SUGGESTIONS = 3`), ngưỡng kiểm soát chất lượng (`PMD`: `CyclomaticComplexity <= 10`, `NcssCount <= 40`, `CognitiveComplexity <= 15`; `ESLint`: `max-lines-per-function <= 60`, `complexity <= 10`, `max-params <= 4`; `jscpd <= 3%`; JaCoCo & `c8` ≥ 70%). Quy mô thay đổi ước tính ~5.005 LOC quy đổi (`≤ 8.500` `size_loc_m`), chia 15 checkpoint mỗi bước `≤ 500` `checkpoint_max_loc`.
- [x] State — Không đổi bất kỳ trạng thái hay chuyển đổi trạng thái nào: `RoomBookingStatus` (`PENDING` / `CONFIRMED` / `REJECTED` / `CANCELLED`), `AssetStatus` (`AssetRules`), vòng đời công văn đi (`DRAFT` / `PENDING_APPROVAL` / `NUMBERED` / `PUBLISHED` / `CANCELLED`), vòng đời quyết toán tạm ứng (`DISBURSED` / `PENDING_CONFIRMATION` / `SETTLED`).
- [x] Integrations — `AssetPhotoService` gọi `AttachmentFacade` (`store`, `read`, `delete`) ngoài giao dịch DB bằng `TransactionTemplate` (mô hình đã dùng tại `LibraryDocumentService` và `OrgChartService`; RLS vẫn tự động áp dụng vì `TenantAwareDataSource` đọc `CurrentTenant` mỗi lần mượn kết nối và Hibernate `TenantFilters` bật `autoEnabled`). `RoomBookingWorkflowListener` (`@ApplicationModuleListener` cho `RequestDecided`) chuyển sang gọi `RoomBookingApprovalFlow.handleWorkflowDecision` trong cùng transaction listener đã gán `TenantSessions.apply`. `EmployeeFacade` và `UnitHeadDirectory` giữ nguyên 100% chữ ký public API nên không module ngoài nào bị ảnh hưởng.
- [x] Scope — Chỉ thực hiện các hạng mục Wave 2B nêu trong §1 và tách TX/size-guard trên `AssetPhotoService`. Toàn bộ hạng mục Wave 2A (`FileUploadPipeline`, `AttachmentService`, SMTP/mailer, `application.yml`, Redis cache wiring, `compose*.yaml`, Flyway migrations, `@Scheduled`/`@SchedulerLock`, vá 4 test flake nhẹ), thay đổi OpenAPI, và `ExcelImports.java` nằm rõ ngoài phạm vi (chi tiết ở mục *Out of scope*).

- CONFIRMED: Tạo một ADR mới ở trạng thái `proposed` (số kế tiếp sau `ADR-0025`, khởi tạo bằng `.agent/scripts/kit-new adr` sau khi kế hoạch được duyệt) để sửa đổi riêng điều khoản `MapStruct` của `ADR-0010` (chuẩn hoá mapper Java thuần trong `internal/service/`), kèm ghi chú tham chiếu ngược trên `ADR-0010` và đồng bộ `.agent/rules/project/backend.md`, `.agent/context/ARCHITECTURE.md`, `docs/architecture/project-structure.md`, `docs/architecture/SOLUTION.md` — thay vì sửa đè trực tiếp nội dung lịch sử của `ADR-0010` đã `accepted`. (Tùng Nguyễn, 2026-12-18)
- CONFIRMED: Thực hiện luôn việc tách `AttachmentFacade.store/read/delete` ra khỏi DB TX (bằng `TransactionTemplate`) và chặn `file.getSize() > 5 MB` trước `file.getBytes()` (trả HTTP `400` với mã `DOC_FILE_TOO_LARGE`) trong `AssetPhotoService` thuộc `TASK-094` để sở hữu trọn vẹn `AssetService.java` và đảm bảo 0 xung đột file với nhánh Wave 2A chạy song song. (Tùng Nguyễn, 2026-12-18)
- CONFIRMED: Gỡ bỏ toàn bộ 11 annotation `@SuppressWarnings("PMD.ExcessiveImports")` / `"PMD.CouplingBetweenObjects"` chết (vì 2 luật này chưa bật trong `backend/config/pmd-ruleset.xml`) mà không bật thêm luật PMD mới trong task này; giữ nguyên `@SuppressWarnings("PMD.GodClass")` trên `shared/excel/ExcelImports.java` ngoài phạm vi task. (Tùng Nguyễn, 2026-12-18)

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
- [x] AC1 — Cho backend không còn bất kỳ tham chiếu `mapstruct`/`@Mapper` nào trong `backend/src/` (8 `*Mapper` là class Java thuần), Khi gỡ `<mapstruct.version>`, `org.mapstruct:mapstruct`, `mapstruct-processor` và hai cờ `-Amapstruct.*` khỏi `backend/pom.xml` đồng thời cập nhật tài liệu kiến trúc (`ADR-0026` sửa điều khoản MapStruct của `ADR-0010`, `.agent/rules/project/backend.md`, `.agent/context/ARCHITECTURE.md`, `docs/architecture/project-structure.md`, `docs/architecture/SOLUTION.md`), Thì `mvn -B -DskipTests compile`, `ModularityTest`, `ArchitectureTest` và toàn bộ kiểm thử backend qua xanh mà không có phụ thuộc `MapStruct` trong `backend/pom.xml` hay chỉ dẫn bắt buộc dùng `MapStruct` trong tài liệu hiện hành.
- [x] AC2 — Cho 11 lớp backend đang mang `@SuppressWarnings("PMD.ExcessiveImports")` / `PMD.CouplingBetweenObjects` không bật trong `backend/config/pmd-ruleset.xml`, `CalendarEventService` tự viết lại `trimToNull`, `AssetService.heldByCaller` mang Javadoc sai và `EmployeeFacadeImpl` lặp 3 vòng `group*ByCompany`, Khi gỡ 11 annotation chết, đổi `CalendarEventService` sang dùng `Texts.trimToNull`, sửa Javadoc `heldByCaller` và hợp nhất 3 vòng gom nhóm thành hàm generic `groupByCompany`, Thì `kit-run format_check lint` (`spotless:check`, `checkstyle:check`, `pmd:check`) qua 0 lỗi/0 cảnh báo và các bài test liên quan (`CalendarEventIntegrationTest`, `EmployeeIntegrationTest`, `HeadcountCalculatorTest`, `DashboardStatsCalculatorTest`) giữ nguyên kết quả.
- [x] AC3 — Cho `RoomBookingService` (563 dòng, đang phải tắt `PMD.GodClass` & `PMD.CyclomaticComplexity`), Khi tách thành `RoomBookingService` (~237 dòng, bỏ hoàn toàn `@SuppressWarnings` cho `GodClass`/`CyclomaticComplexity`), `RoomBookingSlotGuard`, `RoomBookingApprovalFlow`, `RoomBookingQueryService` và `RoomBookingViewMapper` (cập nhật `MeetingRoomController` và `RoomBookingWorkflowListener`), Thì `pmd:check`, `ModularityTest`, `ArchitectureTest`, các unit test mới cho lớp tách, `MeetingRoomIntegrationTest`, `RoomBookingIntegrationTest` (gồm 3 kịch bản đồng thời chống deadlock GiST) và `RoomBookingApprovalIntegrationTest` đều qua 100% không đổi hành vi API.
- [x] AC4 — Cho `AssetService` (493 dòng) đang gọi `AttachmentFacade.store/read/delete` bên trong `@Transactional` và gọi `file.getBytes()` trước khi kiểm tra giới hạn 5 MB, Khi tách thành `AssetService` (~245 dòng, giữ nguyên `OptimisticLockingFailureException` → 409), `AssetQueryService` và `AssetPhotoService` (dùng `TransactionTemplate` để chạy `AttachmentFacade` ngoài giao dịch DB, kiểm tra `file.getSize() > 5 MB` trả `400 DOC_FILE_TOO_LARGE` trước `file.getBytes()`, dọn file mới khi ghi DB lỗi và xoá ảnh cũ best-effort sau commit), Thì unit test `AssetPhotoServiceTest` chứng minh không có giao dịch DB mở khi gọi `AttachmentFacade` và không gọi `file.getBytes()` với file > 5 MB, đồng thời `AssetIntegrationTest` và `AssetOpeningImportIntegrationTest` qua 100% không đổi hợp đồng HTTP/mã lỗi.
- [x] AC5 — Cho `EmployeeFacadeImpl` (507 dòng) đang ôm toàn bộ truy vấn và cài cả `EmployeeFacade` lẫn `UnitHeadDirectory`, Khi tách thành delegator mỏng `EmployeeFacadeImpl` (111 dòng, tuân thủ Luật 3 `ADR-0010`), `EmployeeLookupService`, `EmployeeReportingQueryService` và `EmployeeUnitHeadDirectoryImpl` (`implements UnitHeadDirectory`), Thì 0 file ở module gọi khác phải thay đổi, `ModularityTest`, `ArchitectureTest`, unit test `EmployeeReportingQueryServiceTest` và các integration test phụ thuộc (`employee`, `organization`, `reporting`, `attendance`, `calendar`, `workflow`) qua 100%.
- [x] AC6 — Cho 3 file frontend lớn (`DocumentLibraryPage.tsx` 738 dòng, `OutgoingLetterDetailPage.tsx` 463 dòng, `SettlementSection.tsx` 423 dòng), Khi tách `DocumentLibraryPage` (131 dòng) ra `components/library/{FolderTreePanel,libraryColumns,LibraryToolbar,LibraryModals,useLibraryPageState}` (giữ `data-testid="library-file-input"`), tách `OutgoingLetterDetailPage` (151 dòng) ra `components/{OutgoingDraftEditorCard,OutgoingLetterReadViews}` và tách `SettlementSection` (75 dòng) ra `components/{useSettlementSection,SettlementReviewControls}` (hợp nhất `ReturnModal` & `ConfirmModal` thành `SettlementNoteModal`), Thì 0 khóa i18n/route/API thay đổi, `prettier --check`, `eslint --max-warnings=0`, `tsc --noEmit`, `depcruise`, `kit-run dup` (`jscpd` ≤ 3%), `npm run build` và các bộ test `library.test.tsx`, `outgoing.test.tsx`, `advance.test.tsx` (kèm test kiểm `SettlementNoteModal`) qua 100%.
- [x] AC7 — Cho toàn bộ diff của nhánh `TASK-094` cách ly hoàn toàn khỏi danh sách file của nhánh Wave 2A song song, Khi chạy trọn bộ `kit-run format_check lint typecheck arch dup` và `kit-run testcov` (JaCoCo ≥ 70%, `c8` ≥ 70%), Thì tất cả cổng chất lượng, kiến trúc và kiểm thử đều qua 100%.

## Out of scope
- Toàn bộ phạm vi nhánh Wave 2A song song: `FileUploadPipeline` / `AttachmentService` / `EmployeeDocumentService` / `LibraryDocumentService`, tách gọi SMTP khỏi TX (`*Mailer`), cấu hình `application.yml` (Hibernate batching), nối Redis cache (`CacheConfig` / `CacheNames` / `org-unit-tree` / `company-settings` / `leave-types`), `compose*.yaml`, thêm 3 index Flyway (`>= V202612171100`), rà `@SchedulerLock` trên các `@Scheduled`, vá 4 test flake nhẹ (`failed.resubmit`, `LoginPage.test.tsx:118`).
- Thay đổi hợp đồng OpenAPI (`docs/api/openapi.yaml`), sinh lại `frontend/src/shared/api/schema.d.ts`, thêm migration DB, hay thay đổi chuỗi i18n / URL route / luật nghiệp vụ.
- Bật thêm luật PMD hoặc ESLint mới; tách hay sửa `vn/hrmpig/shared/excel/ExcelImports.java` (`@SuppressWarnings("PMD.GodClass")`).

## 3. Solution
### Approach
Thực hiện tái cấu trúc theo đúng nguyên tắc bảo toàn hành vi (zero behaviour regression, ngoại trừ cải thiện an toàn TX & chặn `file.getSize()` ở `AssetPhotoService`), tuân thủ `ADR-0002`, `ADR-0003`, `ADR-0010`, `.agent/rules/project/backend.md`, `.agent/rules/project/frontend.md` và `.agent/rules/project/modules.md`:

1. **Gỡ `MapStruct` & đồng bộ tài liệu kiến trúc:**
   - Gỡ `<mapstruct.version>`, phụ thuộc `org.mapstruct:mapstruct`, khối `<annotationProcessorPaths>` (`mapstruct-processor`) và khối `<compilerArgs>` (`-Amapstruct.*`) khỏi `backend/pom.xml` (giữ nguyên `<parameters>true</parameters>` trong `maven-compiler-plugin`).
   - Sau khi người dùng duyệt kế hoạch và xác nhận ASSUMPTION #1, tạo ADR mới (số kế tiếp sau `ADR-0025`, trạng thái `proposed`) bằng `.agent/scripts/kit-new adr`, ghi nhận việc gỡ MapStruct và chuẩn hoá các lớp mapper Java thuần đặt trong `internal/service/`; thêm tham chiếu ngược trên `ADR-0010` và cập nhật `.agent/rules/project/backend.md`, `.agent/context/ARCHITECTURE.md`, `docs/architecture/project-structure.md`, `docs/architecture/SOLUTION.md`.
2. **Backend hygiene:**
   - Xoá 11 annotation `@SuppressWarnings` chết cho `PMD.ExcessiveImports` / `PMD.CouplingBetweenObjects` (10 lớp ở Slice 1; `EmployeeFacadeImpl` dọn luôn ở Slice 4).
   - Trong `CalendarEventService`: xoá phương thức `private static String trimToNull(String)` (dòng 248–254) và gọi trực tiếp package-private `Texts.trimToNull(...)` cùng package `vn.hrmpig.calendar.internal.service`.
   - Sửa Javadoc copy-paste sai trên `heldByCaller(Asset)` khi di chuyển sang `AssetPhotoService`.
   - Hợp nhất 3 hàm `groupEmployeesByCompany`, `groupAssignmentsByCompany`, `groupContractsByCompany` thành một hàm generic `private static <T> Map<UUID, List<T>> groupByCompany(List<T> rows, Function<T, UUID> companyIdOf)` trong `EmployeeReportingQueryService`.
3. **Tách 3 Hot-Service backend (toàn bộ lớp mới nằm trong `internal/service/`, tuân thủ ArchUnit & Spring Modulith):**
   - **Module `calendar` — tách `RoomBookingService` (563 L → ~165 L):**
     - `RoomBookingViewMapper` (package-private `@Component`, ~75 L): `toResponse(booking, room, invitees, caller)`, `toScheduleItem(booking, names, caller)`, `inviteeIds(booking)`, `eventEmployees(booking, invitees)`, `nameOf(...)`.
     - `RoomBookingQueryService` (package-private `@Service`, `@Transactional(readOnly = true)`, ~95 L): `get(bookingId)`, `mine(companyId, from)`, `schedule(companyId, date)`. `MeetingRoomController` gọi trực tiếp `RoomBookingQueryService` cho 3 endpoint đọc này.
     - `RoomBookingApprovalFlow` (package-private `@Service`, ~110 L): `route(booking, room, invitees)`, `applyRouting(booking, room, invitees, moved)`, `cancelOpenRequest(booking)`, `@Transactional public void handleWorkflowDecision(RequestDecided event)` + `applyDecision(...)`. `RoomBookingWorkflowListener` đổi dependency sang `RoomBookingApprovalFlow`.
     - `RoomBookingSlotGuard` (package-private `@Component`, ~135 L): bảo toàn nguyên vẹn cơ chế `TASK-090` — `lockBookableRoom`, `lockTargetRoom` (so sánh `currentRoomId.compareTo(targetRoomId) < 0` để khoá `PESSIMISTIC_WRITE` theo thứ tự `UUID` nhất quán), `lockRoom`, `ensureFree` (gợi ý `FreeSlotFinder` tối đa 3 khung giờ), `flushGuarded` (bắt `SQLState 23P01` hoặc thông điệp chứa `ex_cal_booking_room_overlap` → `409 CAL_BOOKING_CONFLICT`).
     - `RoomBookingService` (`public @Service`, ~165 L): giữ 4 thao tác ghi `@Transactional`: `create`, `update`, `cancel`, `cancelUpcomingInRoom` (`MeetingRoomService` giữ nguyên 0 thay đổi); **gỡ hoàn toàn `@SuppressWarnings({"PMD.GodClass", "PMD.CyclomaticComplexity"})`**.
   - **Module `asset` — tách `AssetService` (493 L → ~215 L) + tách TX & size-guard trên `AssetPhotoService`:**
     - `AssetErrorCode`: mở rộng enum hỗ trợ mã chuỗi tường minh (như `DocumentErrorCode`), thêm `ASSET_PHOTO_EMPTY(HttpStatus.BAD_REQUEST, "DOC_EMPTY_FILE")` và `ASSET_PHOTO_TOO_LARGE(HttpStatus.BAD_REQUEST, "DOC_FILE_TOO_LARGE")` để giữ nguyên HTTP `400` + mã lỗi mà `frontend/src/features/asset/api/errors.ts` đã ánh xạ mà không import `document.internal`.
     - `AssetQueryService` (package-private `@Service`, `@Transactional(readOnly = true)`, ~180 L): `list`, `get`, `history`, `mine`, cùng helper package-private `find(id)`, `toResponse(asset)`, `mapperFor`, `holdersOf`, `Specification<Asset> matching(...)`, `blankToNull(...)`.
     - `AssetPhotoService` (package-private `@Service`, ~130 L): inject `AssetRepository`, `AssetGuard`, `AssetQueryService`, `EmployeeFacade`, `AttachmentFacade`, `PlatformTransactionManager` (khởi tạo 2 `TransactionTemplate`: `readTx` đặt `setReadOnly(true)` và `writeTx`, **không** đặt `@Transactional` trên method public):
       - `uploadPhoto(UUID id, MultipartFile file)`:
         1. `readTx.execute(...)`: tải `Asset` (`find(id)`), kiểm `guard.require(companyId, Action.UPDATE)`, trả `companyId` (bảo toàn 404/403 trước khi kiểm file).
         2. **Ngoài DB TX**: kiểm `file == null || file.isEmpty()` → ném `BusinessException(AssetErrorCode.ASSET_PHOTO_EMPTY, ...)` và `file.getSize() > PHOTO_MAX_BYTES` → ném `BusinessException(AssetErrorCode.ASSET_PHOTO_TOO_LARGE, ...)` **trước khi gọi `file.getBytes()`**; đọc bytes và gọi `attachments.store(companyId, "asset", file.getOriginalFilename(), bytes, PHOTO_TYPES, PHOTO_MAX_BYTES)`.
         3. `writeTx.execute(...)`: tải lại `Asset`, kiểm thuộc đúng `companyId`, lưu `previous = asset.getPhotoAttachmentId()`, cập nhật `asset.setPhotoAttachmentId(stored.id())`, `assets.saveAndFlush(asset)`, trả `(previous, queries.toResponse(saved))`. Nếu khối `writeTx` ném `RuntimeException`, chạy cleanup best-effort `attachments.delete(stored.id())` (bọc `try/catch` log `WARN`) rồi ném lại lỗi ban đầu.
         4. **Ngoài DB TX (sau commit)**: nếu `previous != null`, gọi best-effort `attachments.delete(previous)` (bọc `try/catch` log `WARN` để không làm lỗi request đã commit).
       - `photo(UUID id)`:
         1. `readTx.execute(...)`: tải `Asset`, kiểm `guard.can(companyId, Action.VIEW) || heldByCaller(asset)` (sửa đúng Javadoc `heldByCaller`), kiểm `photoAttachmentId != null`, trả `photoAttachmentId`.
         2. **Ngoài DB TX**: gọi `attachments.read(photoAttachmentId).orElseThrow(...)`.
     - `AssetService` (`public @Service`, ~215 L): giữ `create`, `update` (bảo toàn `OptimisticLockingFailureException` → 409), `assign`, `takeBack`, `changeStatus` (`AssetFacadeImpl` không phải sửa bất kỳ dòng nào). `AssetController` inject thêm `AssetQueryService` và `AssetPhotoService`.
   - **Module `employee` — tách `EmployeeFacadeImpl` (507 L → ~115 L, 0 caller thay đổi):**
     - `EmployeeUnitHeadDirectoryImpl` (package-private `@Service implements UnitHeadDirectory`, ~50 L): chứa `mayHead`, `names`, `activeNames` (`@Transactional(readOnly = true)`). Spring tự inject bean này vào `List<UnitHeadDirectory>` của `UnitService` và `OrgChartService`.
     - `EmployeeReportingQueryService` (package-private `@Service`, ~170 L): chứa `headcountStats`, `hrDashboardStats`, `unitHeadcountStats`, `filterByCallerScope`, `visibleUnitIds` và hàm generic `groupByCompany`.
     - `EmployeeLookupService` (package-private `@Service`, ~180 L): chứa 12 phương thức tra cứu/liên kết còn lại (`profile`, `profileByAccount`, `summary`, `activeEmployees`, `activeProfiles`, `activeBirthdays`, `contractsEndingBetween`, `employedBetween`, `linkAttendanceCode`, `attendanceCodeMap`, `employeeLabels`, `employeeRelatedTargets`, `toProfile`, `toSummary`).
     - `EmployeeFacadeImpl` (package-private `@Service implements EmployeeFacade`, ~115 L): delegator mỏng chỉ gọi `EmployeeLookupService` và `EmployeeReportingQueryService` — tuân thủ 100% Luật 3 `ADR-0010`, gỡ bỏ `@SuppressWarnings("PMD.ExcessiveImports")`.
4. **Tách 3 file Frontend lớn (bảo toàn 100% export công khai, DOM contract, i18n, ESLint strict, `depcruise`, `jscpd`):**
   - `frontend/src/features/document/pages/DocumentLibraryPage.tsx` (738 L → ~110 L) tách ra `frontend/src/features/document/components/library/`:
     - `FolderTreePanel.tsx` (~95 L): `toTreeData`, `FolderTreePanel`.
     - `libraryColumns.tsx` (~130 L): `ActionCtx`, `renderTrashActions`, `renderDocActions`, `buildLibraryColumns`.
     - `LibraryToolbar.tsx` (~100 L): `UploadButton` (**giữ nguyên `data-testid="library-file-input"`**), `LibraryToolbar`.
     - `LibraryModals.tsx` (~65 L): `LibraryModals` (xuất type `LibraryModalsProps`).
     - `useLibraryPageState.ts` (~215 L): `findFolder`, `folderRights`, `pickDocState`, `openLibraryTarget`, `useLibraryData`, `useLibraryActions`, `buildTrashHandlers`, `useLibraryPageState` (khai báo kiểu trả về tường minh theo `@typescript-eslint/explicit-module-boundary-types`).
   - `frontend/src/features/correspondence/pages/OutgoingLetterDetailPage.tsx` (463 L → ~135 L) tách ra `frontend/src/features/correspondence/components/`:
     - `OutgoingDraftEditorCard.tsx` (~175 L): `DraftEditValues`, `DraftEditorFields`, `useDraftEditorActions`, `OutgoingDraftEditorCard`.
     - `OutgoingLetterReadViews.tsx` (~155 L): `OutgoingDetailHeader`, `OutgoingMetadataCard`, `stepItem`, `OutgoingTimelineCard`.
   - `frontend/src/features/advance/components/SettlementSection.tsx` (423 L → ~85 L) tách ra `frontend/src/features/advance/components/`:
     - `useSettlementSection.ts` (~155 L): `toEditableLines`, `initialReceipts`, `useSettlementActions`, `useSettlementSectionState` (khai báo interface `SettlementSectionState` tường minh).
     - `SettlementReviewControls.tsx` (~155 L): `BalanceSummary`, `SettlementReturnBanner`, `SettlementFooterBar`, `SettlementDialogs`, hợp nhất 2 modal trùng lặp `ReturnModal` & `ConfirmModal` thành một component nội bộ `SettlementNoteModal` (`title`, `okText`, `placeholder`, `open`, `pending`, `onClose`, `onSubmit`) — giảm bản sao mã trong báo cáo `jscpd`.
   - Mọi hàm mới/tách đảm bảo `max-lines-per-function <= 60`, `complexity <= 10`, `max-params <= 4`, không tạo import vòng hay phá ranh giới feature (`depcruise`).

### Alternatives considered
1. **Giữ `MapStruct` và chuyển đổi 8 `*Mapper` hiện hữu sang `@Mapper` interface:** Loại vì toàn bộ 8 mapper đều ánh xạ sang Java `record` gọn nhẹ, đôi khi kết hợp tra cứu/format cục bộ; ép dùng `MapStruct` tạo thêm chi phí annotation processor lúc build, khó đọc/debug và không mang lại lợi ích thực tế ở dự án này.
2. **Sửa đè trực tiếp nội dung `ADR-0010` đã `accepted` thay vì tạo ADR sửa đổi mới:** Loại vì quy ước quản trị ADR của dự án giữ nguyên quyết định lịch sử đã duyệt và tạo ADR mới thay thế/sửa đổi (tiền lệ `ADR-0017` nâng cấp `ADR-0009`, `ADR-0018` thay thế `ADR-0006`). Nếu người dùng thích sửa trực tiếp `ADR-0010`, ASSUMPTION #1 cho phép quyết định ngay ở bước duyệt kế hoạch.
3. **Để phần tách TX & chặn `file.getSize()` của `AssetService.uploadPhoto` sang nhánh Wave 2A (`TASK-093`):** Loại vì hai nhánh chạy song song trên 2 worktree độc lập — cả hai cùng sửa `AssetService.java` chắc chắn gây xung đột merge nặng. Gom gọn phần TX/size-guard vào `AssetPhotoService` của `TASK-094` giúp phân chia ranh giới sở hữu file tuyệt đối 100% không chồng lấn.
4. **Dùng `@Transactional` ở `AssetPhotoService` và tách `AttachmentFacade` ra sự kiện bất đồng bộ:** Loại vì upload ảnh tài sản cần phản hồi đồng bộ kết quả quét virus/định dạng ngay cho người dùng (400/422 nếu không hợp lệ hoặc có mã độc) và cập nhật `hasPhoto: true` trong response HTTP 200; dùng `TransactionTemplate` (giống `LibraryDocumentService`) giải phóng kết nối DB trong suốt I/O ClamAV/S3 mà vẫn giữ hợp đồng đồng bộ.

### Touches
- **Build & Hygiene (Backend):**
  - Sửa: `backend/pom.xml`, `backend/src/main/java/vn/hrmpig/calendar/internal/service/CalendarEventService.java`, cùng 10 lớp gỡ `@SuppressWarnings` chết (`DashboardStatsCalculator`, `DirectoryService`, `AssignmentService`, `ContractImportService`, `ContractService`, `OnboardingChecklistService`, `OnboardingLifecycleService`, `AuditLogQueryService`, `HeadcountReportService`, `HrDashboardService`).
- **Module `calendar` (người gọi: `MeetingRoomController`, `RoomBookingWorkflowListener`; `MeetingRoomService` không đổi):**
  - Sửa: `RoomBookingService.java`, `MeetingRoomController.java`, `RoomBookingWorkflowListener.java`.
  - Tạo mới (`calendar/internal/service/`): `RoomBookingSlotGuard.java`, `RoomBookingApprovalFlow.java`, `RoomBookingQueryService.java`, `RoomBookingViewMapper.java`.
  - Test mới (`backend/src/test/java/vn/hrmpig/calendar/internal/service/`): `RoomBookingSlotGuardTest.java`, `RoomBookingApprovalFlowTest.java`.
- **Module `asset` (người gọi: `AssetController`; `AssetFacadeImpl` không đổi):**
  - Sửa: `AssetService.java`, `AssetController.java`, `AssetErrorCode.java`.
  - Tạo mới (`asset/internal/service/`): `AssetQueryService.java`, `AssetPhotoService.java`.
  - Test mới (`backend/src/test/java/vn/hrmpig/asset/internal/service/`): `AssetPhotoServiceTest.java`.
- **Module `employee` (người gọi ngoài module: 0 thay đổi — giữ nguyên `EmployeeFacade` và `UnitHeadDirectory`):**
  - Sửa: `EmployeeFacadeImpl.java`.
  - Tạo mới (`employee/internal/service/`): `EmployeeLookupService.java`, `EmployeeReportingQueryService.java`, `EmployeeUnitHeadDirectoryImpl.java`.
  - Test mới (`backend/src/test/java/vn/hrmpig/employee/internal/service/`): `EmployeeReportingQueryServiceTest.java`.
- **Frontend (`document`, `correspondence`, `advance` — 0 thay đổi `index.ts`, `router.tsx`, `AdvanceDetailPage.tsx`, i18n, API hooks):**
  - Sửa: `frontend/src/features/document/pages/DocumentLibraryPage.tsx`, `frontend/src/features/correspondence/pages/OutgoingLetterDetailPage.tsx`, `frontend/src/features/advance/components/SettlementSection.tsx`, `frontend/src/features/advance/__tests__/advance.test.tsx`.
  - Tạo mới: `frontend/src/features/document/components/library/{FolderTreePanel.tsx,libraryColumns.tsx,LibraryToolbar.tsx,LibraryModals.tsx,useLibraryPageState.ts}`, `frontend/src/features/correspondence/components/{OutgoingDraftEditorCard.tsx,OutgoingLetterReadViews.tsx}`, `frontend/src/features/advance/components/{useSettlementSection.ts,SettlementReviewControls.tsx}`.
- **Tài liệu sống (cập nhật trong nhánh sau khi duyệt kế hoạch):**
  - Tạo mới: 1 file ADR (`proposed`, kế tiếp sau `ADR-0025`) qua `.agent/scripts/kit-new adr`, `docs/qa/TASK-094.md`.
  - Sửa: `.agent/memory/DECISIONS.md`, `docs/adr/0010-cau-truc-code-trong-module-phan-lop-controller-ser.md` (ghi chú tham chiếu), `.agent/rules/project/backend.md`, `.agent/context/ARCHITECTURE.md`, `docs/architecture/project-structure.md`, `docs/architecture/SOLUTION.md`, `docs/modules/calendar.md`, `docs/modules/asset.md`, `docs/modules/employee.md`.
- **Database / OpenAPI / Wave 2A:** 0 migration Flyway, 0 sửa `docs/api/openapi.yaml`, 0 file chạm phạm vi Wave 2A.

### Risks
1. **Hồi quy deadlock GiST đặt phòng họp (`40P01`) hoặc sai gợi ý khung trống khi tách `RoomBookingSlotGuard`:** Nếu thứ tự khoá `UUID` (`currentRoomId.compareTo(targetRoomId) < 0`) hoặc bẫy `SQLState 23P01` bị đổi, race condition đồng thời sẽ làm trả 500 thay vì 409. **Phát hiện:** Unit test `RoomBookingSlotGuardTest` kiểm thứ tự khoá 2 chiều + `RoomBookingIntegrationTest` (3 bài test đồng thời `concurrentOverlapOnlyOneWins`, `concurrentMoveToSameSlotOnlyOneWins`, `concurrentCrossRoomSwapDoesNotDeadlock`). **Rollback:** `kit-task rollback` về checkpoint trước Slice 2.
2. **File mồ côi trên S3 hoặc sai RLS/lỗi 500 khi tách TX trong `AssetPhotoService`:** Khi tách `attachments.store`/`delete` khỏi DB TX, nếu `writeTx` thất bại sau khi `store` đã ghi S3 hoặc `delete(previous)` lỗi sau commit, có thể rò rỉ file hoặc làm hỏng response. **Phát hiện:** Unit test `AssetPhotoServiceTest` kiểm mọi nhánh (không mở TX khi gọi `AttachmentFacade`, từ chối > 5 MB không gọi `file.getBytes()`, cleanup file mới khi `writeTx` ném lỗi, nuốt & log `WARN` khi xoá ảnh cũ lỗi) + `AssetIntegrationTest` (gồm kiểm rò rỉ chéo công ty & `storesPhotoThroughAttachments`). **Rollback:** `kit-task rollback` về checkpoint trước Slice 3.
3. **Mất đăng ký Spring bean `UnitHeadDirectory` khi tách khỏi `EmployeeFacadeImpl`:** Nếu quên `@Service` trên `EmployeeUnitHeadDirectoryImpl` hoặc lỗi proxy `@Transactional`, `UnitService` và `OrgChartService` nhận danh sách rỗng hoặc sai kết quả kiểm trưởng đơn vị. **Phát hiện:** `ModularityTest`, `ArchitectureTest` và integration test module `organization` (`DirectoryAndOrgChartIntegrationTest`, `OrganizationApiIntegrationTest`).
4. **Vỡ ràng buộc ESLint strict / `depcruise` / DOM selector khi tách 3 file FE:** Quên kiểu trả về tường minh (`explicit-module-boundary-types`), vượt `max-lines-per-function: 60`, tạo phụ thuộc vòng giữa `DocumentLibraryPage` và `components/library/*`, hoặc mất `data-testid="library-file-input"`. **Phát hiện:** Chạy `prettier`, `eslint --max-warnings=0`, `tsc --noEmit`, `depcruise`, `jscpd`, `vitest` ở từng checkpoint Slice 5–7.
5. **Vượt ngân sách `checkpoint_max_loc` (500 dòng/checkpoint) khi di chuyển code giữa file:** Vì `kit-task` tính `max(added, removed)` trên mỗi file, mỗi lần tách 400 dòng sẽ tính ~800 LOC nếu gom trong 1 commit. **Giảm thiểu:** Chia thành 15 checkpoint nhỏ gọn (mỗi checkpoint ~40–445 LOC quy đổi, tổng ~5.005 LOC ≤ 8.500 `size_loc_m`), kiểm `kit-task size` trước mỗi checkpoint.

### Slices
Mỗi slice kết thúc xanh (`kit-run format_check lint typecheck` + test mục tiêu) và ghi checkpoint (`≤ 500` LOC quy đổi/checkpoint; tổng ~5.005 LOC ≤ 8.500 `size_loc_m`):

1. **Slice 1 (~40 LOC) — Gỡ MapStruct + Backend Hygiene + ADR/tài liệu MapStruct:** Gỡ `MapStruct` khỏi `backend/pom.xml`, gỡ 10 `@SuppressWarnings` chết (`PMD.ExcessiveImports` / `CouplingBetweenObjects`), đổi `CalendarEventService` dùng `Texts.trimToNull`, tạo ADR mới kế tiếp sau `ADR-0025` (`proposed`) và đồng bộ tài liệu kiến trúc → `mvn compile` + `pmd:check` + `checkstyle:check` + `CalendarEventIntegrationTest` → checkpoint.
2. **Slice 2a (~380 LOC) — `RoomBooking`: tách `RoomBookingViewMapper` & `RoomBookingQueryService`:** Tách mapping + `get`/`mine`/`schedule` khỏi `RoomBookingService`, cập nhật `MeetingRoomController` → `check` + `RoomBookingIntegrationTest` → checkpoint.
3. **Slice 2b (~240 LOC) — `RoomBooking`: viết test + tách `RoomBookingApprovalFlow`:** Viết `RoomBookingApprovalFlowTest` (red → green), tách luồng duyệt & `handleWorkflowDecision`, cập nhật `RoomBookingWorkflowListener` → `check` + `RoomBookingApprovalIntegrationTest` → checkpoint.
4. **Slice 2c (~320 LOC) — `RoomBooking`: viết test + tách `RoomBookingSlotGuard` & gỡ PMD suppressions:** Viết `RoomBookingSlotGuardTest` (red → green), tách khoá phòng theo thứ tự `UUID` + kiểm trùng + `flushGuarded`, đưa `RoomBookingService` về ~165 dòng và gỡ `@SuppressWarnings({"PMD.GodClass", "PMD.CyclomaticComplexity"})` → `check` + `ModularityTest` + `ArchitectureTest` + toàn bộ IT `calendar` → checkpoint.
5. **Slice 3a (~305 LOC) — `Asset`: viết test + tách `AssetPhotoService` (TX-safe & size-guard):** Thêm `ASSET_PHOTO_EMPTY` / `ASSET_PHOTO_TOO_LARGE` vào `AssetErrorCode`, viết `AssetPhotoServiceTest` (red → green: không mở TX khi gọi `AttachmentFacade`, chặn > 5 MB không gọi `file.getBytes()`, dọn file mới khi DB lỗi, xoá ảnh cũ best-effort sau commit), tách `AssetPhotoService`, sửa Javadoc `heldByCaller`, cập nhật `AssetController` → `check` + `AssetIntegrationTest` → checkpoint.
6. **Slice 3b (~390 LOC) — `Asset`: tách `AssetQueryService`:** Tách `list`, `get`, `history`, `mine`, `matching`, `mapperFor`, `holdersOf`, đưa `AssetService` về ~215 dòng, cập nhật `AssetController` & `AssetPhotoService` → `check` + `AssetIntegrationTest` + `AssetOpeningImportIntegrationTest` → checkpoint.
7. **Slice 4a (~445 LOC) — `Employee`: viết test + tách `EmployeeUnitHeadDirectoryImpl` & `EmployeeReportingQueryService`:** Viết `EmployeeReportingQueryServiceTest` (red → green, kiểm `groupByCompany` generic & lọc phạm vi), tách `EmployeeUnitHeadDirectoryImpl` (`UnitHeadDirectory`) và `EmployeeReportingQueryService`, gỡ `@SuppressWarnings("PMD.ExcessiveImports")` trên `EmployeeFacadeImpl` → `check` + IT `employee`/`organization`/`reporting` → checkpoint.
8. **Slice 4b (~360 LOC) — `Employee`: tách `EmployeeLookupService` & hoàn thiện delegator `EmployeeFacadeImpl`:** Tách 12 phương thức tra cứu sang `EmployeeLookupService`, rút gọn `EmployeeFacadeImpl` về ~115 dòng delegator thuần (Luật 3 `ADR-0010`) → `check` + `ModularityTest` + `ArchitectureTest` → checkpoint.
9. **Slice 5a (~435 LOC) — FE `DocumentLibraryPage`: tách `FolderTreePanel.tsx` & `libraryColumns.tsx`:** Di chuyển cây thư mục và cấu hình cột/hành động bảng sang `components/library/` → `prettier` + `eslint` + `tsc` + `depcruise` + `library.test.tsx` → checkpoint.
10. **Slice 5b (~320 LOC) — FE `DocumentLibraryPage`: tách `LibraryToolbar.tsx` & `LibraryModals.tsx`:** Di chuyển thanh công cụ (giữ `data-testid="library-file-input"`) và nhóm modal sang `components/library/` → `prettier` + `eslint` + `tsc` + `depcruise` + `library.test.tsx` → checkpoint.
11. **Slice 5c (~435 LOC) — FE `DocumentLibraryPage`: tách `useLibraryPageState.ts`:** Di chuyển state/data/action hooks sang `components/library/useLibraryPageState.ts`, rút gọn `DocumentLibraryPage.tsx` về ~110 dòng → `prettier` + `eslint` + `tsc` + `depcruise` + `library.test.tsx` → checkpoint.
12. **Slice 6a (~340 LOC) — FE `OutgoingLetterDetailPage`: tách `OutgoingDraftEditorCard.tsx`:** Di chuyển form sửa dự thảo & hook lưu/trình duyệt sang `components/OutgoingDraftEditorCard.tsx` → `prettier` + `eslint` + `tsc` + `depcruise` + `outgoing.test.tsx` → checkpoint.
13. **Slice 6b (~315 LOC) — FE `OutgoingLetterDetailPage`: tách `OutgoingLetterReadViews.tsx`:** Di chuyển header, metadata card, timeline sang `components/OutgoingLetterReadViews.tsx`, rút gọn `OutgoingLetterDetailPage.tsx` về ~135 dòng → `prettier` + `eslint` + `tsc` + `depcruise` + `outgoing.test.tsx` → checkpoint.
14. **Slice 7a (~310 LOC) — FE `SettlementSection`: tách `useSettlementSection.ts`:** Di chuyển state & mutation actions sang `components/useSettlementSection.ts` → `prettier` + `eslint` + `tsc` + `depcruise` + `advance.test.tsx` → checkpoint.
15. **Slice 7b (~370 LOC) — FE `SettlementSection`: tách `SettlementReviewControls.tsx` + hợp nhất `SettlementNoteModal` + verify cuối:** Di chuyển footer/banner/dialogs sang `components/SettlementReviewControls.tsx`, gộp `ReturnModal` & `ConfirmModal` thành `SettlementNoteModal`, bổ sung test kiểm modal trả lại/xác nhận, rút gọn `SettlementSection.tsx` về ~85 dòng, cập nhật `docs/modules/{calendar,asset,employee}.md` → chạy trọn bộ `kit-run format_check lint typecheck arch dup` & `kit-run testcov` → checkpoint.

## 4. Test plan
Chi tiết toàn bộ ca kiểm thử theo Bộ 6 Ca Kiểm Thử (Core 6 Test Matrix) và ánh xạ 1:1 tới AC1–AC7 được lập tại [docs/qa/TASK-094.md](../../docs/qa/TASK-094.md).

Chiến lược TDD Red-to-Green:
- Viết trước unit test mới cho các biên/hành vi trọng yếu của lớp tách (`AssetPhotoServiceTest` — kiểm tra không có TX mở khi gọi `AttachmentFacade`, chặn > 5 MB không gọi `file.getBytes()`, cleanup file mồ côi & xoá ảnh cũ sau commit; `RoomBookingSlotGuardTest` — kiểm thứ tự khoá UUID 2 chiều & bẫy `23P01`; `RoomBookingApprovalFlowTest` — kiểm định tuyến duyệt & xử lý `RequestDecided`; `EmployeeReportingQueryServiceTest` — kiểm `groupByCompany` generic & lọc phạm vi; bổ sung kịch bản trả lại/xác nhận `SettlementNoteModal` trong `advance.test.tsx`).
- Chạy đầy đủ kiểm thử hồi quy hiện hữu (integration test backend Testcontainers, `ModularityTest`, `ArchitectureTest`, Vitest `library.test.tsx` / `outgoing.test.tsx` / `advance.test.tsx`) và toàn bộ cổng chất lượng `format_check`, `lint`, `typecheck`, `arch`, `dup`, `testcov`.

## 5. Implementation steps
1. [x] Slice 1 (`cp-3`) — Gỡ MapStruct + 10 PMD suppressions chết + `CalendarEventService` dùng `Texts.trimToNull` + `ADR-0026` (`proposed`) & đồng bộ tài liệu sống.
2. [x] Slice 2a–2c (`cp-4`..`cp-6`) — Tách `RoomBookingService` (563 → 237 dòng, 5 lớp + `RoomBookingApprovalFlowTest` & `RoomBookingSlotGuardTest` + gỡ `PMD.GodClass`/`PMD.CyclomaticComplexity`).
3. [x] Slice 3a–3b (`cp-7`..`cp-8`) — Tách `AssetService` (493 → 245 dòng, `AssetQueryService` + `AssetPhotoService` TX-safe & size-guard + `AssetPhotoServiceTest`).
4. [x] Slice 4a–4c (`cp-9`..`cp-11`) — Tách `EmployeeFacadeImpl` (507 → 111 dòng delegator thuần + `EmployeeUnitHeadDirectoryImpl` + `EmployeeReportingQueryService` + `EmployeeLookupService` + `EmployeeReportingQueryServiceTest`).
5. [x] Slice 5a–5d (`cp-12`..`cp-15`) — Tách `DocumentLibraryPage.tsx` (738 → 131 dòng + 5 file trong `components/library/`).
6. [x] Slice 6a–6b (`cp-16`..`cp-17`) — Tách `OutgoingLetterDetailPage.tsx` (463 → 151 dòng + 2 file trong `components/`).
7. [x] Slice 7a–7b (`cp-18`..`cp-19`) — Tách `SettlementSection.tsx` (423 → 75 dòng + 2 file trong `components/`, hợp nhất `SettlementNoteModal` + test) + cập nhật module docs + xử lý phát hiện review độc lập (`MAJOR 1 fixed`, `MINOR 1 fixed`, 3 NIT) + kiểm chứng tổng (`format_check`, `lint`, `typecheck`, `arch`, `dup`, `docs`, `testcov`).

## 7. Result
**Thay đổi chính (trước → sau):**
- **Gỡ `MapStruct` & đồng bộ kiến trúc:** Xoá `<mapstruct.version>`, `org.mapstruct:mapstruct`, `mapstruct-processor` và `-Amapstruct.*` khỏi `backend/pom.xml`; tạo `ADR-0026` (`accepted` bởi Tùng Nguyễn ngày 2026-12-18 qua `kit-adr accept 0026`) sửa đổi điều khoản MapStruct của `ADR-0010` và đồng bộ `.agent/rules/project/backend.md`, `.agent/context/ARCHITECTURE.md`, `docs/architecture/project-structure.md`, `docs/architecture/SOLUTION.md`.
- **Backend hygiene:** Gỡ 11 `@SuppressWarnings` chết (`PMD.ExcessiveImports` / `PMD.CouplingBetweenObjects`); `CalendarEventService` tái dùng `Texts.trimToNull`; sửa Javadoc `heldByCaller` trong `AssetPhotoService`; hợp nhất 3 vòng `group*ByCompany` thành hàm generic `groupByCompany` trong `EmployeeReportingQueryService`.
- **Tách 3 hot-service backend (0 thay đổi API / 0 xung đột Wave 2A):**
  - `RoomBookingService`: **563 → 237 dòng** (gỡ hoàn toàn `@SuppressWarnings({"PMD.GodClass", "PMD.CyclomaticComplexity"})`), tách sang `RoomBookingSlotGuard` (136 L, bảo toàn khoá UUID-ordered `PESSIMISTIC_WRITE` + bẫy `23P01` của `TASK-090`), `RoomBookingApprovalFlow` (137 L), `RoomBookingQueryService` (105 L), `RoomBookingViewMapper` (124 L); cập nhật `MeetingRoomController`, `RoomBookingWorkflowListener`.
  - `AssetService`: **493 → 245 dòng** (bảo toàn `OptimisticLockingFailureException` 409), tách sang `AssetQueryService` (240 L) và `AssetPhotoService` (165 L — chạy `AttachmentFacade.store/read/delete` ngoài DB TX bằng `TransactionTemplate`, chặn `file.getSize() > 5 MB` trả `400 DOC_FILE_TOO_LARGE` trước `file.getBytes()`, dọn file mồ côi khi ghi DB lỗi và xoá ảnh cũ best-effort sau commit); cập nhật `AssetController`, `AssetErrorCode`.
  - `EmployeeFacadeImpl`: **507 → 111 dòng** (delegator mỏng tuân thủ Luật 3 `ADR-0010`), tách sang `EmployeeLookupService` (242 L), `EmployeeReportingQueryService` (236 L), `EmployeeUnitHeadDirectoryImpl` (56 L, `implements UnitHeadDirectory`) với **0 thay đổi ở mọi module gọi**.
- **Tách 3 file Frontend lớn (0 thay đổi route/i18n/API/DOM contract):**
  - `DocumentLibraryPage.tsx`: **738 → 131 dòng** + 5 file trong `components/library/` (giữ nguyên `data-testid="library-file-input"`).
  - `OutgoingLetterDetailPage.tsx`: **463 → 151 dòng** + `OutgoingDraftEditorCard.tsx` (177 L), `OutgoingLetterReadViews.tsx` (151 L).
  - `SettlementSection.tsx`: **423 → 75 dòng** + `useSettlementSection.ts` (174 L), `SettlementReviewControls.tsx` (192 L, hợp nhất `ReturnModal`/`ConfirmModal` thành `SettlementNoteModal`).

**Kiểm chứng & chất lượng:**
- `.agent/scripts/kit-run format_check lint typecheck arch dup docs`: **PASS** (`jscpd` = **2.93%** ≤ 3%; `104/104` biểu đồ; `depcruise` 0 vi phạm trên 430 module; `ModularityTest` + `ArchitectureTest` 0 lỗi).
- `.agent/scripts/kit-run testcov`: **PASS** (Backend: **304** unit tests + **398** integration tests Testcontainers = **702** tests xanh 0 lỗi, JaCoCo ≥ 70% đạt chuẩn; Frontend: **74/74** test files, **434/434** Vitest tests xanh, `c8` ≥ 70% đạt chuẩn).
- `.agent/scripts/kit-task size`: **5.612 / 8.500 LOC** quy đổi (mọi checkpoint đều ≤ 500 LOC).
- Review độc lập (`code-reviewer`): phát hiện 1 MAJOR (Mockito tạo 2 `InOrder` mới trong `RoomBookingSlotGuardTest`), 1 MINOR (null-check mâu thuẫn `replacement` trong `AssetPhotoService`) và 3 NIT → đã sửa trọn vẹn và ghi bài học vào `.agent/memory/LESSONS.md`.
- `ADR-0026` đã được chấp thuận (`accepted` bởi Tùng Nguyễn, 2026-12-18).

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/calendar.md`, `docs/modules/asset.md`, `docs/modules/employee.md` |
| Data model (migrations → data-model doc) | n/a — không thêm hoặc sửa migration Flyway hay cấu trúc bảng DB |
| API contract | n/a — giữ nguyên 100% endpoint, schema DTO và mã lỗi RFC 9457 trong `docs/api/openapi.yaml` |
| Security / personal data | n/a — giữ nguyên cơ chế phân quyền, RLS hai lớp và quét virus ClamAV; không thay đổi trường dữ liệu cá nhân (tách I/O ảnh khỏi DB TX và chặn dung lượng sớm tại `AssetPhotoService`) |
| Glossary (`docs/GLOSSARY.md`) | n/a — không bổ sung hay đổi thuật ngữ miền |
| Architecture / module boundaries | `.agent/context/ARCHITECTURE.md`, `.agent/rules/project/backend.md`, `docs/architecture/project-structure.md`, `docs/architecture/SOLUTION.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — tái cấu trúc kỹ thuật bảo toàn hành vi, không thay đổi FR/US/BR |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | `docs/adr/0026-go-mapstruct-dung-mapper-java-thuan-trong-internal.md` (`proposed`), `docs/adr/0010-cau-truc-code-trong-module-phan-lop-controller-ser.md` (ghi chú tham chiếu), `.agent/memory/DECISIONS.md` |

## Risks / rollback notes
- Mỗi slice đều có restore point (`kit-task checkpoint`) và không đụng schema DB hay hợp đồng API nên có thể quay lui an toàn bằng `.agent/scripts/kit-task rollback` về bất kỳ checkpoint xanh nào hoặc về `kit/TASK-094/base`.

## Progress log
- 2026-12-18 11:29 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — fixed ambiguous role=tooltip flake in meetingRooms.test.tsx:229 [code 93658b2990d7]
- 2026-12-18 11:08 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — develop sync (PR #83+#84) and ADR-0026 accepted verified: dup, check, arch, docs pass [code 649ee18f9558]
- 2026-12-18 09:50 — finished, PR to develop
- 2026-12-18 09:43 — checkpoint cp-21: record code review and normalize QA test refs
- 2026-12-18 09:42 — Review: BLOCKER 0 · MAJOR 1 fixed · MINOR 1 fixed · NIT 3 fixed — by code-reviewer [code f07400211ffe]
- 2026-12-18 09:42 — checkpoint cp-20: review fixes, module docs, QA pass, §7 Result
- 2026-12-18 09:13 — checkpoint cp-19: Slice 7b: extract SettlementReviewControls with unified SettlementNoteModal
- 2026-12-18 09:12 — checkpoint cp-18: Slice 7a: extract useSettlementSection hook
- 2026-12-18 09:11 — checkpoint cp-17: Slice 6b: extract OutgoingLetterReadViews, slim OutgoingLetterDetailPage
- 2026-12-18 09:10 — checkpoint cp-16: Slice 6a: extract OutgoingDraftEditorCard
- 2026-12-18 09:09 — checkpoint cp-15: Slice 5d: wire DocumentLibraryPage to useLibraryPageState
- 2026-12-18 09:09 — checkpoint cp-14: Slice 5c: add useLibraryPageState hook
- 2026-12-18 09:07 — checkpoint cp-13: Slice 5b: extract LibraryToolbar and LibraryModals
- 2026-12-18 09:06 — checkpoint cp-12: Slice 5a: extract FolderTreePanel and libraryColumns
- 2026-12-18 09:05 — checkpoint cp-11: Slice 4c: extract EmployeeLookupService, make EmployeeFacadeImpl thin delegator
- 2026-12-18 09:04 — checkpoint cp-10: Slice 4b: extract EmployeeUnitHeadDirectoryImpl and delegate reporting
- 2026-12-18 09:03 — checkpoint cp-9: Slice 4a: add EmployeeReportingQueryService with unit tests
- 2026-12-18 09:00 — checkpoint cp-8: Slice 3b: extract AssetPhotoService with TX-safe I/O and size guard
- 2026-12-18 08:56 — checkpoint cp-7: Slice 3a: extract AssetQueryService from AssetService
- 2026-12-18 08:54 — checkpoint cp-6: Slice 2c: extract RoomBookingSlotGuard, drop PMD GodClass suppressions
- 2026-12-18 08:52 — checkpoint cp-5: Slice 2b: extract RoomBookingApprovalFlow with unit tests
- 2026-12-18 08:50 — checkpoint cp-4: Slice 2a: extract RoomBookingViewMapper and RoomBookingQueryService
- 2026-12-18 08:48 — checkpoint cp-3: Slice 1: remove MapStruct, backend hygiene, ADR-0026 proposed
- 2026-12-18 08:45 — checkpoint cp-2: confirm 3 assumptions and plan-ok
- 2026-12-18 08:45 — Plan approved by Tùng Nguyễn
- 2026-12-18 01:34 — checkpoint cp-1: plan §1-§4 + docs/qa/TASK-094.md
- 2026-12-18 01:26 — started in worktree ../HRM-TASK-094 on refactor/TASK-094-go-mapstruct-backend-hygiene-va-tach-ser (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-18 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
