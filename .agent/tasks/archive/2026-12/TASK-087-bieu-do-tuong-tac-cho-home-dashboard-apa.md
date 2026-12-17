---
id: TASK-087
title: Biểu đồ tương tác cho Home Dashboard (Apache ECharts 6) và xu hướng nhân sự 6 tháng
status: done
type: feature
priority: P1
tags: [ui, reporting]
size: M
template: 4
goal_ref: G9
change: 
depends_on: []
assignee: task-087-dash
branch: feature/TASK-087-bieu-do-tuong-tac-cho-home-dashboard-apa
worktree: ../HRM-TASK-087
issue:
created: 2026-12-17
plan_approved: Tùng Nguyễn 2026-12-17 11:49
started: 2026-12-17
done: 2026-12-17
---
# TASK-087 — Biểu đồ tương tác cho Home Dashboard (Apache ECharts 6) và xu hướng nhân sự 6 tháng

## 1. Understand
- **Nguồn yêu cầu:** US-48 (`docs/ba/stories/US-48-bang-tong-quan-hr.md`), UC-29 (`docs/ba/use-cases/UC-29-bang-tong-quan-hr.md`), FR-58 & BR-38 (`docs/ba/REQUIREMENTS.md`), ADR-0012, ADR-0017, ADR-0025 (`docs/adr/0025-thu-vien-bieu-do-frontend-echarts.md`), phê duyệt master plan bởi Tùng Nguyễn (2026-12-17).
- **Vấn đề hiện tại (đo trực tiếp từ mã nguồn):**
  - `frontend/src/app/HomePage.tsx:15-64` hiển thị `LazyHrDashboardPage` (lazy-load từ `features/reporting`) cho người có quyền `REPORTS:VIEW` và hiển thị 3 thẻ lối tắt cá nhân (`paths.me`, `paths.myAttendance`, `paths.directory`, 0 API call dashboard) cho nhân viên thường.
  - `frontend/src/features/reporting/components/DashboardStructureSection.tsx:20-159` hiện dựng cả 3 khối cơ cấu (`Cơ cấu theo đơn vị`, `Cơ cấu theo giới tính`, `Cơ cấu theo loại hợp đồng`) bằng danh sách `<svg><rect>` đơn sắc giống hệt nhau: không có tooltip tương tác, không tô màu ngữ nghĩa cảnh báo `Chưa có HĐ`, không giới hạn số dòng đơn vị khi `unitBreakdown` dài (15+ đơn vị làm vỡ chiều cao lưới 3 cột).
  - `frontend/src/features/reporting/components/DashboardKpiCards.tsx:28-53` bỏ qua trường `kpis.opening` mà API đã trả về (`HrDashboardResponse.java:31-32`), chưa hiển thị chênh lệch so với đầu kỳ.
  - `GET /api/v1/reports/dashboard` (`HrDashboardController.java:14-31`) chỉ trả số liệu 1 tháng đơn lẻ; chưa có chuỗi xu hướng 6 tháng. Tuy nhiên `EmployeeFacadeImpl.hrDashboardStats()` (`EmployeeFacadeImpl.java:279-288`) đã tải toàn bộ `empRows`, `assignRows`, `contractRows` của các công ty mục tiêu trong 3 truy vấn đọc duy nhất → tính chuỗi 6 tháng gần nhất (`monthlyTrend`) ngay trong `DashboardStatsCalculator.java` **không phát sinh thêm câu SQL nào và không cần Flyway migration**.
- **Kết quả mong đợi:** Home Dashboard trực quan, dễ quét hơn với biểu đồ Apache ECharts 6 tương tác (Donut cho Giới tính & Loại hợp đồng, Horizontal Bar Top 8 + "Khác" có nút "Xem tất cả" và click drill-down cho Đơn vị, Combo Bar+Line xu hướng nhân sự 6 tháng, kèm delta đầu kỳ trên KPI "Tổng nhân sự"), bảo toàn phân quyền `DataScope`, sáng/tối, `prefers-reduced-motion`, WCAG 2.1 AA, responsive 360px, và không tăng kích thước bundle khởi đầu của nhân viên thường.

## 2. Clarifications
- [x] Actor & permission — Người dùng có `REPORTS:VIEW` (HR, Lãnh đạo, Quản lý đơn vị, `systemAdmin`) xem Dashboard tại `/` và `/reports/dashboard` trong đúng phạm vi `GROUP`/`COMPANY`/`UNIT` (`ReportingGuard.requireDashboardScope`); nhân viên không có `REPORTS:VIEW` chỉ thấy trang lối tắt cá nhân và không gọi `/api/v1/reports/dashboard` (`HomePage.tsx:24-63`). Drill-down từng thẻ giữ nguyên kiểm quyền đích (`EMPLOYEES:VIEW`, `DOCUMENTS:VIEW`, `REQUESTS:VIEW`/`APPROVE`, riêng `/directory` mở cho người đã đăng nhập có `REPORTS:VIEW` như hiện tại).
- [x] Data & validation — Mở rộng `HrDashboardResponse` với trường `monthlyTrend: List<MonthlyHeadcountTrendPoint>` (đúng 6 phần tử theo thứ tự tăng dần từ `month - 5` đến `month`, mỗi phần tử gồm `month` `YYYY-MM`, `opening`, `joined`, `left`, `closing`, `turnoverRatePct`). Không thay đổi query params (`month`, `companyId`, `unitId`) và không phá vỡ tương thích ngược hợp đồng OpenAPI (`oasdiff` additive-only).
- [x] Edge cases — Tháng/đơn vị không có nhân sự: `monthlyTrend` vẫn trả đủ 6 tháng với số 0 (trừ khi cả 6 tháng và 4 widget đều 0 thì giữ màn hình rỗng `isDashboardEmpty` của kỳ hiện tại; riêng từng biểu đồ cơ cấu khi tổng = 0 hiển thị thông điệp rỗng `reporting.dashboard.structure.empty`). Khi `unitBreakdown.length > 8`: biểu đồ cột ngang gộp phần sau vào nhóm `"Khác (N đơn vị)"` kèm nút bật/tắt `"Xem tất cả"` / `"Thu gọn"` ngay trong thẻ. Khi toàn bộ `monthlyTrend` đều 0 nhưng widget có dữ liệu: biểu đồ xu hướng hiển thị trạng thái rỗng gọn thay vì trục trống khó hiểu. Trong Vitest/jsdom (`clientWidth === 0` với `NoopResizeObserver`), `EChart` dùng kích thước dự phòng `320 × 220` và `SVGRenderer`.
- [x] Errors — Giữ nguyên xử lý lỗi hiện tại (`400 REPORTING_INVALID_MONTH`, `400 REPORTING_UNIT_REQUIRES_COMPANY`, `403 FORBIDDEN`, `404 NOT_FOUND`, `500` → banner `<Alert>` qua `reportingErrorKey`). Nếu mảng `monthlyTrend` rỗng hoặc thiếu trên mock cũ, UI fallback an toàn không crash.
- [x] Numbers — 6 tháng cố định cho `monthlyTrend`; 0 câu SQL bổ sung (tính trên `empRows`/`assignRows` đã nạp 1 lần tại `EmployeeFacadeImpl.hrDashboardStats`); `staleTime: 60_000` giữ nguyên; Top 8 đơn vị mặc định trên biểu đồ cột ngang; kích thước chunk ECharts tách vào chunk lazy của `features/reporting` (~65–95 KB gz, 0 KB ở trang chính cho nhân viên thường).
- [x] State — Không có state ghi dữ liệu mới; UI quản lý state cục bộ `showAllUnits` (boolean, mặc định `false`, tự reset hoặc áp dụng sạch khi đổi filter), đồng bộ trực tiếp với chế độ sáng/tối (`theme.useToken()`) và `prefers-reduced-motion` (`token.motion`).
- [x] Integrations — Chỉ mở rộng hợp đồng nội bộ `GET /api/v1/reports/dashboard` (`docs/api/openapi.yaml` → `kit-run apigen` sinh `frontend/src/shared/api/schema.d.ts`) và thêm thư viện `echarts` ở frontend (không có tích hợp dịch vụ bên ngoài).
- [x] Scope — Giữ nguyên 4 khối vận hành dạng danh sách (`DashboardWidgetsSection`), giữ nguyên trang chủ nhân viên thường (`HomePage.tsx`), không chạm `vite.config.ts` / `providers.tsx` / `router.tsx` / `AuditFieldLabels.java`, không thêm migration DB.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Thư viện biểu đồ frontend chuẩn? | CONFIRMED: Dùng Apache ECharts 6 (`echarts/core` + `SVGRenderer`, modular imports ONLY, built-in `langVI` + `AriaComponent` + `animation: !reducedMotion`) qua wrapper mỏng `shared/ui/charts/` (ADR-0025). | Tùng Nguyễn, 2026-12-17 |
| 2 | Các biểu đồ nào đưa vào Home Dashboard? | CONFIRMED: (1) Đơn vị: Horizontal Bar Top 8 + "Khác" có nút "Xem tất cả" + click thanh hoặc `<Link>` bàn phím tới `/directory?unitId=...&companyId=...`; (2) Giới tính: Donut kèm tổng ở giữa + tooltip `vi-VN` + legend; (3) Loại hợp đồng: Donut màu ngữ nghĩa rủi ro (`noContract` danger, `probation` warning, `fixedTerm` info, `indefinite` success/primary); (4) Xu hướng 6 tháng (`monthlyTrend`): Combo Grouped Bar (`Vào`/`Nghỉ`) + Line (`Tổng nhân sự`), tính từ dòng đã tải ở `DashboardStatsCalculator` (0 SQL thêm, giữ `DataScope`); (5) KPI "Tổng nhân sự" thêm chênh lệch `±N so với đầu kỳ`. | Tùng Nguyễn, 2026-12-17 |
| 3 | Giới hạn chuẩn code & trợ năng? | CONFIRMED: 0 `style={}`, 0 class mã màu cứng trong `.tsx`, tách option builder thuần TS (`max-lines-per-function: 60`), WCAG 2.1 AA sáng/tối + responsive 360px + fallback kích thước jsdom (`280×220`) + `depcruise` cấm import trực tiếp `echarts` ngoài `shared/ui/charts/**`. | Tùng Nguyễn, 2026-12-17 |

## Acceptance criteria
- [x] AC1 — Given người dùng có quyền `REPORTS:VIEW` mở `/` hoặc `/reports/dashboard` với dữ liệu nhân sự hợp lệ When dữ liệu tải xong Then 3 biểu đồ cơ cấu tương tác (Horizontal Bar cho đơn vị với Top 8 + "Khác" + nút "Xem tất cả" khi >8 đơn vị; Donut có tổng ở tâm và chú giải cho giới tính và loại hợp đồng dùng màu ngữ nghĩa rủi ro cho `Chưa có HĐ`), thẻ KPI "Tổng nhân sự" hiển thị delta so với `opening`, và biểu đồ combo xu hướng 6 tháng hiển thị đầy đủ bằng ECharts `SVGRenderer`.
- [x] AC2 — Given người dùng có quyền `REPORTS:VIEW` xem khối `Cơ cấu theo đơn vị` When bấm vào thanh đơn vị trên biểu đồ hoặc kích hoạt liên kết `<Link>` tương ứng bằng bàn phím Then ứng dụng điều hướng tới `/directory?unitId=<id>&companyId=<cid>` (không tạo phần tử lồng nhau vi phạm a11y).
- [x] AC3 — Given backend xử lý `GET /api/v1/reports/dashboard` cho tài khoản phạm vi `GROUP`, `COMPANY` hoặc `UNIT` (kèm hoặc không kèm `unitId`) When tính thống kê từ dữ liệu đã nạp Then `monthlyTrend` trả về đúng 6 tháng liên tiếp kết thúc tại `month` đã chọn (`opening`, `joined`, `left`, `closing`, `turnoverRatePct` khớp logic `HeadcountCalculator`), tôn trọng đúng `DataScope` và `unitFilter`, không phát sinh thêm truy vấn DB.
- [x] AC4 — Given người dùng đổi chế độ sáng/tối, bật `prefers-reduced-motion: reduce`, hoặc mở ở chiều rộng 360px When xem Home Dashboard Then màu biểu đồ cập nhật theo `tokens.ts`/`darkTokens`, hiệu ứng chuyển động tắt (`animation: false`), không tràn ngang, và quét `@axe-core/playwright` đạt 0 lỗi WCAG 2.1 AA ở cả chế độ sáng và tối.
- [x] AC5 — Given nhân viên thường không có `REPORTS:VIEW` mở `/` When trang tải xong Then chỉ hiển thị lối tắt cá nhân với 0 request `/api/v1/reports/dashboard`, đồng thời trạng thái rỗng/lỗi của HR Dashboard hoạt động đúng khi đổi sang kỳ trống hoặc khi API lỗi 500.
- [x] AC6 — Given lệnh `kit-run arch`, `kit-run api`, `kit-run build` và `package-lock.test.ts` chạy When kiểm tra kiến trúc và hợp đồng Then `dependency-cruiser` chặn mọi import `echarts` trực tiếp ngoài `src/shared/ui/charts/**`, `openapi.yaml` hợp lệ (không breaking change `oasdiff`), `package-lock.json` vượt `npx npm@10 ci --dry-run`, và `echarts` không nằm trong chunk chính `index-*.js`.

## Out of scope
- Không đổi thiết kế 4 danh sách vận hành (`DashboardWidgetsSection`) thành biểu đồ.
- Không thêm bộ lọc chọn số tháng xu hướng động (cố định 6 tháng) hay xuất ảnh PNG/Excel từ biểu đồ dashboard.
- Không chỉnh `vite.config.ts`, `providers.tsx`, `router.tsx`, `HomePage.tsx`, `AuditFieldLabels.java`.

## 3. Solution
### Approach
1. **ADR & Guardrail:** Tạo và chấp nhận `ADR-0025` (`docs/adr/0025-thu-vien-bieu-do-frontend-echarts.md`). Cài `echarts` (cố định lockfile tương thích npm 10). Thêm luật `no-direct-echarts` trong `frontend/.dependency-cruiser.cjs` cấm import `echarts` ngoài `src/shared/ui/charts/**`.
2. **Backend + OpenAPI (0 SQL thêm, 0 migration):**
   - Trong `EmployeeDashboardStats.java`, thêm record `MonthlyTrendPoint(String month, long opening, long joined, long left, long closing)` và danh sách `List<MonthlyTrendPoint> monthlyTrend` (giữ constructor ngắn gọn, thêm overload hoặc cập nhật các caller `EmployeeFacadeImpl`, `HrDashboardService`, tests).
   - Trong `DashboardStatsCalculator.java`, tách helper tính 6 tháng liên tiếp kết thúc tại `YearMonth.from(query.start())` (`start = ym.atDay(1)`, `end = ym.atEndOfMonth()`, `asOf = min(end, query.today())` hoặc dùng chính `query.asOf()` cho tháng đích) trên chính `empRows` và `primariesByEmp` đã tải sẵn, áp dụng `matchesScopeAndUnit` theo đơn vị của nhân viên tại cuối mỗi tháng (khớp hoàn toàn logic `HeadcountCalculator` và `acceptCompany`).
   - Trong `HrDashboardResponse.java` & `HrDashboardService.java`, ánh xạ sang `MonthlyHeadcountTrendPoint(month, opening, joined, left, closing, turnoverRatePct)` dùng lại `ReportingPeriodSupport.turnoverRatePct(...)`.
   - Cập nhật `docs/api/openapi.yaml` (thêm `MonthlyHeadcountTrendPoint` và trường `monthlyTrend` vào `HrDashboardResponse`), chạy `kit-run api && kit-run apigen`.
3. **Design Tokens & Shared ECharts Wrapper (`frontend/src/shared/ui/`):**
   - Mở rộng `DesignTokens` trong `frontend/src/shared/ui/tokens.ts` thêm `chart` palette cho cả `tokens` (light) và `darkTokens` (dark), bảo đảm tương phản hình khối ≥ 3:1 trên `#FFFFFF` và `#161B22` và màu chữ nhãn ≥ 4.5:1.
   - Tạo `frontend/src/shared/ui/charts/`:
     - `echarts.ts`: chỉ đăng ký `BarChart`, `LineChart`, `PieChart`, `TooltipComponent`, `LegendComponent`, `GridComponent`, `AriaComponent`, `SVGRenderer` từ `echarts/core` và đăng ký locale `langVI` (từ `echarts/i18n/langVI.js` hoặc gói ESM chuẩn của ECharts 6 — kiểm tra thực tế sau `npm install`). Xuất `ECOption` typed với `ComposeOption`.
     - `chartTheme.ts`: hàm thuần `useChartPalette()` đọc `theme.useToken()` (`colorText`, `colorTextSecondary`, `colorBorder`, `colorBgContainer`, `colorBgElevated`, `fontFamily`, `motion`) + đối chiếu `darkTokens` để trả về bảng màu biểu đồ sáng/tối + `reducedMotion: !token.motion` mà không import `app/colorMode.ts`.
     - `EChart.tsx`: wrapper mỏng `<div ref={containerRef} className={...} role="img" aria-label={ariaLabel} />` (**0 `style={}`**), khởi tạo `echarts.init(el, undefined, { renderer: 'svg', locale: 'VI', width, height })` với fallback jsdom `280×220`, nghe `ResizeObserver` để gọi `chart.resize()`, gắn `onItemClick` cho sự kiện `click`, cập nhật `setOption` khi `option` đổi, và `dispose()` khi unmount.
4. **Reporting Dashboard Components (`frontend/src/features/reporting/components/`):**
   - Tách option builders thuần TS (`dashboardChartOptions.ts`, mỗi hàm ≤ 60 dòng theo ESLint) định dạng số `Intl.NumberFormat('vi-VN')`, tắt animation khi `reducedMotion`, bật `aria: { enabled: true }` + `decal`.
   - `UnitBreakdownChart.tsx`: Horizontal Bar Chart Top 8 + `"Khác (N đơn vị)"` + nút toggle `"Xem tất cả"`/`"Thu gọn"`; click thanh đơn vị (không phải nhóm "Khác") gọi `navigate(paths.directoryForUnit(unitId, effectiveCompany))`; bên dưới hiển thị danh sách `<Link>` gọn (truy cập bàn phím + screen reader + bảo toàn `HrDashboardPage.test.tsx`).
   - `StructureDonutCard.tsx`: tái sử dụng cho cả `Cơ cấu theo giới tính` (Nam/Nữ/Khác) và `Cơ cấu theo loại hợp đồng` (Không thời hạn/Có thời hạn/Thử việc/Chưa có HĐ với màu ngữ nghĩa rủi ro), hiển thị tổng ở giữa + chú giải tương tác.
   - `DashboardTrendChart.tsx`: biểu đồ combo 6 tháng (cột nhóm `Vào tháng` / `Nghỉ tháng` + đường `Tổng nhân sự`), tooltip `vi-VN` kèm `tỉ lệ nghỉ (%)` và tóm tắt dữ liệu cho screen reader (`sr-only` table).
   - `DashboardKpiCards.tsx`: giữ 4 thẻ sạch, thêm dòng phụ chênh lệch so với đầu kỳ (`+N`, `-N`, `0` so với `opening`) trên thẻ `"Tổng nhân sự"`.
   - Cập nhật `DashboardStructureSection.tsx`, `HrDashboardPage.tsx`, i18n `reporting.dashboard.*` trong `vi.ts` và `en.ts`.
5. **Kiểm thử & Tài liệu:** Unit test BE (`DashboardStatsCalculatorTest`, `HrDashboardServiceTest`), component test FE (`EChart.test.tsx`, `HrDashboardPage.test.tsx`), E2E + axe (`frontend/e2e/dashboard.spec.ts`), cập nhật `docs/modules/reporting.md`, `docs/architecture/ui-design-system.md`, `docs/qa/TASK-087.md`.

### Alternatives considered
- **Recharts v3 (`3.11.3`):** Loại vì kéo thêm `@reduxjs/toolkit`, `react-redux`, `immer` và peer `react-is`, gói lớn hơn (~95–125 KB gz), cần workaround `initialDimension` với `NoopResizeObserver` và không có `langVI`/decal sẵn.
- **FE-only (không thêm `monthlyTrend`, hoặc gọi `/reports/headcount` 6 lần):** Loại phương án gọi 6 lần vì không hỗ trợ `unitId` và chạy 6 lần quét DB không cache; thêm `monthlyTrend` trong `DashboardStatsCalculator` tốn 0 truy vấn SQL bổ sung và mang lại giá trị xu hướng thực sự cho HR/Lãnh đạo.
- **Chart.js 4 / `@ant-design/plots`:** Loại vì Chart.js chỉ có `<canvas>` (kém a11y và vướng jsdom), còn `@ant-design/plots` quá nặng (~250–450+ KB gz) và không tự thừa hưởng biến CSS AntD 6.

### Touches
- **ADR & Config:** `docs/adr/0025-thu-vien-bieu-do-frontend-echarts.md`, `.agent/memory/DECISIONS.md`, `frontend/package.json`, `frontend/package-lock.json`, `frontend/.dependency-cruiser.cjs`.
- **Backend & Contract:** `backend/src/main/java/vn/hrmpig/employee/EmployeeDashboardStats.java`, `backend/src/main/java/vn/hrmpig/employee/internal/service/EmployeeFacadeImpl.java`, `backend/src/main/java/vn/hrmpig/employee/internal/service/DashboardStatsCalculator.java`, `backend/src/main/java/vn/hrmpig/reporting/internal/dto/HrDashboardResponse.java`, `backend/src/main/java/vn/hrmpig/reporting/internal/service/HrDashboardService.java`, `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts`, unit tests (`DashboardStatsCalculatorTest.java`, `HrDashboardServiceTest.java`).
- **Frontend UI & Tests:** `frontend/src/shared/ui/tokens.ts`, `frontend/src/shared/ui/charts/{echarts.ts,chartTheme.ts,EChart.tsx,index.ts,__tests__/EChart.test.tsx}`, `frontend/src/features/reporting/components/{dashboardChartOptions.ts,UnitBreakdownChart.tsx,StructureDonutCard.tsx,DashboardTrendChart.tsx,DashboardStructureSection.tsx,DashboardKpiCards.tsx}`, `frontend/src/features/reporting/pages/HrDashboardPage.tsx`, `frontend/src/features/reporting/__tests__/HrDashboardPage.test.tsx`, `frontend/src/shared/i18n/{vi,en}.ts`, `frontend/e2e/dashboard.spec.ts`.
- **Docs:** `docs/modules/reporting.md`, `docs/architecture/ui-design-system.md`, `docs/qa/TASK-087.md`.

### Risks
- **Xung đột `package-lock.json` giữa npm 11 và Docker npm 10 (`LESSONS.md:39,52`):** Kiểm bằng `npx npm@10 ci --dry-run` và `package-lock.test.ts` ngay sau khi cài `echarts`.
- **Xung đột `openapi.yaml` / `schema.d.ts` với PR song song (`TASK-075`):** Chỉ sửa khối `HrDashboardResponse` và thêm `MonthlyHeadcountTrendPoint`; đồng bộ `origin/develop` + chạy `kit-run api && kit-run apigen` + `KIT_CI_EVENT=pr KIT_CI_BASE=develop .agent/scripts/kit-ci api` trước finish.
- **Độ tương phản màu tối & kích thước `EChart` trong jsdom:** Dùng bảng màu xác minh tương phản trong `tokens.ts`/`darkTokens`, fallback `280×220` trong `EChart.tsx`, và quét `@axe-core/playwright` ở cả light/dark, desktop 1280px và mobile 360px.
- **ESLint `max-lines-per-function: 60` & cấm `style={}`:** Giữ component mỏng, đưa logic dựng option ECharts sang `dashboardChartOptions.ts`.
- **Rollback:** Toàn bộ thay đổi nằm trên nhánh feature riêng với restore point `kit/TASK-087/base`, 0 migration DB → có thể `kit-task rollback` hoặc revert PR sạch không ảnh hưởng dữ liệu.

### Slices
1. **Slice 1 (Plan + ADR-0025):** Tạo & accept ADR-0025, hoàn thiện kế hoạch TASK-087 + `docs/qa/TASK-087.md` + `plan-ok`.
2. **Slice 2 (Backend 6-month trend + OpenAPI — TDD):** Viết test đỏ `DashboardStatsCalculatorTest` + `HrDashboardServiceTest` → triển khai `monthlyTrend` trong `EmployeeDashboardStats` / `DashboardStatsCalculator` / `HrDashboardResponse` / `HrDashboardService` → cập nhật `docs/api/openapi.yaml` + `kit-run api && kit-run apigen` → checkpoint xanh.
3. **Slice 3 (ECharts shared wrapper + tokens + depcruise — TDD):** Cài `echarts` + xác minh `npx npm@10 ci --dry-run` → cập nhật `tokens.ts` + `.dependency-cruiser.cjs` → viết test đỏ `EChart.test.tsx` → triển khai `shared/ui/charts/` → checkpoint xanh.
4. **Slice 4 (Interactive Dashboard Charts + E2E — TDD):** Mở rộng test đỏ `HrDashboardPage.test.tsx` → triển khai `dashboardChartOptions.ts`, `UnitBreakdownChart.tsx`, `StructureDonutCard.tsx`, `DashboardTrendChart.tsx`, cập nhật `DashboardStructureSection.tsx`, `DashboardKpiCards.tsx`, `HrDashboardPage.tsx`, i18n `{vi,en}.ts`, thêm `frontend/e2e/dashboard.spec.ts` → checkpoint xanh.
5. **Slice 5 (Docs, QA, Coverage, Verifier Review & Finish):** Cập nhật `docs/modules/reporting.md`, `docs/architecture/ui-design-system.md`, `docs/qa/TASK-087.md`, chạy `kit-run testcov`, gửi `@verifier` review, xử lý góp ý, đồng bộ `develop` nếu PR #74 đã merge, chạy `kit-task verify` → `kit-task finish`.

## 4. Test plan
Xem [docs/qa/TASK-087.md](../../docs/qa/TASK-087.md).

## 5. Implementation steps
1. Tạo & accept ADR-0025, lập `docs/qa/TASK-087.md` và `kit-task plan-ok TASK-087 --by "Tùng Nguyễn"`.
2. TDD Backend `monthlyTrend` (0 SQL thêm) + cập nhật `docs/api/openapi.yaml` + `kit-run api && kit-run apigen`.
3. Cài `echarts`, cấu hình `no-direct-echarts` trong `.dependency-cruiser.cjs`, thêm chart palette vào `tokens.ts`, TDD `shared/ui/charts/`.
4. TDD biểu đồ tương tác Home Dashboard (`UnitBreakdownChart`, `StructureDonutCard`, `DashboardTrendChart`, KPI delta, i18n, `e2e/dashboard.spec.ts`).
5. Cập nhật tài liệu sống (`docs/modules/reporting.md`, `docs/architecture/ui-design-system.md`, `docs/qa/TASK-087.md`), chạy `kit-run testcov`, review qua `@verifier`, sync `origin/develop`, `kit-task verify`, `kit-task finish`.

## 7. Result
- **Thay đổi đã thực hiện:**
  - **ADR-0025 & Guardrail:** Chấp nhận `docs/adr/0025-thu-vien-bieu-do-frontend-echarts.md`, cài `echarts` bằng `npm@10` (thêm 3 gói, vượt `npx npm@10 ci --dry-run` và `package-lock.test.ts`), thêm luật `no-direct-echarts` trong `frontend/.dependency-cruiser.cjs`.
  - **Backend & Hợp đồng OpenAPI (0 SQL thêm, 0 migration):** Mở rộng `EmployeeDashboardStats`, `DashboardStatsCalculator` (`TrendCounter` tính chuỗi 6 tháng liên tiếp từ dữ liệu đã nạp, tuân thủ `DataScope` & `unitFilter`), `HrDashboardResponse`, `HrDashboardService`, `docs/api/openapi.yaml` (`MonthlyHeadcountTrendPoint` + `HrDashboardResponse.monthlyTrend`), sinh lại `frontend/src/shared/api/schema.d.ts`.
  - **Design tokens & Shared Charts:** Thêm bảng màu biểu đồ sáng/tối (`tokens.chart` / `darkTokens.chart`, ≥ 4.5:1 trên `surface` kiểm tự động trong `theme.test.ts`) và dựng wrapper `frontend/src/shared/ui/charts/` (`echarts.ts` modular `SVGRenderer` + `AriaComponent` + `langVI`, `chartTheme.ts`, `EChart.tsx` với fallback jsdom `280×220`, tắt animation khi `reducedMotion`, `ResizeObserver` & `dispose()`).
  - **Home Dashboard UI:** Nâng cấp `DashboardStructureSection` (`UnitBreakdownChart` cột ngang Top 8 + `"Khác"` + nút `"Xem tất cả"`/`"Thu gọn"` + click thanh & `<Link>` drill-down; `StructureDonutCard` cho Giới tính và Loại HĐ với màu ngữ nghĩa rủi ro cho `Chưa có HĐ`), thêm `DashboardTrendChart` (combo Bar+Line 6 tháng + bảng `sr-only`), thêm delta so với `opening` trên KPI `"Tổng nhân sự"`, cập nhật i18n `vi.ts`/`en.ts` và E2E `frontend/e2e/dashboard.spec.ts`.
- **Xác minh:**
  - Backend: `mvn spotless:apply checkstyle:check pmd:check test -Dtest=DashboardStatsCalculatorTest,HrDashboardServiceTest,ModularityTest,ArchitectureTest` và `kit-run testcov` (bao gồm `HrDashboardIntegrationTest`).
  - OpenAPI: `.agent/scripts/kit-run api && .agent/scripts/kit-run apigen` và `KIT_CI_EVENT=pr KIT_CI_BASE=develop .agent/scripts/kit-ci api` (0 cảnh báo Spectral, 0 breaking change `oasdiff`).
  - Frontend: `prettier`, `eslint --max-warnings=0`, `tsc --noEmit`, `depcruise` (0 vi phạm), `package-lock.test.ts`, `npx npm@10 ci --dry-run`, `vite build` (`echarts` chỉ nằm trong chunk lazy `reporting-*.js`, không nằm trong `index-*.js`), `kit-run testcov`, và Playwright `npx playwright test e2e/dashboard.spec.ts` (2/2 xanh, 0 lỗi WCAG 2.1 AA ở sáng/tối và 360px không tràn ngang).
- **Follow-ups:** Không có task phát sinh bắt buộc.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/reporting.md` |
| Data model (migrations → data-model doc) | n/a — không thêm/sửa bảng DB hay migration Flyway; `monthlyTrend` tính trên dữ liệu nhân sự/phân công đã tải trong bộ nhớ |
| API contract | `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts` |
| Security / personal data | n/a — giữ nguyên phân quyền `REPORTS:VIEW`, `DataScope` và che tệp nhạy cảm theo `BR-23`, không xử lý thêm PII mới |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ miền mới |
| Architecture / module boundaries | `docs/architecture/ui-design-system.md`, `frontend/.dependency-cruiser.cjs` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — cải tiến trực quan hóa biểu đồ cho US-48 / FR-58 / BR-38 đã bàn giao ở TASK-077, không đổi yêu cầu nghiệp vụ gốc |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | `docs/adr/0025-thu-vien-bieu-do-frontend-echarts.md`, `.agent/memory/DECISIONS.md` |

## Risks / rollback notes
- 0 Flyway migration; trường `monthlyTrend` là additive-only trên `GET /api/v1/reports/dashboard`. Có thể revert PR hoặc `kit-task rollback` sạch mà không ảnh hưởng dữ liệu hay API cũ.

## Progress log
- 2026-12-17 16:07 — checkpoint cp-8: sync origin/develop (PR #80, #78, #76) and refresh review fingerprint
- 2026-12-17 16:07 — Review: BLOCKER 0 · MAJOR 0 · MINOR 1 (optional bar-click unit assertion) · NIT 1 fixed (280x220 wording synced; re-fingerprinted after clean merge of origin/develop PR #80/#78/#76 with zero conflicts or code edits) — by verifier [code c4cf084644d9]
- 2026-12-17 14:19 — checkpoint cp-7: sync origin/develop (PR #75 TASK-089) and refresh review fingerprint
- 2026-12-17 14:19 — Review: BLOCKER 0 · MAJOR 0 · MINOR 1 (optional bar-click unit assertion) · NIT 1 fixed (280x220 wording synced; re-fingerprinted after clean merge of origin/develop PR #75 TASK-089 with zero code edits) — by verifier [code d8034f2e5700]
- 2026-12-17 14:11 — finished, PR to develop
- 2026-12-17 13:28 — checkpoint cp-6: record verifier LGTM review and sync 280x220 wording
- 2026-12-17 13:28 — Review: BLOCKER 0 · MAJOR 0 · MINOR 1 (optional bar-click unit assertion) · NIT 1 fixed (280x220 wording synced; all 41 files verified: ADR-0025, 6m monthlyTrend, ECharts wrapper, reporting UI, E2E axe, docs) — by verifier [code ee1a1910af54]
- 2026-12-17 12:53 — checkpoint cp-5: Slice 5: sync origin/develop (PR #74), regenerate OpenAPI schema, update living docs & QA plan
- 2026-12-17 12:12 — checkpoint cp-4: Slice 4: interactive Home Dashboard ECharts (unit bar, gender/contract donuts, 6m trend, KPI delta) + E2E axe
- 2026-12-17 11:59 — checkpoint cp-3: Slice 3: install echarts, chart tokens, depcruise guard & shared EChart wrapper
- 2026-12-17 11:54 — checkpoint cp-2: Slice 2: backend 6-month monthlyTrend (0 extra SQL) + OpenAPI + apigen
- 2026-12-17 11:49 — checkpoint cp-1: Slice 1: ADR-0025 accepted, task plan & QA testplan
- 2026-12-17 11:49 — Plan approved by Tùng Nguyễn
- 2026-12-17 11:41 — started in worktree ../HRM-TASK-087 on feature/TASK-087-bieu-do-tuong-tac-cho-home-dashboard-apa (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-17 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
