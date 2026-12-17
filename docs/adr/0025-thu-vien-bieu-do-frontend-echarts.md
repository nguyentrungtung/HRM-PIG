---
id: ADR-0025
title: Thư viện biểu đồ frontend: Apache ECharts 6 qua wrapper shared/ui/charts
status: accepted
decided_by: Tùng Nguyễn
decided: 2026-12-17
date: 2026-12-17
task: TASK-087
---
# ADR-0025: Thư viện biểu đồ frontend: Apache ECharts 6 qua wrapper shared/ui/charts

## Context
Bảng tổng quan nhân sự (`HrDashboardPage`, US-48) hiện vẽ 3 khối cơ cấu (đơn vị, giới tính, loại hợp đồng) bằng thanh `<svg><rect>` đơn sắc tĩnh không có tooltip, không phân biệt rủi ro hợp đồng, chưa giới hạn chiều cao khi công ty/tập đoàn có nhiều đơn vị và chưa có biểu đồ xu hướng 6 tháng. Dự án dùng stack React 19.3 + Ant Design 6.7 + Tailwind CSS 4 + TypeScript 6 (`strict` + `noUncheckedIndexedAccess`) + Vite 8 + Vitest 5 (`jsdom`, không có `<canvas>` gốc và có `NoopResizeObserver`), đồng thời ESLint cấm `style={…}` và mã màu cứng trong `.tsx` (ADR-0012), yêu cầu sáng/tối từ `tokens.ts`, `prefers-reduced-motion`, tiếng Việt (`vi-VN`) và WCAG 2.1 AA qua `@axe-core/playwright`. Cần chọn một thư viện biểu đồ chuẩn dùng chung cho Reporting và các phân hệ phân tích sau này (chấm công, lương).

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **Apache ECharts 6 (`echarts/core` + `SVGRenderer`) qua wrapper `shared/ui/charts/`** | 0 peerDependency với React (an toàn trước React 19/20 & TS 6); chỉ 2 dependency (`zrender`, `tslib`); tree-shake tốt (~65–95 KB gz cho Pie+Bar+Line+SVG, lazy-load trong chunk reporting); `SVGRenderer` chạy sạch trong Vitest/jsdom không cần native `canvas`; có sẵn `echarts/i18n/langVI`, `AriaComponent` (decal cho người mù màu), `animation: !reducedMotion`; `ComposeOption` TS strict; không cần `style={…}` trong `.tsx` | Cần duy trì một wrapper React mỏng (~60 dòng `useRef`/`useEffect`/`ResizeObserver`/`dispose`); tương tác bàn phím tới từng lát cần đi kèm legend/liên kết HTML ngữ nghĩa | Thấp |
| Recharts v3 (`3.11.3`) | JSX thuần React, hỗ trợ React 19 + `accessibilityLayer` (Tab + phím mũi tên), SVG thuần | Kéo theo `@reduxjs/toolkit`, `react-redux`, `immer` và peer `react-is`; gói lớn hơn (~95–125 KB gz); `<ResponsiveContainer>` cần workaround `initialDimension` với `NoopResizeObserver` trong jsdom; thiếu `langVI` và decal sẵn | Thấp |
| Chart.js 4 + `react-chartjs-2` v6 | Gói nhỏ nhất (~30–40 KB gz khi đăng ký chọn lọc), hỗ trợ React 19 | Chỉ vẽ `<canvas>` → không đọc được bởi screen reader/axe và cần native `canvas` hoặc mock toàn bộ trong Vitest/jsdom | Thấp |
| `@ant-design/plots` (`2.6.8`) | Cùng hệ sinh thái Ant | Bọc AntV G2 + `@antv/g` + `lodash`, gói rất nặng (~250–450+ KB gz), không tự kế thừa biến CSS của AntD 6, type lỏng va chạm `strictTypeChecked` | Trung bình |
| Nivo (`0.99.0`) | SVG đẹp | Chưa đạt 1.0, chậm cập nhật (>18 tháng), kéo `@react-spring/web` + `lodash` + nhiều gói khoá phiên bản | Trung bình |

## Decision
Frontend dùng **Apache ECharts 6** (`echarts`) theo kiểu **import từng phần từ `echarts/core`** với **`SVGRenderer`** (kèm `AriaComponent`, `langVI`, và tắt animation khi `prefers-reduced-motion: reduce`), bọc sau một wrapper mỏng duy nhất tại `frontend/src/shared/ui/charts/` (`echarts.ts`, `chartTheme.ts`, `EChart.tsx`). Mọi màu sắc, font, viền, sáng/tối đọc từ `shared/ui/tokens.ts` + `theme.useToken()` của Ant Design 6; mọi liên kết điều hướng drill-down đều có bản HTML ngữ nghĩa truy cập được bằng bàn phím (WCAG 2.1 AA).

## Consequences
- Tích cực: Miễn nhiễm xung đột peerDependency React 19 / TS 6; gói chính (`index.js`) và trang chủ nhân viên thường không tăng dung lượng (lazy-load cùng `features/reporting`); test Vitest/jsdom chạy mượt bằng `SVGRenderer` không cần biên dịch native `canvas`; sẵn sàng mở rộng cho biểu đồ công/lương về sau.
- Tiêu cực: Cần giữ kỷ luật chỉ đăng ký đúng biểu đồ/component cần dùng trong `shared/ui/charts/echarts.ts` để không kéo gói monolithic `'echarts'`.
- Việc tiếp theo: Cập nhật `docs/architecture/ui-design-system.md` (§1 Stack, §2 bảng màu biểu đồ sáng/tối, §6 Component inventory) và `frontend/.dependency-cruiser.cjs` trong TASK-087.

## Enforcement
- `frontend/.dependency-cruiser.cjs`: luật `no-direct-echarts` (`severity: error`) cấm mọi file ngoài `^src/shared/ui/charts/` import trực tiếp `echarts` hoặc `echarts/*` → chạy ở `kit-run arch` và CI.
- `frontend/eslint.config.mjs`: tiếp tục chặn `style={…}` và mã màu cứng `bg-[#…]`/`text-[#…]`/`border-[#…]` trong `.tsx`.
- `frontend/src/app/__tests__/package-lock.test.ts` + `npx npm@10 ci --dry-run`: bảo đảm lockfile sạch cho image Docker npm 10.
- `frontend/e2e/dashboard.spec.ts`: quét `@axe-core/playwright` (WCAG 2.1 AA) cả chế độ sáng/tối ở desktop (1280px) và mobile (360px).

> 2026-12-17 accepted by Tùng Nguyễn: Approved in master plan
