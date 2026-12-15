---
id: TASK-036
title: Lập, chốt và mở khoá bảng công tháng + Nhập dữ liệu đầu kỳ: hợp đồng và quỹ phép
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G3
change: 
depends_on: [TASK-021, TASK-032, TASK-034]
assignee:
branch: feature/TASK-036-lap-chot-va-mo-khoa-bang-cong-thang-nhap
worktree: ../HRM-TASK-036
issue:
created: 2026-12-09
plan_approved:
started: 2026-12-15
done:
---
# TASK-036 — Lập, chốt và mở khoá bảng công tháng + Nhập dữ liệu đầu kỳ: hợp đồng và quỹ phép

## 1. Understand
Từ giờ chấm công (file máy + web) và đơn đã duyệt, tính ra **bảng công tạm** theo nhân viên × ngày; HR rà soát, sửa tay có lý do,
rồi **duyệt chốt** thành bảng công chính thức, công bố cho mọi nhân viên xem kèm chú thích ký hiệu. Quy tắc tính (ngưỡng muộn,
nửa công, hạn mức giải trình…) là **tham số theo công ty**, sửa trên giao diện, không sửa code/truy vấn.

Source: US-22 (`docs/ba/stories/US-22-lap-chot-va-mo-khoa-bang-cong-thang.md`); US-53 (`docs/ba/stories/US-53-nhap-du-lieu-dau-ky.md`, gộp TASK-043 ngày 2026-12-09);
yêu cầu bổ sung của người dùng (Tùng Nguyễn, 2026-12-15, trong phiên): nhập file Wise Eye On 39, bảng tạm → duyệt → chính thức, ngưỡng muộn linh động,
hạn mức giải trình có gắn nhãn "vượt", ký hiệu minh bạch, tích "áp dụng phép" trừ quỹ phép.

Facts đã đọc/đo (2026-12-15):
- 5 file thật `T4/T7/T9/T10/T11.26.xlsx` (repo chính, chưa commit): 1 sheet `ThongKe`, tiêu đề "BẢNG THỐNG KÊ CHẤM CÔNG", dòng 4 "Từ ngày 01/11/2026 đến ngày 30/11/2026",
  dòng 6–7 tiêu đề 2 tầng (ngày 1..28–31 + thứ; rồi `Ngày công NT/CT`, `Giờ công`, `Vào trễ Lần/Phút`, `Ra sớm Lần/Phút`, `Tăng ca TC1–3`, `Vắng KP`, `Ngày nghỉ OM/TS/R`).
  Dòng phòng ban (chỉ cột A) xen giữa. Mỗi nhân viên 2 dòng `Vào`/`Ra` (giờ đầu/cuối ngày). Ô: `HH:mm`, `Off`, `V`, rỗng. Tháng 31 ngày đẩy các cột tổng sang phải.
  Mã NV có số 0 đầu (`00178`). 16–22 nhân viên/tháng. Một lần chấm duy nhất bị máy ghi vào ô `Vào` (vd `17:42`, ô Ra rỗng).
  Văn phòng ~08:30–17:30, thứ 7 về ~12:00; Kho Vận ~07:45–17:30 làm cả Chủ nhật. Cuối file có chú thích ký hiệu của máy.
- Bộ nhập hiện tại (`AttendanceImportService`, `TimekeeperFileParser`, bảng `att_import_mapping`) chỉ đọc file **mỗi dòng một lần chấm** (SINGLE/SPLIT) → không đọc được file trên.
- `att_shift` đã có `late_grace_minutes`, `early_leave_grace_minutes`, `break_minutes`; gán ca theo đơn vị/nhân viên; `AttendanceFacade.standardWorkdays`.
- `workflow`: mẫu đơn `ANNUAL_LEAVE`, `UNPAID_LEAVE`, `STATUTORY_LEAVE`(Ốm đau/Thai sản/Hiếu hỷ), `LATE_EARLY`, `ATTENDANCE_EXPLANATION`, `OVERTIME`, `BUSINESS_TRIP`;
  `wf_request` có `submitter_employee_id`, `from_date/to_date/days`, `status`. `WorkflowFacade` chưa có hàm đọc đơn đã duyệt theo kỳ. `PeriodLockPort` đang luôn trả "không khoá".
- `leave`: quỹ phép tính tại chỗ theo tháng (`LeaveCalculator`, `accrue_monthly`), trừ phép khi đơn phép năm được duyệt (`RequestDecisionService`). Chưa ngừng cộng khi nghỉ việc.
- Module `attendance` được phụ thuộc `workflow`, `leave`, `employee` (`.agent/rules/project/modules.md`); `workflow` không phụ thuộc `attendance`.

## 2. Clarifications
- [x] Actor & permission — HR (quyền quản lý chấm công của công ty) lập/tính/sửa/chốt/mở khoá; người duyệt đơn (HR, giám đốc) duyệt giải trình; quản lý trực tiếp **không** duyệt bảng công; nhân viên chỉ xem bảng công của mình (Q3). Sai công ty/không quyền → 403/404 như module hiện tại (`AttendanceGuard`).
- [x] Data & validation — xem §3 Approach (bảng, cột, ràng buộc); file ≤ 20 MB như hiện tại; mã chấm công không khớp → dòng lỗi, không bỏ qua im lặng.
- [x] Edge cases — nhập lại cùng tháng: giờ chấm trùng bị bỏ qua (khoá duy nhất sẵn có); tính lại bảng tạm bao nhiêu lần cũng được; một lần chấm duy nhất; ca thứ 7 nửa ngày; tháng 28–31 ngày; vào/nghỉ giữa tháng (Q6).
- [x] Errors — 409 khi thao tác trên kỳ đã chốt; 422 khi mở khoá thiếu lý do, sửa tay thiếu lý do, file sai định dạng Wise Eye (kèm thông điệp tiếng Việt).
- [x] Numbers — ~25 nhân viên × 31 ngày/kỳ hiện nay; thiết kế cho 500 NV × 31 ngày tính lại < 5 s.
- [x] State — Kỳ công: `DRAFT` (đang lập) → `CLOSED` (đã chốt, công bố) → mở khoá có lý do → `DRAFT`. Ngày công: tự tính | sửa tay (ghi đè, giữ khi tính lại).
- [x] Integrations — attendance đọc đơn đã duyệt qua hàm mới `WorkflowFacade.approvedRequests(...)`; trừ phép qua hàm mới `LeaveFacade.deduct(...)`; cài `PeriodLockPort` thật.
- [x] Scope — xem "Out of scope".

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Quy tắc linh động: menu sửa câu truy vấn hay màn "Quy tắc tính công" có tham số + tính thử? | Màn tham số + tính thử (đồng ý đề xuất). | Tùng Nguyễn, 2026-12-15 |
| Q2 | Luồng có bước đệm? | Có: nhập → bảng tạm → HR duyệt → bảng chính thức, mọi NV xem được. | Tùng Nguyễn, 2026-12-15 |
| Q3 | Quản lý trực tiếp có duyệt bảng công nhóm? | Không, HR làm; quản lý vẫn chấm công như nhân viên. | Tùng Nguyễn, 2026-12-15 |
| Q4 | Hạn mức giải trình? | Mỗi công ty đặt số lần/tháng (vd 3 lần đi muộn/về sớm). Vượt → hệ thống gắn nhãn "Vượt hạn mức" lên đơn, **không chặn**; người duyệt (HR, giám đốc) quyết; ngày công lấy theo **trạng thái duyệt cuối cùng**. | Tùng Nguyễn, 2026-12-15 |
| Q5 | File máy chấm công? | Là bảng đã tổng hợp của Wise Eye On 39; làm mẫu nhập riêng đọc đủ, đúng file đó; trên màn nhập chọn được mẫu "Wise Eye On 39". | Tùng Nguyễn, 2026-12-15 |
| Q6 | Vào làm/nghỉ việc giữa tháng? | ASSUMPTION: ngày ngoài thời gian làm việc không tính công và **không tính vắng** (ký hiệu "—"); công chuẩn cá nhân tính theo số ngày trong thời gian làm việc. | Đề xuất, chờ xác nhận |
| Q7 | Kỳ công? | ASSUMPTION: từ ngày 1 đến ngày cuối tháng (file máy cũng theo tháng). | Đề xuất, chờ xác nhận |
| Q8 | Đi làm ngày lễ/nghỉ tuần? | ASSUMPTION: chỉ tính làm thêm giờ khi có đơn `OVERTIME` duyệt; hệ số mặc định 150% ngày thường, 200% nghỉ tuần, 300% lễ (Điều 98 BLLĐ 2019), sửa được trong quy tắc; không làm nghỉ bù trong task này. | Đề xuất, chờ xác nhận |
| Q9 | Hạn giải trình? | ASSUMPTION: tham số "số ngày được giải trình sau khi công bố bảng tạm", mặc định 3 ngày; hết hạn ngày thiếu dữ liệu giữ `KR/KV` (0 công) — HR vẫn sửa tay được đến khi chốt. | Đề xuất, chờ xác nhận |
| Q10 | Ngừng cộng phép khi nghỉ việc? | ASSUMPTION: phép năm cộng theo tháng tính đến tháng có ngày nghỉ việc; không làm job ghi sổ (tính tại chỗ đã có, job sẽ cộng trùng). | Đề xuất, chờ xác nhận |

## Acceptance criteria
- [ ] AC1 — When tôi lập bảng công tháng 3/2027 có 31 ngày, 8 ngày nghỉ tuần, không ngày lễ Then công chuẩn tháng là 23
- [ ] AC2 — When lập bảng công mà ngày 05/03 nhân viên X có giờ vào nhưng không có giờ ra và không có đơn giải trình Then ngày 05/03 của X là 0 công, ký hiệu `KR` và được đánh dấu "thiếu dữ liệu"
- [ ] AC3 — When tôi mở khoá bảng công tháng 3 đã chốt mà không nhập lý do Then hệ thống không cho mở khoá (negative)
- [ ] AC4 — When nhân viên chấm công bổ sung hoặc gửi đơn cho ngày 05/03 thuộc bảng công tháng 3 đã chốt Then hệ thống từ chối (negative)
- [ ] AC5 — When tôi tải file quỹ phép đầu kỳ hợp lệ 200 dòng cho 200 nhân viên đã có hồ sơ Then 200 quỹ phép được ghi với điều chỉnh "Số dư đầu kỳ"
- [ ] AC6 — When tôi tải file hợp đồng có 1 dòng mã nhân viên không tồn tại Then không dòng nào được ghi và tôi nhận file lỗi chỉ đúng dòng đó (negative)
- [ ] AC7 — When tôi nhập file `T11.26.xlsx` bằng mẫu "Wise Eye On 39" Then mỗi giờ `HH:mm` ở dòng Vào/Ra thành một lượt chấm đúng ngày 11/2026 của nhân viên có mã chấm công tương ứng, `Off`/`V`/ô rỗng không tạo lượt chấm, dòng phòng ban và chú thích bị bỏ qua
- [ ] AC8 — When tôi nhập một file Wise Eye tháng 31 ngày (`T10.26.xlsx`) Then đọc đủ 31 ngày và số liệu máy (ngày công, vào trễ lần/phút, ra sớm lần/phút) được lưu để đối chiếu
- [ ] AC9 — When tôi nhập lại cùng file lần hai Then không lượt chấm nào bị ghi trùng và lịch sử nhập ghi đúng số dòng trùng
- [ ] AC10 — When file Wise Eye có mã chấm công không gắn nhân viên nào Then dòng đó được báo lỗi kèm mã, các nhân viên khác vẫn được nhập
- [ ] AC11 — When quy tắc có ngưỡng muộn `[10]`, ca 08:30–17:30, miễn 0 phút và nhân viên vào 08:35, 08:45, 08:39 trong ba ngày Then tổng hợp tháng: muộn < 10 phút 2 lần, muộn ≥ 10 phút 1 lần, tổng phút muộn 29
- [ ] AC12 — When ca kết thúc 17:30, nhân viên ra 17:10 một ngày và 18:00 ngày khác Then tổng phút về sớm 20 và tổng phút về muộn 30
- [ ] AC13 — When nhân viên chỉ có một lượt chấm 17:42 trong ca 08:30–17:30 Then lượt đó được coi là giờ ra, ngày ký hiệu `KV` (thiếu giờ vào), 0 công, "thiếu dữ liệu"
- [ ] AC14 — When ngày đó nhân viên có đơn Công tác (hoặc Nghỉ phép năm, Nghỉ chế độ "Ốm đau") đã duyệt và không có lượt chấm Then ngày ký hiệu `CT` (hoặc `P`, `Ô`), không tính vắng
- [ ] AC15 — When đơn giải trình cho ngày `KR` được duyệt (dù đơn mang nhãn "Vượt hạn mức") Then sau khi tính lại ngày đó đủ công; When đơn bị từ chối Then ngày giữ `KR`
- [ ] AC16 — When công ty đặt hạn mức 3 đơn "Đi muộn/về sớm"/tháng và nhân viên gửi đơn thứ 4 trong tháng Then đơn vẫn được tạo, mang nhãn "Vượt hạn mức (4/3)" mà người duyệt thấy trong danh sách và chi tiết đơn
- [ ] AC17 — When HR sửa tay ngày công mà không nhập lý do Then bị từ chối (negative); When có lý do Then giá trị sửa tay được giữ sau khi tính lại và ghi nhật ký
- [ ] AC18 — When HR tích "Áp dụng phép" cho một ngày `V` rồi chốt bảng công Then ngày thành `P`, quỹ phép năm của nhân viên giảm 1 ngày; When quỹ không đủ Then không cho tích (negative)
- [ ] AC19 — When nhân viên xem bảng công tháng đã chốt Then chỉ thấy dòng của mình, kèm bảng chú thích ký hiệu; When xem kỳ chưa chốt Then thấy bản tạm có nhãn "Tạm tính"
- [ ] AC20 — When nhân viên vào làm ngày 16/11 Then các ngày 01–15/11 hiện "—", không tính vắng, công chuẩn cá nhân chỉ tính từ 16/11
- [ ] AC21 — When HR bấm "Tính thử" với quy tắc ngưỡng muộn mới Then thấy kết quả tháng chọn theo quy tắc mới mà bảng tạm không đổi
- [ ] AC22 — When tôi xuất Excel bảng công Then file có ô ký hiệu từng ngày, cột tổng hợp và phần chú thích ký hiệu ở cuối

## Out of scope
- Tiền phạt đi muộn, hệ số lương theo công (thuộc lương M2 — bảng công chỉ cung cấp số lần/phút/giờ).
- Nghỉ bù cho ngày làm thêm; ca qua đêm phức tạp hơn quy tắc BR-14 đã có.
- Kết nối trực tiếp máy chấm công (SDK/ADMS); các mẫu file máy khác ngoài Wise Eye On 39 và mẫu khai báo cột sẵn có.
- Thông báo đẩy khi công bố/chốt (đi qua TASK-030 thông báo nội bộ).
- Job ghi sổ cộng phép hàng tháng (Q10).

## 3. Solution
### Approach
**A. Nhập file Wise Eye On 39** (attendance)
1. `att_import_mapping` thêm `format varchar(20) not null default 'COLUMNS'` (`COLUMNS` | `WISE_EYE_ON39`); các cột khai báo chỉ bắt buộc khi `COLUMNS`.
   Mỗi công ty tự có sẵn mẫu "Wise Eye On 39" (migration + `AttendanceDevSeed`). Màn "Mẫu khai báo cột" đổi tên "Mẫu file máy chấm công", form có ô **Loại mẫu**.
2. `WiseEyeMatrixParser`: tìm dòng "Từ ngày … đến ngày …" lấy kỳ; tìm dòng tiêu đề có `Mã nhân viên`; cột ngày = các ô số 1..31 liên tiếp; cột tổng tìm theo nhãn
   (`Ngày công`, `Vào trễ`, `Ra sớm`, `Tăng ca`, `Vắng KP`, `Ngày nghỉ`) + dòng phụ (`NT`, `Lần`, `Phút`, `TC1`…). Dòng có `Vào` ở cột D + dòng kế `Ra` = một nhân viên.
   Ô `HH:mm` → `ParsedRow` (mã, ngày-giờ); `Off`/`V`/rỗng bỏ. Trả về thêm số liệu máy theo nhân viên.
3. Bảng mới `att_machine_summary` (batch, employee, month, `data jsonb`) lưu số liệu máy để hiện cột "Máy tính" đối chiếu trên bảng tạm.
   Các bước khớp nhân viên/chèn lô/đếm trùng giữ nguyên trong `AttendanceImportService`.

**B. Quy tắc tính công** (attendance) — bảng `att_rule` (một bản/công ty, `version`), sửa ở màn "Quy tắc tính công":
`late_buckets int[]` (mặc định `{10}`), `rounding_minutes`, `half_day_cutoff time` (vào sau mốc → nửa công chiều; ra trước mốc → nửa công sáng; mặc định 12:00),
`min_hours_full`, `min_hours_half`, `count_late_stay_from_minutes` (về muộn tính từ N phút sau giờ kết thúc), `ot_rate_weekday/weekend/holiday`,
`explain_window_days`, `symbols jsonb` (ký hiệu + nhãn, có mặc định). Miễn muộn/sớm lấy từ ca (`att_shift`) như hiện có.
Hạn mức đơn nằm ở **workflow** (mục D) vì là thuộc tính loại đơn.

**C. Bộ tính công** `DayEvaluator` (hàm thuần, không đọc DB, test đơn vị) + `TimesheetService`:
- Đầu vào mỗi ngày: ca hiệu lực (`ShiftScheduleResolver`), ngày lễ/nghỉ tuần, các lượt chấm trong ngày công (`resolvePunchWorkDate`), đơn đã duyệt phủ ngày đó, khoảng làm việc của NV (ngày vào/nghỉ việc), quy tắc.
- Một lượt chấm: trước mốc giữa ca → vào (`KR`), sau → ra (`KV`). Hai lượt trở lên: đầu = vào, cuối = ra.
- Ưu tiên ký hiệu: ngoài thời gian làm việc `—` > lễ `L` > nghỉ tuần `NT` (có chấm + đơn OT → `TC`) > đơn cả ngày (`P`, `KL`, `Ô`, `TS`, `HH`, `CT`) > tính từ giờ chấm
  (`X`, `X/2`, ghép `M`/`S`) > không chấm `V`. Đơn nửa ngày ghép (`P/2` + `X/2`). Đơn giải trình/đi muộn-về sớm đã duyệt xoá `KR/KV/M/S` của ngày đó.
- Kết quả ngày: `work_units numeric(3,2)`, `symbol`, `late_min`, `early_min`, `late_stay_min`, `ot_hours`, `missing_data bool`, `late_bucket int`.
- Tổng tháng: công thực tế, công chuẩn (cá nhân), phép, chế độ, công tác, vắng KP, số lần muộn theo từng mức, tổng phút muộn/sớm/về muộn, giờ OT theo hệ số, số lần thiếu dữ liệu.

**D. Hạn mức đơn + nhãn "Vượt hạn mức"** (workflow): `wf_request_type.monthly_quota int null`; `wf_request.quota_seq int`, `quota_limit int` ghi lúc gửi
(đếm đơn cùng loại của NV trong tháng của `from_date`, không tính đơn huỷ/từ chối). Không chặn. Danh sách/chi tiết đơn hiện tag đỏ "Vượt hạn mức (4/3)".
Màn cấu hình loại đơn có ô "Hạn mức/tháng". Bảng công chỉ đọc trạng thái cuối cùng (APPROVED).

**E. Bảng tạm → chính thức** (attendance): `att_timesheet` (company, month, status `DRAFT|CLOSED`, computed_at, closed_at/by, reopen_reason, rule_version)
+ `att_timesheet_day` (timesheet, employee, date, các cột kết quả C, `manual bool`, `manual_reason`, `apply_leave bool`) + `att_timesheet_total` (tổng tháng/NV).
- "Tính lại" xoá + ghi lại các dòng không `manual` trong một giao dịch (khoá dòng `att_timesheet` `for update`). Từ chối khi `CLOSED` (409).
- Sửa tay ngày: bắt buộc lý do, ghi `AuditFacade`. Tích "Áp dụng phép" chỉ cho ngày `V`/`KR`/`KV`; kiểm quỹ còn đủ qua `LeaveFacade.remaining`.
- Chốt: tính lại lần cuối → với mỗi ngày `apply_leave` gọi `LeaveFacade.deduct(employee, date, 1|0.5, "Áp dụng phép bảng công 11/2026")` → `CLOSED`, sự kiện `TimesheetClosed`.
  Mở khoá: bắt buộc lý do; hoàn lại các ngày phép đã trừ khi chốt (điều chỉnh ngược, có lý do).
- `PeriodLockPort` thật: kỳ `CLOSED` → khoá chấm công web, nhập file và gửi đơn có ngày trong kỳ (AC4).
- Nhân viên: `GET /me/timesheets/{month}` chỉ dòng của mình (nhãn "Tạm tính" khi DRAFT).

**F. Giao diện** (frontend/features/attendance): menu "Chấm công & phép" thêm **Bảng công** (lưới NV × ngày, ô màu theo ký hiệu, lọc "chỉ ngày thiếu dữ liệu",
cột "Máy tính" đối chiếu, nút Tính lại/Chốt/Mở khoá/Xuất Excel, chú thích ký hiệu dưới lưới, ô sửa ngày có lý do + tích áp dụng phép),
**Quy tắc tính công** (form + Tính thử), **Bảng công của tôi** (trang Cá nhân). Màn nhập file: chọn mẫu Wise Eye On 39.

**G. Dữ liệu đầu kỳ** (US-53, AC5–AC6): nhập file quỹ phép (`lv_adjustment` lý do "Số dư đầu kỳ") và file hợp đồng (`emp_contract`), kiểu "tất cả hoặc không", trả file lỗi theo dòng —
dùng lại khung nhập Excel của employee (`emp_opening_import`/import jobs có sẵn).

**H. Phép khi nghỉ việc** (leave): `LeaveCalculator` dừng cộng theo tháng ở tháng có ngày nghỉ việc (đọc `EmployeeSummary`), theo Q10.

API: thêm vào `docs/api/openapi.yaml` trước khi code (kit-api), `kit-run apigen`.

### Alternatives considered
- **Menu sửa câu truy vấn SQL** (ý ban đầu): bỏ — vượt RLS tách công ty, một câu sai làm treo DB, không kiểm thử/không truy vết được tháng trước tính theo quy tắc nào. Tham số + tính thử đạt cùng độ linh động trong phạm vi nghiệp vụ đã liệt kê.
- **Dùng thẳng số liệu máy Wise Eye** (ngày công, vào trễ…) làm số chính thức: bỏ — máy không biết đơn phép/công tác/giải trình và quy tắc công ty; chỉ lưu để đối chiếu.
- **Chặn đơn khi vượt hạn mức**: bỏ theo Q4 — người duyệt quyết, nhãn chỉ để cảnh báo.
- **Job cộng phép hàng tháng ghi sổ**: bỏ — `LeaveCalculator` đã tính tại chỗ, job sẽ cộng trùng (Q10).

### Touches
- Migration mới: `att_import_mapping.format`, `att_machine_summary`, `att_rule`, `att_timesheet`, `att_timesheet_day`, `att_timesheet_total` (RLS như các bảng `att_*`);
  `wf_request_type.monthly_quota`, `wf_request.quota_seq/quota_limit`.
- `attendance`: parser mới, `AttendanceImportService`/`AttendanceImportMappingService`, `TimesheetService`, `DayEvaluator`, `RuleService`, `TimesheetController`, `PeriodLockPort` impl, `AttendanceDevSeed`.
- `workflow`: `WorkflowFacade.approvedRequests(companyId, from, to)` (đọc `wf_request` + giá trị hệ thống), tính quota khi gửi đơn, DTO đơn thêm quota. Ai phụ thuộc: frontend workflow, `advance` (không đổi hành vi).
- `leave`: `LeaveFacade.deduct/refund`, `LeaveCalculator` (nghỉ việc).
- `employee`: nhập đầu kỳ hợp đồng (G).
- `docs/api/openapi.yaml`, `openspec/specs/attendance` (+ workflow), `docs/ba/stories/US-22`, `docs/GLOSSARY.md` (Bảng công tạm, Ký hiệu công, Hạn mức giải trình).
- Frontend: `features/attendance` (Bảng công, Quy tắc, Bảng công của tôi, chọn mẫu), `features/workflow` (tag vượt hạn mức, ô hạn mức), menu.

### Risks
- Quy tắc nửa công / một lượt chấm suy sai → HR thấy cột "Máy tính" lệch; mọi ô sửa tay được và có lý do. Test đơn vị dựng từ dữ liệu thật của 5 file.
- Wise Eye đổi bố cục ở bản khác → parser tìm theo nhãn, báo lỗi "không đúng mẫu Wise Eye On 39" thay vì nhập sai.
- Trừ phép hai lần (đơn phép đã trừ khi duyệt + tích áp dụng phép): chỉ cho tích trên ngày không có đơn phép; test riêng.
- Đổi `WorkflowFacade` khi TASK-030 cũng sửa workflow → chỉ thêm hàm mới; rebase trước finish.
- Rollback: các migration chỉ thêm cột/bảng; `kit-task rollback` về `kit/TASK-036/base`.

### Slices
1. Parser Wise Eye + `format` mẫu + `att_machine_summary` + chọn mẫu trên UI (AC7–AC10).
2. `att_rule` + `DayEvaluator` thuần (AC2, AC11–AC14, AC20) — test đơn vị từ dữ liệu thật.
3. Workflow: `approvedRequests` + hạn mức/nhãn vượt (AC15, AC16).
4. `att_timesheet*` + Tính lại/sửa tay/tính thử + API (AC1, AC17, AC21).
5. Chốt/mở khoá + `PeriodLockPort` + áp dụng phép qua `LeaveFacade` + phép khi nghỉ việc (AC3, AC4, AC18).
6. UI Bảng công + Quy tắc + Bảng công của tôi + chú thích ký hiệu + xuất Excel (AC19, AC22).
7. Nhập đầu kỳ quỹ phép + hợp đồng (AC5, AC6).

## 4. Test plan
`docs/qa/TASK-036.md`

## 5. Implementation steps
1. (theo §3 Slices, mỗi slice xanh `kit-run check` + `kit-task checkpoint`)

## 7. Result

## Risks / rollback notes

## Progress log
- 2026-12-15 16:27 — checkpoint cp-1: plan: TASK-036 §1–§3, 22 ACs, test plan
- 2026-12-15 16:24 — started in worktree ../HRM-TASK-036 on feature/TASK-036-lap-chot-va-mo-khoa-bang-cong-thang-nhap (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
