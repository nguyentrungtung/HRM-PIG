---
title: UI design system
category: reference
status: draft
owner:
updated: 2026-12-17
---
# UI design system — HRM-PIG
<!-- Owned by kit-sa (§5) when the product has a UI. BA defines WHAT each screen shows (wireframes + 4 states in the stories);
     this file defines HOW it looks and behaves. The Full-stack Developer uses only these tokens/components — no ad-hoc colours,
     spacing or one-off components. Change a token here first, then in code (tokens file path below). -->

## 1. Stack
| Concern | Choice | Why (ADR) |
|---|---|---|
| UI framework | React 19 + TypeScript strict + Vite | ADR-0009, ADR-0017 |
| Component library | Ant Design 6 (Table, Form, Tree, Calendar, Upload, Drawer), locale vi_VN | ADR-0009, ADR-0017 |
| Styling | Ant Design theme tokens (ConfigProvider) cho component Ant + **Tailwind CSS 4** cho bố cục và component tự viết; thứ tự `@layer theme, base, antd, components, utilities` | ADR-0012 |
| Server state | TanStack Query (cache, retry, invalidation sau mutation) | ADR-0009 |
| Client state | Không thư viện riêng; React context cho phiên/ngôn ngữ; Zustand chỉ khi thật cần | ADR-0009 |
| Forms & validation | react-hook-form + zod, schema khớp type sinh từ openapi.yaml; lỗi máy chủ RFC 9457 gắn vào trường | ADR-0009 |
| i18n | i18next, mặc định `vi`, sẵn `en`; định dạng ngày dd/MM/yyyy, số 1.234.567, tiền "đ" | ADR-0009 |
| Tokens file in code | `frontend/src/shared/ui/tokens.ts` = nguồn duy nhất → `theme.ts` (Ant `ThemeConfig`, `cssVar` prefix `ant`) → Ant phát biến CSS `--ant-*` → `tailwind.css` (`@theme inline` chỉ tham chiếu `var(--ant-…)`, không có mã màu). Class Tailwind: `bg-primary`, `text-danger`, `text-text-muted`, `border-border`, `bg-surface`, `bg-bg`… | ADR-0012 |
| Component tự viết | `frontend/src/shared/ui/` — HTML ngữ nghĩa + Tailwind, đủ 4 trạng thái và a11y; dùng khi Ant Design không có | ADR-0012 |
| Biểu đồ | Apache ECharts 6 (`echarts/core` + `SVGRenderer`, `langVI`, `AriaComponent`) qua wrapper `frontend/src/shared/ui/charts/` (`no-direct-echarts` trong `depcruise`) | ADR-0025 |

## 2. Design tokens
| Token | Light | Dark | Use |
|---|---|---|---|
| color.primary | #1F6FEB | #2F81F7 (Ant dark → #2B71D5) | primary actions (chữ trắng ≥ 4.5:1) |
| color.link | #0969DA | #58A6FF (Ant dark → #4E90DC) | chữ màu thương hiệu: link, tên app (`text-link`), số trang đang chọn (Pagination) và tab đang chọn (Tabs) — primary tối thành chữ chỉ 3,65:1 |
| color.selected / onPrimary | #1F6FEB / #FFFFFF | #1F6FEB / #FFFFFF | mục menu đang chọn (4.6:1), chữ trên nút primary |
| color.onDanger | #FFFFFF | #0D1117 | chữ trên nút đỏ (Ant dark dùng cùng màu đỏ cho chữ và nền nút) |
| color.danger | #D1242F | #FF6B6B (Ant dark → #DC5E5E) | destructive actions, errors |
| color.success / warning / info | #1A7F37 / #9A6700 / #0969DA | #3FB950 / #D29922 / #58A6FF | feedback |
| color.bg / surface / border | #F6F8FA / #FFFFFF / #D0D7DE | #0D1117 / #161B22 / #30363D | layout |
| color.text / text-muted | #1F2328 / #59636E | #E6EDF3 / #9198A1 | text (contrast ≥ 4.5:1 on bg) |
| chart.* (primary/info/success/warning/danger/accent/teal/neutral) | #1F6FEB / #0969DA / #1A7F37 / #9A6700 / #D1242F / #8250DF / #0E7C7B / #59636E | #58A6FF / #38BDF8 / #3FB950 / #D29922 / #FF6B6B / #BC8CFF / #39C5CF / #9198A1 | bảng màu biểu đồ ECharts (ADR-0025, tương phản ≥ 4.5:1 trên `surface` ở cả hai chế độ, kiểm tự động trong `theme.test.ts`) |
| font.family · size scale | "Be Vietnam Pro", system-ui · 12/14/16/20/24/32 | cùng | có đủ dấu tiếng Việt |
| space scale | 4/8/12/16/24/32 | cùng | |
| radius · shadow | 6 px · shadow nhẹ cho Drawer/Modal | cùng | |

## 3. Breakpoints & layout
Mobile < 640 px: menu dạng Drawer, bảng chuyển thành danh sách thẻ, nút chấm công to giữa màn hình · Tablet < 1024 px: menu thu gọn ·
Desktop ≥ 1024 px: menu trái + nội dung + Drawer chi tiết. Tối thiểu dùng được ở 360 px (NFR-05).

**Đường dẫn trang (TASK-056).** URL tiếng Anh, là tài nguyên REST trùng tên với API (`docs/api/openapi.yaml`), chữ thường
kebab-case, khai báo một chỗ ở `frontend/src/shared/paths.ts`; nhãn menu và breadcrumb vẫn tiếng Việt qua i18n.

| Trang | URL |
|---|---|
| Đăng nhập · Kích hoạt (link trong thư mời) | `/login` · `/activate?token=` |
| Trang chủ · Hồ sơ của tôi | `/` · `/me` |
| Nhân sự: danh sách · thêm · chi tiết | `/employees` · `/employees/new` · `/employees/:id` |
| Cơ cấu tổ chức · Công ty | `/units` · `/companies` |
| Danh bạ nội bộ · Sơ đồ tổ chức (TASK-042) | `/directory` · `/org-chart` |
| Vai trò · Tài khoản | `/roles` · `/accounts` |
| Trạng thái hệ thống | `/system-status` |

Menu trái: ở `/` chọn "Trang chủ", không nhóm nào mở; ở trang con chỉ nhóm của trang đó mở; menu thu gọn không tự mở popup.

**Công ty đang làm việc (TASK-057).** Ô chọn trên header (`features/workspace`: `useWorkingCompany`, `CompanySwitcher`):
các công ty người dùng có vai trò (quản trị hệ thống: mọi công ty); chỉ một công ty → hiện tên, không có dropdown; nhớ theo
tài khoản (`workspace:company:<accountId>`), công ty đã lưu không còn hợp lệ → công ty đầu tiên. Trang theo công ty (Cơ cấu,
Nhân sự, Vai trò, Tài khoản) **không** có ô chọn công ty riêng; menu và nút đọc quyền ở công ty này (`can(me, companyId, …)`);
menu chờ danh sách công ty tải xong mới hiện. Trang Công ty vẫn ở cấp tập đoàn. `features/workspace` không import trang nào để
header không kéo trang lazy vào bundle chính.

**Cache (TASK-057).** nginx trả `index.html` (mọi URL trang) với `Cache-Control: no-cache`, `/assets/*` (tên có hash) với
`max-age=31536000, immutable`: build mới có hiệu lực ngay ở lần tải trang kế tiếp.

## 4. Standard states (every data view)
| State | Component | Rule |
|---|---|---|
| Empty | `<EmptyState>` | illustration/text + primary action |
| Loading | `<Skeleton>` / button spinner | no layout shift; disable submit while pending |
| Error | field errors + `<Alert>`; RFC 9457 `detail` mapped to a message | retry where safe |
| Success | toast / inline confirmation / redirect | |

## 5. Accessibility (WCAG 2.1 AA)
Tương phản chữ ≥ 4.5:1 (token trên); mọi thao tác dùng được bằng bàn phím, viền focus rõ; nhãn form gắn `label`; trạng thái không chỉ
truyền bằng màu (thêm chữ/biểu tượng cho trạng thái đơn, bảng công); kiểm bằng quét axe trong Playwright (ESLint jsx-a11y bật lại khi plugin hỗ trợ ESLint 10 — quyết định 2026-12-09, TASK-010).
Người dùng bật "giảm chuyển động" ở hệ điều hành (`prefers-reduced-motion: reduce`) → tắt hiệu ứng của Ant Design (token `motion`) và
các hiệu ứng Tailwind dùng `motion-reduce:` (TASK-052).
Chế độ sáng/tối (TASK-053): lần đầu theo `prefers-color-scheme` của máy, nút trên header đổi và nhớ (`layout:color-mode`);
Ant dùng `theme.darkAlgorithm` + `darkTokens`. Thuật toán tối dịch màu gốc → mọi màu kiểm bằng axe ở cả hai chế độ.

## 6. Component inventory
| Component | Variants | Status (planned / built) | Where |
|---|---|---|---|
| AppLayout: Sider menu theo quyền (thu gọn được, nhớ lựa chọn; mục đang chọn: nền `color.selected`, chữ trắng, vạch 3 px bên trái — TASK-053; nút sáng/tối trên header), Header cố định mép trên (`sticky top-0`, nút menu, tên app, ô "Công ty đang làm việc" — TASK-057, chuông thông báo realtime SSE — TASK-030, TASK-088, menu tài khoản), breadcrumb, Content, Footer (năm, phiên bản) | desktop (mở) / tablet (thu gọn) / mobile < 640 px (Drawer) | built (TASK-051) | shared/ui/AppLayout.tsx, menu khai báo ở app/navigation.ts |
| AppBreadcrumb (từ `handle.crumb` của route, cấp cuối `aria-current="page"`) | — | built (TASK-051) | shared/ui |
| IconButton (nút chỉ có icon: `label` bắt buộc → tooltip + `aria-label`) | — | built (TASK-051) | shared/ui |
| useNotify (toast theo khoá i18n: success / error / info) — mọi thao tác lưu/xoá thành công đều toast (TASK-052) | — | built (TASK-051) | shared/ui |
| useConfirm (hộp thoại xác nhận giữa màn hình trước thao tác nguy hiểm: tiêu đề nêu đối tượng, câu hậu quả, nút đỏ (hoặc `tone: 'primary'` cho thay đổi hoàn tác được như kéo-thả), focus "Huỷ", nút xác nhận bận tới khi xong; trang mở nó bị gỡ → hộp thoại tự đóng, không gửi gì) | — | built (TASK-052) | shared/ui |
| NavigationProgress (thanh mỏng mép trên mỗi lần đổi đường dẫn, tới khi code + dữ liệu đầu tiên của trang xong (chỉ truy vấn trang đang mở còn theo dõi), tối thiểu 300 ms, tính lại khi chọn trang khác giữa chừng; không chạy khi tải lại nền / đổi query string; đứng yên khi "giảm chuyển động") | — | built (TASK-052, TASK-053) | shared/ui, gắn trong AppLayout |
| ColorModeButton (nút mặt trời/mặt trăng, `aria-pressed`) + `useColorMode` | — | built (TASK-053) | app/ (truyền vào AppLayout `actions`) |
| DataTable (lọc, phân trang máy chủ, xuất Excel) | — | planned | shared/ui |
| UnitTree (cây đơn vị, kéo-thả theo vị trí con trỏ: giữa hàng = vào trong, mép trên/dưới = cùng cấp; hàng đích tô nền primary chữ trắng, mép = vạch; thả không đổi gì → thông báo; nút "+" mỗi hàng) | — | built (TASK-053, TASK-056) | features/organization/components/UnitTree.tsx |
| DirectoryCard · OrgChartTree · UnitMembersDrawer (danh bạ nội bộ không lộ PII nhạy cảm, sơ đồ tổ chức toàn tập đoàn có tìm kiếm/mở rộng-thu gọn, cây dọc `< 640 px` cho NFR-05 ≥ 360 px) | desktop / mobile `< 640 px` | built (TASK-042) | features/organization/components/{DirectoryCard,OrgChartTree,UnitMembersDrawer}.tsx |
| OrgTreeSelect (chọn đơn vị theo phạm vi) | single / multi | planned | features/organization |
| FileUpload + FilePreview (PDF/ảnh, ≤ 20 MB) | — | planned | features/document |
| ApprovalTimeline (dòng thời gian duyệt) | — | planned | features/workflow |
| SensitiveField (che/hiện, ghi nhật ký khi hiện) | — | planned | shared/ui |
| PunchButton (chấm công) | — | planned | features/attendance |
| FormulaEditor (gợi ý biến, báo lỗi vị trí) | — | built (TASK-074) | features/payroll/components/FormulaEditor.tsx |
| EChart + useChartTheme (wrapper Apache ECharts 6 dùng `SVGRenderer`, `langVI`, `AriaComponent`, tắt animation khi `prefers-reduced-motion`, fallback kích thước jsdom `280×220`, đọc màu sáng/tối từ `tokens.chart`) | Donut / Horizontal Bar / Combo Bar+Line | built (TASK-087, ADR-0025) | shared/ui/charts/{EChart,chartTheme,echarts}.ts |
| EmptyState / Skeleton / ErrorAlert (RFC 9457) | — | planned | shared/ui |
