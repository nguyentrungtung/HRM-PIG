---
id: TASK-086
title: Nâng cấp UX Lịch: highlight hôm nay, click ô tạo sự kiện và kéo thả đổi lịch
status: done
type: feature
priority: P1
tags: [frontend, calendar, ux, accessibility]
size: M
template: 4
goal_ref: G8
change: 
depends_on: []
assignee:
branch: feature/TASK-086-nang-cap-ux-lich-highlight-hom-nay-click
worktree: ../HRM-TASK-086
issue:
created: 2026-12-17
plan_approved: Tùng Nguyễn 2026-12-17 11:50
started: 2026-12-17
done: 2026-12-17
---
# TASK-086 — Nâng cấp UX Lịch: highlight hôm nay, click ô tạo sự kiện và kéo thả đổi lịch

## 1. Understand
- **Source:** Yêu cầu nâng cấp UX Lịch từ người dùng (Tùng Nguyễn, 2026-12-17), mở rộng trải nghiệm giao diện trên nền tính năng đã triển khai ở `TASK-069` / `TASK-070` (`docs/modules/calendar.md`, mục tiêu `G8`, `US-44`, `US-45`, `FR-54`, `FR-55`, `BR-36`).
- **Hiện trạng đã đọc trực tiếp trong mã nguồn:**
  - `frontend/src/features/calendar/components/CalendarGrid.tsx:78` chỉ đánh dấu hôm nay bằng `font-bold text-link` ở chế độ Tháng/Tuần (rất khó nhận biết); `DayView` (`CalendarGrid.tsx:47-58`) không highlight hôm nay; `todayKey` (`CalendarGrid.tsx:105`) dùng `dayjs().format('YYYY-MM-DD')` theo giờ cục bộ trình duyệt thay vì `Asia/Ho_Chi_Minh`.
  - `CalendarGrid.tsx:107-113` thay toàn bộ lưới bằng `<Empty />` khi `items.length === 0`, khiến tháng/tuần/ngày trống không thấy hôm nay và không thể click ô ngày để tạo sự kiện.
  - Chế độ Tuần (`CalendarGrid.tsx:136-148`) chỉ là 7 thẻ ngày không có khung giờ; chế độ Ngày (`CalendarGrid.tsx:47-58`) chỉ là danh sách phẳng; chưa có thao tác click ô ngày/khung giờ để mở `EventFormModal` điền sẵn ngày/giờ và chưa hỗ trợ kéo-thả đổi lịch.
  - `CalendarFeedService.java:106-108` và `CalendarEventService.java:160-161` tính cờ `editable = can(UPDATE) || can(DELETE)` cho `COMPANY_EVENT`, trong khi `PUT /api/v1/calendar/events/{id}` (`CalendarEventService.java:98`) yêu cầu `CALENDAR:UPDATE` — nếu không kiểm quyền `CALENDAR:UPDATE` phía frontend, người chỉ có `CALENDAR:DELETE` sẽ bị lỗi `403` khi kéo-thả hoặc bấm Sửa.
  - `frontend/src/features/calendar/api/useCalendarApi.ts:142-156` lặp hook `useCalendarUnits` trùng với `useUnits` đã xuất tại `frontend/src/features/organization/index.ts:6`; `CalendarPage.tsx:138,149,157` truyền chuỗi đã `t(...)` vào `useNotify` (trong khi `useNotify` tự gọi `t(key, values)`); `ERR_KEYS` thiếu `CAL_EVENT_MANAGED_BY_BOOKING`.
- **Mục tiêu:** Nâng cấp UX trang `/calendar` cho cả nhân viên thường và HR/Admin:
  1. Highlight ngày hôm nay nổi bật, rõ ràng (cả sáng/tối, chuẩn WCAG 2.1 AA, múi giờ `Asia/Ho_Chi_Minh`), hiển thị cả khi kỳ lịch chưa có sự kiện.
  2. Click vào ô ngày (Tháng) hoặc ô khung giờ / dải cả ngày (Tuần/Ngày) — và nút bàn phím tương ứng — mở `EventFormModal` điền sẵn ngày (và giờ trong Tuần/Ngày) mà không làm nhảy `anchor`; click sự kiện hoặc `+N sự kiện` không kích hoạt tạo mới.
  3. Nâng cấp cả chế độ Tuần và Ngày thành lưới khung giờ (`CalendarTimeGrid.tsx`) có dải cả ngày + các hàng theo giờ.
  4. Hỗ trợ kéo-thả (Native HTML5 DnD, không thêm dependency) để dời ngày/giờ sự kiện hợp lệ, có xác nhận `useConfirm({ tone: 'primary' })`, hỗ trợ chuỗi lặp (dời toàn bộ chuỗi), bảo vệ quyền và xung đột `version` (`409`).
  5. Gộp hook `useCalendarUnits` sang `useUnits` từ `../../organization`.

## 2. Clarifications
- [x] Actor & permission — Mọi tài khoản có `CALENDAR:VIEW` tạo được sự kiện `PERSONAL` (click ô ngày/giờ) và kéo-thả sự kiện `PERSONAL` của chính mình (`ownerAccountId == caller`, `editable === true`). Sự kiện `COMPANY_EVENT` chỉ kéo-thả và mở form Sửa được khi người dùng có `CALENDAR:UPDATE` (`can(me, companyId, 'CALENDAR:UPDATE')`), tránh lỗi 403 với người chỉ có `CALENDAR:DELETE`. Các lớp chỉ đọc (`MEETING`, `LEAVE`, `HOLIDAY`, `BIRTHDAY`, `CONTRACT_EXPIRY`, `DOCUMENT_EXPIRY`) không kéo-thả được; riêng `MEETING` có tooltip giải thích sửa tại `/meeting-rooms`.
- [x] Data & validation — Giữ nguyên hợp đồng API `GET /calendar/events/{id}` và `PUT /calendar/events/{id}` (`CalendarEventRequest` gồm `version`, `startAt`, `endAt`, `allDay`, `recurrenceRule`, `recurrenceUntil`, `audienceType`, `unitIds`, `employeeIds`). Mọi tính toán ngày/giờ chạy theo múi giờ cố định `Asia/Ho_Chi_Minh` (UTC+7, không DST), giữ nguyên thời lượng sự kiện; sự kiện cả ngày giữ mốc `00:00:00+07:00` → `23:59:59+07:00`; khung giờ mặc định khi click ô giờ `HH:00` là `HH:00` → `(HH+1):00` (giờ 23 → `23:59`).
- [x] Edge cases — Kỳ lịch trống (0 sự kiện) vẫn hiển thị lưới đầy đủ kèm thông báo trạng thái trống không chặn thao tác; thả vào đúng ô/khung giờ ban đầu không gọi API và báo `notify.info('calendar.drag.unchanged')`; sự kiện nhiều ngày tính `deltaDays` theo ô ngày nơi người dùng nắm kéo (`sourceDateKey`); sự kiện lặp dời đồng thời `startAt`, `endAt` và `recurrenceUntil` (nếu có) theo cùng `deltaDays`; chống kéo/gửi đồng thời bằng ref lock + `mutateAsync` trên `useConfirm`; xử lý `409 COMMON_CONFLICT` bằng thông báo lỗi và tự tải lại lưới.
- [x] Errors — Mọi lỗi từ `GET`/`PUT` khi kéo-thả được ánh xạ qua `calendarErrorKey` (`COMMON_CONFLICT`, `COMMON_FORBIDDEN`, `COMMON_NOT_FOUND`, `CAL_INVALID_TIME_RANGE`, `CAL_INVALID_RECURRENCE`, `CAL_INVALID_AUDIENCE`, `CAL_EVENT_MANAGED_BY_BOOKING`, fallback `calendar.errors.failed`) và hiển thị qua `<Alert type="error">` trên trang, không hiển thị toast thành công.
- [x] Numbers — Lưới tháng tối đa 42 ô ngày; lưới tuần 7 ngày × 24 hàng giờ (`00:00`–`23:00`, tự cuộn tới `07:00`) + 1 dải cả ngày; lưới ngày 1 cột × 24 hàng giờ + dải cả ngày; thao tác kéo-thả gửi tối đa 1 `GET` + 1 `PUT` sau khi người dùng xác nhận.
- [x] State — Kéo-thả không thay đổi `scope` hay loại sự kiện; kéo sự kiện có giờ vào dải cả ngày chuyển sang `allDay = true`, kéo sự kiện cả ngày vào ô giờ chuyển sang `allDay = false` dài 1 giờ; thả sự kiện thành công tự động reset mốc nhắc phía backend (`CalendarEventService.update`) và invalidate `calendarKeys.all`.
- [x] Integrations — FE-only MVP, tái sử dụng endpoint `GET/PUT /api/v1/calendar/events/{id}` đã có trong `docs/api/openapi.yaml` và `useUnits` từ `frontend/src/features/organization/index.ts`; không sửa backend hay OpenAPI.
- [x] Scope — Không xây dựng ngoại lệ từng buổi đơn lẻ trong chuỗi lặp (`recurrence exception`), không sửa backend/OpenAPI, không thêm thư viện DnD mới, không đụng tới tính năng đặt phòng họp (`/meeting-rooms`).

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Highlight ngày hôm nay theo thiết kế nào (sáng/tối, múi giờ, kỳ trống)? | CONFIRMED: Nền tint `bg-primary-bg`, viền `ring-2 ring-inset ring-primary`, nhãn số ngày `bg-primary text-on-primary`, huy hiệu `"Hôm nay"` + `aria-current="date"`, múi giờ `Asia/Ho_Chi_Minh`, áp dụng cả Tháng/Tuần/Ngày kể cả khi kỳ trống (giữ lưới + banner trống không chặn), WCAG 2.1 AA sáng/tối + `motion-reduce:transition-none`. | Tùng Nguyễn, 2026-12-17 |
| 2 | Click ô ngày/giờ tạo sự kiện và cách tránh `nested-interactive`? | CONFIRMED: Click vùng trống của ô ngày/giờ (hoặc nút `+`/ô trống bàn phím cùng cấp, không lồng interactive) mở `EventFormModal` điền sẵn qua `draftSlot` mà không đổi `anchor`; click pill sự kiện hoặc `+N sự kiện` gọi `stopPropagation` (`+N` chuyển sang xem Ngày). | Tùng Nguyễn, 2026-12-17 |
| 3 | Phạm vi khung giờ cho chế độ Tuần và Ngày? | CONFIRMED: Nâng cấp cả Tuần và Ngày thành lưới khung giờ (`CalendarTimeGrid.tsx`: dải cả ngày + các hàng theo giờ) hỗ trợ click điền sẵn giờ và kéo-thả đổi ngày/giờ. | Tùng Nguyễn, 2026-12-17 |
| 4 | Thư viện kéo-thả, quyền, chuỗi lặp, hộp thoại xác nhận và phạm vi backend? | CONFIRMED: Dùng Native HTML5 DnD (0 dependency mới); chỉ cho kéo `PERSONAL_EVENT` (chủ sở hữu) và `COMPANY_EVENT` khi có `CALENDAR:UPDATE` (sửa bẫy `CALENDAR:DELETE`-only); các lớp chỉ đọc không kéo được (`MEETING` có tooltip trỏ `/meeting-rooms`); sự kiện lặp chọn Phương án A (cho phép kéo, dời toàn bộ chuỗi gồm `startAt`, `endAt`, `recurrenceUntil` với cảnh báo rõ trong `useConfirm({ tone: 'primary' })`); luôn xác nhận bằng `useConfirm({ tone: 'primary' })` khi đổi ô và `notify.info` khi thả cùng ô; FE-only không sửa backend/OpenAPI. | Tùng Nguyễn, 2026-12-17 |

## Acceptance criteria
- [x] AC1 — Given người dùng mở `/calendar` ở chế độ Tháng, Tuần hoặc Ngày (kể cả khi kỳ lịch không có sự kiện nào) ở chế độ sáng hoặc tối When ngày hôm nay theo múi giờ `Asia/Ho_Chi_Minh` nằm trong phạm vi hiển thị Then lưới vẫn được render đầy đủ kèm thông báo trạng thái trống không chặn thao tác, ô/cột hôm nay nổi bật bằng `bg-primary-bg`, `ring-primary`, nhãn số ngày `bg-primary text-on-primary`, nhãn `"Hôm nay"` và `aria-current="date"`, đạt chuẩn axe WCAG 2.1 AA và tôn trọng `reducedMotion`.
- [x] AC2 — Given người dùng đang xem lịch Tháng When người dùng click vào vùng trống của một ô ngày (hoặc kích hoạt nút `+` cùng cấp bằng bàn phím) Then `EventFormModal` mở ra với `startDate` và `endDate` điền sẵn đúng ngày đó (`09:00–10:00`) mà không thay đổi `anchor` của lưới.
- [x] AC3 — Given người dùng đang xem lịch Tuần hoặc Ngày When người dùng click vào một ô khung giờ (vd `14:00`) hoặc ô dải cả ngày Then `EventFormModal` mở ra điền sẵn đúng ngày và khung giờ `14:00–15:00` (hoặc `allDay = true` khi click dải cả ngày) và đóng/mở lại trên ô khác vẫn cập nhật đúng giá trị khởi tạo.
- [x] AC4 — Given một ô lịch có sự kiện hoặc nhãn `+N sự kiện` When người dùng click vào pill sự kiện hoặc `+N sự kiện` Then pill mở `EventDetailDrawer` (và `+N sự kiện` chuyển sang chế độ Ngày của ngày đó) mà không mở `EventFormModal`.
- [x] AC5 — Given sự kiện `PERSONAL_EVENT` của chính chủ hoặc `COMPANY_EVENT` khi người dùng có `CALENDAR:UPDATE` When người dùng kéo-thả sự kiện sang ngày/khung giờ khác Then ô đích được highlight khi di chuột qua, thả mở hộp thoại `useConfirm({ tone: 'primary' })`, xác nhận gửi 1 `GET` + 1 `PUT /calendar/events/{id}` bảo toàn thời lượng/giờ VN và `version`, làm mới lưới và hiện toast thành công; thả lại đúng vị trí cũ chỉ hiện `notify.info` và không gọi API.
- [x] AC6 — Given sự kiện lặp (`recurrenceRule !== 'NONE'`, có hoặc không có `recurrenceUntil`) When người dùng kéo-thả một lần xuất hiện sang ngày/giờ khác Then hộp thoại `useConfirm` cảnh báo rõ toàn bộ chuỗi lặp sẽ được dời và khi xác nhận hệ thống dời `startAt`, `endAt` và `recurrenceUntil` (nếu có) theo cùng độ lệch; khi máy chủ trả `409 COMMON_CONFLICT` trang hiện thông báo lỗi và tải lại lịch.
- [x] AC7 — Given sự kiện thuộc lớp chỉ đọc (`MEETING`, `LEAVE`, `HOLIDAY`, `BIRTHDAY`, `CONTRACT_EXPIRY`, `DOCUMENT_EXPIRY`) hoặc `COMPANY_EVENT` do người dùng chỉ có `CALENDAR:VIEW` / `CALENDAR:DELETE` (không có `CALENDAR:UPDATE`) xem When hiển thị trên lịch và mở ngăn chi tiết Then sự kiện không có thuộc tính kéo-thả (`draggable=false`), `MEETING` có tooltip chỉ dẫn sửa ở `/meeting-rooms`, và nút `Sửa sự kiện` không hiện cho người thiếu `CALENDAR:UPDATE`; đồng thời `EventFormModal` dùng `useUnits` từ `../../organization` thay cho `useCalendarUnits`.

## Out of scope
- Ngoại lệ từng buổi đơn lẻ trong chuỗi lặp (`recurrence exception` / bảng DB mới).
- Thay đổi backend Java, `docs/api/openapi.yaml`, `schema.d.ts`, hoặc thêm dependency npm mới.
- Thay đổi luồng đặt phòng họp (`/meeting-rooms`).

## 3. Solution
### Approach
1. **Token CSS (`frontend/src/shared/ui/tailwind.css`):** Bổ sung đúng 2 biến màu dẫn xuất từ Ant Design CSS vars trong `@theme inline`: `--color-primary-bg: var(--ant-color-primary-bg)` và `--color-on-primary: var(--ant-color-text-light-solid)` (0 mã hex cứng, tuân thủ `ADR-0012` và `.agent/rules/project/frontend.md`).
2. **Hàm thuần lịch & kéo-thả (`frontend/src/features/calendar/components/calendarUtils.ts`):**
   - Bổ sung `vnTodayKey(now?)` dùng `VN_DATE_FMT` (`Asia/Ho_Chi_Minh`), `vnHour(iso)`, `isAllDayBannerItem(item)`, `TIME_GRID_HOURS` (`0..23`), `DraftSlot`, `DragPayload`, `MoveTarget`, `canDragOccurrence(item, canUpdateCompany)`, `isNoOpMove(drag, target)`, `computeMovedSchedule(detail, drag, target)`, `buildMoveRequest(detail, moved)`.
   - Phép dịch thời gian dựa trên chênh lệch ngày theo `Asia/Ho_Chi_Minh` (UTC+7 cố định, không DST): dịch cả `startAt`, `endAt` theo cùng `deltaMs` (giữ nguyên thời lượng và phút trong ngày), dịch `recurrenceUntil` theo `deltaDays` (kẹp không nhỏ hơn ngày bắt đầu mới), và hỗ trợ chuyển đổi qua lại giữa dải cả ngày và ô khung giờ.
3. **API & chống trùng lặp hook (`frontend/src/features/calendar/api/useCalendarApi.ts`):**
   - Xuất `fetchCalendarEvent(id)` dùng chung cho `useCalendarEvent` và gọi trực tiếp khi xác nhận kéo-thả để luôn lấy `version` và danh sách mời mới nhất.
   - Thêm `CAL_EVENT_MANAGED_BY_BOOKING` vào `ERR_KEYS`; thêm `onError` invalidate `calendarKeys.all` trong `useUpdateCalendarEvent` để lưới tự đồng bộ lại khi gặp `409 COMMON_CONFLICT`.
   - Xoá `useCalendarUnits`, `CompanyUnitOption`, `calendarKeys.units`; cập nhật `EventFormModal.tsx` dùng `useUnits(loadInvitees ? companyId : undefined)` từ `../../organization`.
4. **Thành phần giao diện (`OccurrenceButton.tsx`, `CalendarGrid.tsx`, `CalendarTimeGrid.tsx`, `EventFormModal.tsx`, `EventDetailDrawer.tsx`, `CalendarPage.tsx`):**
   - Tách `OccurrenceButton.tsx` dùng chung cho lưới Tháng và lưới khung giờ Tuần/Ngày: xử lý `e.stopPropagation()`, `draggable={canDrag && !moving}`, con trỏ `cursor-grab`, `motion-reduce:transition-none`, và `<Tooltip>` cho `MEETING`.
   - `CalendarGrid.tsx`: luôn render lưới (kể cả khi `items.length === 0`, kèm banner trống `role="status"` không chặn thao tác), highlight hôm nay nổi bật bằng `bg-primary-bg ring-2 ring-inset ring-primary`, nhãn ngày tròn `bg-primary text-on-primary`, nhãn `"Hôm nay"` và `aria-current="date"`. Ô ngày cho phép click vùng trống tạo sự kiện, có nút `IconButton` `+` cùng cấp cho bàn phím (tránh `nested-interactive`), nút `+N sự kiện` gọi `onOpenDay(day)` để chuyển sang xem Ngày, và nhận sự kiện kéo-thả với `data-drop="target"`.
   - `CalendarTimeGrid.tsx` (mới): dùng chung cho chế độ Tuần (7 cột, cuộn ngang trên màn hình nhỏ) và Ngày (1 cột). Gồm header ngày (highlight hôm nay nhất quán), dải cả ngày / nhiều ngày, và 24 hàng giờ (`00:00–23:00`, tự cuộn tới `07:00` khi mount). Mỗi ô giờ có các `OccurrenceButton` và một nút vùng trống `<button type="button" aria-label=...>` cùng cấp (giống mẫu `RoomScheduleGrid.tsx:111-119`, không lồng interactive) để click/bàn phím tạo sự kiện điền sẵn đúng giờ, đồng thời là vùng thả (`data-date`, `data-hour`, `data-drop="target"`).
   - `EventFormModal.tsx`: nhận `initialSlot: DraftSlot`, điền sẵn `startDate`, `startTime`, `endDate`, `endTime` (`HH:00 → (HH+1):00`, giờ 23 → `23:59`) và `allDay`; cập nhật `key` của `EventFormBody` gồm `date`, `startHour`, `allDay`.
   - `EventDetailDrawer.tsx`: nhận `canUpdateCompany` và `canDeleteCompany` để ẩn nút `Sửa sự kiện` khi người dùng chỉ có `CALENDAR:DELETE` và ẩn `Xoá sự kiện` khi chỉ có `CALENDAR:UPDATE` (sự kiện cá nhân vẫn theo `detail.editable`).
   - `CalendarPage.tsx`: quản lý `draftSlot`, `moveError`, `moving`, `moveLockRef`; tích hợp `useConfirm({ tone: 'primary' })` cho kéo-thả đổi lịch và `notify.info('calendar.drag.unchanged')` cho thả cùng vị trí; sửa các lời gọi `notify.success` truyền trực tiếp khoá i18n.
5. **Bản địa hoá (`frontend/src/shared/i18n/{vi,en}.ts`):** Chỉ bổ sung khoá trong namespace `calendar:` (`actions.createOnDate`, `actions.createAtSlot`, `actions.createAllDay`, `drag.*`, `done.move`, `errors.managedByBooking`).

### Alternatives considered
- **Thư viện DnD (`@dnd-kit/core`):** Loại vì `frontend/package.json` chưa có thư viện DnD, React 19.3 + TS 6 có rủi ro xung đột peer-dep với `@dnd-kit/core` v6, tăng kích thước bundle trong khi lưới ô chữ nhật không cần animation phức tạp và dự án đã có tiền lệ Native HTML5 DnD ổn định tại `UnitTree.tsx` + `e2e/org-tree.spec.ts`.
- **Thêm endpoint backend `PATCH /api/v1/calendar/events/{id}/reschedule`:** Loại ở phạm vi MVP vì cần sửa backend + `docs/api/openapi.yaml` + `schema.d.ts` (điểm nóng xung đột với các nhánh song song) trong khi `GET` + `PUT /calendar/events/{id}` đã hỗ trợ đầy đủ kiểm quyền, `@Version`, `Asia/Ho_Chi_Minh` và tự đặt lại nhắc lịch.
- **Tắt kéo-thả với sự kiện lặp:** Loại vì người dùng đã chốt Phương án A — cho phép dời cả chuỗi lặp kèm cảnh báo rõ ràng trong `useConfirm`.

### Touches
- `frontend/src/shared/ui/tailwind.css` (chỉ thêm `--color-primary-bg`, `--color-on-primary` — dùng chung toàn SPA)
- `frontend/src/features/calendar/api/useCalendarApi.ts` (dùng nội bộ feature `calendar`)
- `frontend/src/features/calendar/components/calendarUtils.ts` (dùng bởi các component `calendar`)
- `frontend/src/features/calendar/components/OccurrenceButton.tsx` *(mới)*
- `frontend/src/features/calendar/components/CalendarTimeGrid.tsx` *(mới)*
- `frontend/src/features/calendar/components/CalendarGrid.tsx`
- `frontend/src/features/calendar/components/EventFormModal.tsx`
- `frontend/src/features/calendar/components/EventDetailDrawer.tsx`
- `frontend/src/features/calendar/pages/CalendarPage.tsx`
- `frontend/src/shared/i18n/vi.ts`, `frontend/src/shared/i18n/en.ts` (chỉ nhánh `calendar:`)
- `frontend/src/features/calendar/__tests__/calendarUtils.test.ts` *(mới)*, `frontend/src/features/calendar/__tests__/calendar.test.tsx`, `frontend/e2e/calendar.spec.ts`
- `docs/modules/calendar.md`, `docs/qa/TASK-086.md`

### Risks
- **Vi phạm axe `nested-interactive` hoặc tương phản màu ở chế độ tối:** Phát hiện tự động bằng Playwright `@axe-core/playwright` (`WCAG_21_AA`) trên cả light & dark mode + `reducedMotion: 'reduce'`; tránh hoàn toàn bằng cách đặt nút bàn phím cùng cấp với `OccurrenceButton`.
- **Xung đột sửa đồng thời (`409 COMMON_CONFLICT`) hoặc bấm đúp khi kéo-thả:** Phát hiện bằng test MSW mô phỏng 409 và double-drop; giảm thiểu bằng `fetchQuery(..., staleTime: 0)`, `useConfirm` giữ nút bận theo `mutateAsync`, ref lock, và invalidate `calendarKeys.all` khi lỗi.
- **Vượt giới hạn ESLint (`max-lines-per-function: 60`, `complexity: 10`, cấm `style={}` và mã hex):** Chia nhỏ component/hàm thuần ngay từ đầu và chạy `eslint --max-warnings=0` + `depcruise` ở từng checkpoint.
- **Sự kiện công ty cũ có nhân viên mời đã nghỉ việc bị backend trả `422 CAL_INVALID_AUDIENCE` khi `PUT`:** Bề mặt lỗi qua `<Alert type="error">` bằng `calendarErrorKey` (không làm hỏng dữ liệu, người dùng mở form Sửa để cập nhật danh sách mời).
- **Hoàn tác (rollback):** Thay đổi thuần frontend không migration DB; có thể rollback sạch về `kit/TASK-086/base` hoặc revert PR không ảnh hưởng dữ liệu.

### Slices
1. **Slice 1 (Plan + TDD Red):** Hoàn thiện kế hoạch `TASK-086`, tạo `docs/qa/TASK-086.md`, chốt `plan-ok`, viết bộ test unit/component/E2E fail trước (`calendarUtils.test.ts`, `calendar.test.tsx`, `e2e/calendar.spec.ts`).
2. **Slice 2 (Tokens + Utilities + API dedupe + Modal/Drawer):** Cập nhật `tailwind.css`, `i18n`, `calendarUtils.ts`, `useCalendarApi.ts` (kèm thay `useCalendarUnits` bằng `useUnits`), `EventFormModal.tsx`, `EventDetailDrawer.tsx`.
3. **Slice 3 (Grid + TimeGrid + Drag-and-drop wiring):** Tạo `OccurrenceButton.tsx`, `CalendarTimeGrid.tsx`, nâng cấp `CalendarGrid.tsx` và `CalendarPage.tsx`; kiểm tra toàn bộ unit/component tests xanh, `format_check`, `lint`, `typecheck`, `arch`.
4. **Slice 4 (E2E + Coverage + Docs + Review):** Chạy Playwright E2E (light + dark + axe + click + drag-drop), chạy `kit-run testcov`, cập nhật `docs/modules/calendar.md` và `docs/qa/TASK-086.md`, gửi `@verifier` review, sửa phát hiện và hoàn tất `kit-task verify` → `finish`.

## 4. Test plan
Xem ma trận ca kiểm thử chi tiết tại [docs/qa/TASK-086.md](../../docs/qa/TASK-086.md) (TC-01…TC-08). Toàn bộ unit test và component test được viết và chạy fail trước khi cài đặt code (TDD Red-to-Green).

## 5. Implementation steps
1. Hoàn thiện §1–§4 + `docs/qa/TASK-086.md` và phê duyệt kế hoạch (`kit-task plan-ok`).
2. Viết test TDD fail cho `calendarUtils.test.ts`, `calendar.test.tsx`, `e2e/calendar.spec.ts`.
3. Cài đặt tokens, `calendarUtils`, `useCalendarApi` (+ dedupe `useUnits`), `EventFormModal`, `EventDetailDrawer` và checkpoint.
4. Cài đặt `OccurrenceButton`, `CalendarTimeGrid`, `CalendarGrid`, `CalendarPage`, i18n; chạy check + checkpoint.
5. Chạy E2E Playwright (light/dark/axe) + `kit-run testcov`, cập nhật tài liệu sống (`docs/modules/calendar.md`, `docs/qa/TASK-086.md`, §7) và review độc lập với `@verifier`.

## 7. Result
- **Thay đổi hành vi & mã nguồn:**
  - **Highlight hôm nay (`Asia/Ho_Chi_Minh`):** Bổ sung biến CSS dẫn xuất từ Ant Design (`--color-primary-bg`, `--color-on-primary`) trong `frontend/src/shared/ui/tailwind.css`; thêm `vnTodayKey()` dùng múi giờ VN trong `calendarUtils.ts`; làm nổi bật ô/cột hôm nay (`bg-primary-bg`, `ring-2 ring-inset ring-primary`, nhãn ngày `bg-primary text-on-primary`, huy hiệu `"Hôm nay"`, `aria-current="date"`, `motion-reduce:transition-none`) trên cả Tháng, Tuần và Ngày kể cả kỳ lịch trống (luôn giữ lưới kèm dòng trạng thái trống `role="status"`).
  - **Click ô/khung giờ tạo sự kiện & lưới giờ Tuần/Ngày:** Thêm `CalendarTimeGrid.tsx` (dải cả ngày + 24 hàng giờ `00:00–23:00`, tự cuộn tới `07:00`) cho cả Tuần và Ngày; tách `OccurrenceButton.tsx` chặn nổi bọt (`stopPropagation`) và thêm nút bàn phím cùng cấp không vi phạm `nested-interactive`; nâng cấp `EventFormModal.tsx` nhận `initialSlot` (`DraftSlot`) + đồng bộ `form.resetFields()` / `form.setFieldsValue()` khi mở lại modal mà không đổi `anchor`; click `+N sự kiện` chuyển sang chế độ Ngày.
  - **Kéo-thả đổi lịch & phân quyền chặt:** Thêm `useCalendarDrag.ts` và bộ hàm thuần `canDragOccurrence`, `isNoOpMove`, `computeMovedSchedule`, `buildMoveRequest` (Native HTML5 DnD, 0 dependency mới). Chỉ kéo được `PERSONAL_EVENT` (chính chủ) và `COMPANY_EVENT` khi có `CALENDAR:UPDATE` (đồng thời tách nút Sửa/Xoá trong `EventDetailDrawer.tsx` theo `CALENDAR:UPDATE`/`CALENDAR:DELETE`); các lớp chỉ đọc không kéo được (`MEETING` có `<Tooltip>` chỉ dẫn sửa ở `/meeting-rooms`). Xác nhận qua `useConfirm({ tone: 'primary' })` (có cảnh báo dời toàn bộ chuỗi lặp khi `recurrenceRule !== 'NONE'`), thả cùng vị trí báo `notify.info`, gọi `fetchCalendarEvent` lấy `version` mới nhất + `PUT /calendar/events/{id}`, invalidate lưới khi lỗi `409 COMMON_CONFLICT`, sửa lời gọi `useNotify` truyền khoá i18n trực tiếp, thêm mã lỗi `CAL_EVENT_MANAGED_BY_BOOKING`.
  - **Gộp hook dùng chung:** Xoá `useCalendarUnits` trùng lặp trong `useCalendarApi.ts` và dùng `useUnits` từ `../../organization` trong `EventFormModal.tsx`.
- **Kiểm chứng:**
  - `npx prettier --check`, `npx tsc --noEmit`, `npx eslint --max-warnings=0`, `npx depcruise src --config .dependency-cruiser.cjs`: 0 lỗi, 0 cảnh báo.
  - Vitest (`src/features/calendar/`): 4/4 tệp, 18/18 ca kiểm thử pass (gồm TC-01..TC-07, TC-09 hồi quy review và toàn bộ test cũ TASK-069/TASK-070).
  - Playwright E2E (`e2e/calendar.spec.ts`): 2/2 pass (TC-08: light & dark mode + `reducedMotion: 'reduce'` + 0 vi phạm axe WCAG 2.1 AA, click ô/khung giờ tạo mới, kéo-thả đổi lịch chuỗi lặp).
  - Sau khi gộp `origin/develop` (PR #74 `TASK-075`): `.agent/scripts/kit-run format_check lint typecheck arch testcov build` pass 6/6 bước (Spotless/Prettier, Checkstyle/PMD/ESLint 0 warning, `tsc`, `ArchitectureTest` + `depcruise`, `mvn verify` JaCoCo ≥ 70% + `c8` Vitest coverage ≥ 70%, Vite + Maven build); `kit-run trace` 0 lỗi.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/calendar.md` |
| Data model (migrations → data-model doc) | n/a — thuần frontend, không thay đổi schema hay migration |
| API contract | n/a — tái sử dụng nguyên trạng `GET/PUT /api/v1/calendar/events/{id}` trong `docs/api/openapi.yaml` |
| Security / personal data | n/a — không thêm trường dữ liệu cá nhân hay điểm cuối mới; siết kiểm `CALENDAR:UPDATE` phía UI khớp backend |
| Glossary (`docs/GLOSSARY.md`) | n/a — không bổ sung thuật ngữ nghiệp vụ mới |
| Architecture / module boundaries | n/a — giữ nguyên biên feature `calendar` (chỉ import public API `useUnits` từ `features/organization/index.ts`, `depcruise` pass) |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — nâng cấp UX trên các yêu cầu US-44/US-45/FR-54/FR-55/BR-36 đã ghi nhận ở TASK-069 |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — tuân thủ ADR-0012 (CSS vars từ tokens.ts) và không thêm thư viện mới |

## Risks / rollback notes
- Thuần frontend, không có Flyway migration hay thay đổi OpenAPI contract → rollback an toàn bằng revert PR hoặc `kit-task rollback`.

## Progress log
- 2026-12-17 15:49 — checkpoint cp-7: sync origin/develop (PR #80 TASK-090 + PR #78 TASK-082) and refresh review
- 2026-12-17 15:49 — Review: BLOCKER 0 (1 fixed: EventFormModal edit reset on re-render) · MAJOR 0 (1 fixed: isolated drag mutation, closable/cleared moveError, 404 invalidate) · MINOR 2 fixed (scrollRef relative, §3 wording) — by verifier (re-synced origin/develop @ f76e4c6) [code 20ff3bafd6af]
- 2026-12-17 14:39 — checkpoint cp-6: sync origin/develop (PR #75) and re-verify
- 2026-12-17 14:06 — Review: BLOCKER 0 (1 fixed: EventFormModal edit reset on re-render) · MAJOR 0 (1 fixed: isolated drag mutation, closable/cleared moveError, 404 invalidate) · MINOR 2 fixed (scrollRef relative, §3 wording); clean merge with origin/develop (PR #75 TASK-089) — by verifier [code 223c249f0989]
- 2026-12-17 13:36 — finished, PR to develop
- 2026-12-17 13:08 — checkpoint cp-5: record verifier review and post-merge testcov verification
- 2026-12-17 13:08 — Review: BLOCKER 0 (1 fixed: EventFormModal edit reset on re-render) · MAJOR 0 (1 fixed: isolated drag mutation, closable/cleared moveError, 404 invalidate) · MINOR 2 fixed (scrollRef relative, §3 wording) — by verifier [code 0436f7cfb608]
- 2026-12-17 12:32 — checkpoint cp-4: fix review BLOCKER/MAJOR/MINOR findings and add TC-09 regression tests
- 2026-12-17 12:11 — checkpoint cp-3: update calendar docs, QA matrix, and verify full frontend coverage and E2E
- 2026-12-17 11:58 — checkpoint cp-2: implement calendar UX upgrade, hourly time-grid, drag-drop, and useUnits dedupe
- 2026-12-17 11:50 — checkpoint cp-1: plan and QA test matrix approved
- 2026-12-17 11:50 — Plan approved by Tùng Nguyễn
- 2026-12-17 11:41 — started in worktree ../HRM-TASK-086 on feature/TASK-086-nang-cap-ux-lich-highlight-hom-nay-click (base: origin/develop)
- 2026-12-17 — created

## Handoff notes
