---
id: TASK-036
title: Lập, chốt và mở khoá bảng công tháng + Nhập dữ liệu đầu kỳ: hợp đồng và quỹ phép
status: done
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
plan_approved: Tùng Nguyễn 2026-12-15 16:52
started: 2026-12-15
done: 2026-12-16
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
| Q6 | Vào làm/nghỉ việc giữa tháng? | CONFIRMED: ngày ngoài thời gian làm việc không tính công và **không tính vắng** (ký hiệu "—"); công chuẩn cá nhân tính theo số ngày trong thời gian làm việc. | Tùng Nguyễn, 2026-12-15 |
| Q7 | Kỳ công? | CONFIRMED: từ ngày 1 đến ngày cuối tháng (file máy cũng theo tháng). | Tùng Nguyễn, 2026-12-15 |
| Q8 | Đi làm ngày lễ/nghỉ tuần? | CONFIRMED: chỉ tính làm thêm giờ khi có đơn `OVERTIME` duyệt; hệ số mặc định 150% ngày thường, 200% nghỉ tuần, 300% lễ (Điều 98 BLLĐ 2019), sửa được trong quy tắc; không làm nghỉ bù trong task này. | Tùng Nguyễn, 2026-12-15 |
| Q9 | Hạn giải trình? | CONFIRMED: tham số "số ngày được giải trình sau khi công bố bảng tạm", mặc định 3 ngày; hết hạn ngày thiếu dữ liệu giữ `KR/KV` (0 công) — HR vẫn sửa tay được đến khi chốt. | Tùng Nguyễn, 2026-12-15 |
| Q11 | Công tính theo ngày hay theo giờ? | Theo ngày **và theo buổi**: mỗi ngày làm việc của ca có buổi Sáng/Chiều (mỗi buổi 0,5 công); đơn nghỉ chọn được buổi sáng/chiều; thứ 7 hành chính chỉ có buổi Sáng. | Tùng Nguyễn, 2026-12-15 |
| Q12 | Kho Vận có ca đêm? | Hiện không. Có ca đêm thì khai là một ca (BR-14 ca qua đêm đã có). | Tùng Nguyễn, 2026-12-15 |
| Q13 | Quản lý trực tiếp xem bảng công nhóm? | Không, trừ khi vai trò được cấp quyền "Chấm công – Xem" + phạm vi đơn vị (dùng `CallerAccess.reaches` sẵn có). | Tùng Nguyễn, 2026-12-15 |
| Q14 | Ngày nghỉ tuần khác nhau giữa đơn vị (Kho Vận làm CN)? | CONFIRMED: ngày nghỉ tuần lấy theo lịch của ca được gán (thứ không có buổi = nghỉ tuần); `weeklyDaysOff` công ty chỉ còn là mặc định khi NV chưa gán ca. | Tùng Nguyễn, 2026-12-15 |
| Q15 | Đi muộn quá nhiều? | CONFIRMED: tham số "muộn/sớm quá N phút thì mất buổi đó" (mặc định tắt). | Tùng Nguyễn, 2026-12-15 |
| Q16 | Chế độ lao động nữ? | CONFIRMED: "giảm giờ" theo NV có từ–đến ngày: nuôi con < 12 tháng 60 phút/ngày (Đ.137 BLLĐ), hành kinh 30 phút/ngày tối đa 3 ngày/tháng (NĐ 145) — trừ vào phút muộn/sớm. | Tùng Nguyễn, 2026-12-15 |
| Q17 | Loại nghỉ chế độ? | CONFIRMED: `kind` của Nghỉ chế độ thành: Ốm đau, Con ốm, Thai sản, Khám thai, Dưỡng sức (BHXH); Kết hôn, Con kết hôn, Tang (có lương) — ký hiệu riêng. | Tùng Nguyễn, 2026-12-15 |
| Q18 | 8 trường hợp vận hành (chốt khi còn đơn chờ, chấm trong ngày nghỉ, thu hồi đơn đã duyệt, OT = min(đơn, thực tế), chấm ngày lễ không đơn, công chuẩn cố định/theo lịch, tổng công hưởng lương, đổi ca giữa tháng) | CONFIRMED: thêm theo cách xử lý đề xuất (AC34–AC41). | Tùng Nguyễn, 2026-12-15 |
| Q10 | Ngừng cộng phép khi nghỉ việc? | CONFIRMED: phép năm cộng theo tháng tính đến tháng có ngày nghỉ việc; không làm job ghi sổ (tính tại chỗ đã có, job sẽ cộng trùng). | Tùng Nguyễn, 2026-12-15 |

## Acceptance criteria
- [x] AC1 — When tôi lập bảng công tháng 3/2027 có 31 ngày, 8 ngày nghỉ tuần, không ngày lễ Then công chuẩn tháng là 23
- [x] AC2 — When lập bảng công mà ngày 05/03 nhân viên X có giờ vào nhưng không có giờ ra và không có đơn giải trình Then ngày 05/03 của X là 0 công, ký hiệu `KR` và được đánh dấu "thiếu dữ liệu"
- [x] AC3 — When tôi mở khoá bảng công tháng 3 đã chốt mà không nhập lý do Then hệ thống không cho mở khoá (negative)
- [x] AC4 — When nhân viên chấm công bổ sung hoặc gửi đơn cho ngày 05/03 thuộc bảng công tháng 3 đã chốt Then hệ thống từ chối (negative)
- [x] AC5 — When tôi tải file quỹ phép đầu kỳ hợp lệ 200 dòng cho 200 nhân viên đã có hồ sơ Then 200 quỹ phép được ghi với điều chỉnh "Số dư đầu kỳ"
- [x] AC6 — When tôi tải file hợp đồng có 1 dòng mã nhân viên không tồn tại Then không dòng nào được ghi và tôi nhận file lỗi chỉ đúng dòng đó (negative)
- [x] AC7 — When tôi nhập file `T11.26.xlsx` bằng mẫu "Wise Eye On 39" Then mỗi giờ `HH:mm` ở dòng Vào/Ra thành một lượt chấm đúng ngày 11/2026 của nhân viên có mã chấm công tương ứng, `Off`/`V`/ô rỗng không tạo lượt chấm, dòng phòng ban và chú thích bị bỏ qua
- [x] AC8 — When tôi nhập một file Wise Eye tháng 31 ngày (`T10.26.xlsx`) Then đọc đủ 31 ngày và số liệu máy (ngày công, vào trễ lần/phút, ra sớm lần/phút) được lưu để đối chiếu
- [x] AC9 — When tôi nhập lại cùng file lần hai Then không lượt chấm nào bị ghi trùng và lịch sử nhập ghi đúng số dòng trùng
- [x] AC10 — When file Wise Eye có mã chấm công không gắn nhân viên nào Then dòng đó được báo lỗi kèm mã, các nhân viên khác vẫn được nhập
- [x] AC11 — When quy tắc có ngưỡng muộn `[10]`, ca 08:30–17:30, miễn 0 phút và nhân viên vào 08:35, 08:45, 08:39 trong ba ngày Then tổng hợp tháng: muộn < 10 phút 2 lần, muộn ≥ 10 phút 1 lần, tổng phút muộn 29
- [x] AC12 — When ca kết thúc 17:30, nhân viên ra 17:10 một ngày và 18:00 ngày khác Then tổng phút về sớm 20 và tổng phút về muộn 30
- [x] AC13 — When nhân viên chỉ có một lượt chấm 17:42 trong ca 08:30–17:30 Then lượt đó được coi là giờ ra, ngày ký hiệu `KV` (thiếu giờ vào), 0 công, "thiếu dữ liệu"
- [x] AC14 — When ngày đó nhân viên có đơn Công tác (hoặc Nghỉ phép năm, Nghỉ chế độ "Ốm đau") đã duyệt và không có lượt chấm Then ngày ký hiệu `CT` (hoặc `P`, `Ô`), không tính vắng
- [x] AC15 — When đơn giải trình cho ngày `KR` được duyệt (dù đơn mang nhãn "Vượt hạn mức") Then sau khi tính lại ngày đó đủ công; When đơn bị từ chối Then ngày giữ `KR`
- [x] AC16 — When công ty đặt hạn mức 3 đơn "Đi muộn/về sớm"/tháng và nhân viên gửi đơn thứ 4 trong tháng Then đơn vẫn được tạo, mang nhãn "Vượt hạn mức (4/3)" mà người duyệt thấy trong danh sách và chi tiết đơn
- [x] AC17 — When HR sửa tay ngày công mà không nhập lý do Then bị từ chối (negative); When có lý do Then giá trị sửa tay được giữ sau khi tính lại và ghi nhật ký
- [x] AC18 — When HR tích "Áp dụng phép" cho một ngày `V` rồi chốt bảng công Then ngày thành `P`, quỹ phép năm của nhân viên giảm 1 ngày; When quỹ không đủ Then không cho tích (negative)
- [x] AC19 — When nhân viên xem bảng công tháng đã chốt Then chỉ thấy dòng của mình, kèm bảng chú thích ký hiệu; When xem kỳ chưa chốt Then thấy bản tạm có nhãn "Tạm tính"
- [x] AC20 — When nhân viên vào làm ngày 16/11 Then các ngày 01–15/11 hiện "—", không tính vắng, công chuẩn cá nhân chỉ tính từ 16/11
- [x] AC21 — When HR bấm "Tính thử" với quy tắc ngưỡng muộn mới Then thấy kết quả tháng chọn theo quy tắc mới mà bảng tạm không đổi
- [x] AC22 — When tôi xuất Excel bảng công Then file có ô ký hiệu từng ngày, cột tổng hợp và phần chú thích ký hiệu ở cuối
- [x] AC23 — When ca Hành chính có T2–T6 Sáng 08:30–12:00 + Chiều 13:30–17:30, T7 chỉ Sáng 08:30–12:00 và nhân viên thứ 7 chấm 08:28–12:05 Then thứ 7 đó là `X` 0,5 công, không về sớm; công chuẩn tháng tính T7 = 0,5
- [x] AC24 — When nhân viên có đơn phép năm buổi Sáng đã duyệt và chấm 13:25–17:35 cùng ngày Then ngày đó ký hiệu `P/X`, 0,5 công làm + 0,5 phép, không đi muộn
- [x] AC25 — When đơn nghỉ từ Chiều 10/11 đến Sáng 12/11 Then số ngày nghỉ là 2 (10/11 Chiều, 11/11 cả ngày, 12/11 Sáng)
- [x] AC26 — When ca Kho Vận có đủ 7 thứ và nhân viên chấm Chủ nhật Then Chủ nhật là ngày công thường (`X`), không phải nghỉ tuần hay làm thêm
- [x] AC27 — When quy tắc "muộn quá 120 phút mất buổi" bật và nhân viên vào 10:40 ca 08:30 Then buổi Sáng 0 công, buổi Chiều `X/2`, không cộng 130 phút muộn
- [x] AC28 — When nhập file Wise Eye có mã `00999` chưa gắn ai và tôi ghép `00999` với nhân viên Y trên màn kết quả Then mã chấm công của Y được lưu và nhập lại file thì các lượt của `00999` vào Y
- [x] AC29 — When nhân viên nữ có "giảm giờ nuôi con 60 phút" hiệu lực và vào 09:20 ca 08:30 Then phút muộn ghi nhận là 0 (vào 09:31 → 1)
- [x] AC30 — When một vai trò không có quyền "Chấm công – Xem" mở bảng công Then 403; When có quyền với phạm vi đơn vị Kho Vận Then chỉ thấy nhân viên Kho Vận
- [x] AC31 — When ngày lễ 02/09 rơi vào Chủ nhật và HR khai 03/09 là "nghỉ bù lễ" Then 03/09 ký hiệu `L`, có lương, không tính vắng
- [x] AC32 — When chốt kỳ, mở khoá rồi chốt lại Then có 2 phiên bản bảng công lưu lại (ai, khi nào, lý do mở khoá) và xem được phiên bản cũ
- [x] AC33 — When nhân viên nghỉ không lương 14 ngày làm việc trở lên trong tháng Then dòng tổng tháng có cờ "Không đóng BHXH tháng này" và tháng đó không cộng phép năm
- [x] AC34 — When HR chốt kỳ còn đơn đang chờ duyệt có ngày trong kỳ Then hệ thống từ chối và liệt kê các đơn đó; When HR tích "vẫn chốt" kèm lý do Then cho chốt
- [x] AC35 — When ngày có đơn phép hoặc công tác đã duyệt mà nhân viên vẫn có lượt chấm Then giữ `P`/`CT` và gắn cờ "có chấm công trong ngày nghỉ"
- [x] AC36 — When HR thu hồi đơn phép năm đã duyệt kèm lý do ở kỳ chưa chốt Then đơn chuyển "Đã thu hồi", quỹ phép được hoàn và bảng tạm tính lại; When kỳ đã chốt hoặc thiếu lý do Then bị từ chối (negative)
- [x] AC37 — When đơn làm thêm duyệt 3 giờ mà nhân viên chấm ra 19:00 ca kết thúc 17:30 Then giờ làm thêm là 1,5; When không có đơn Then 0 giờ làm thêm và 90 phút về muộn chỉ để thống kê
- [x] AC38 — When ngày lễ hoặc nghỉ tuần có lượt chấm mà không có đơn làm thêm Then ký hiệu giữ `L`/`NT` và gắn cờ "có chấm công chưa có đơn"
- [x] AC39 — When quy tắc công chuẩn đặt "cố định 26" Then công chuẩn mọi tháng là 26; When đặt "theo lịch ca" Then theo AC1/AC23
- [x] AC40 — When tính tổng tháng Then có cột "Tổng công hưởng lương" = công làm + phép năm + lễ + nghỉ có lương (kết hôn, con kết hôn, tang) + công tác; nghỉ không lương và nghỉ hưởng BHXH ở cột riêng
- [x] AC41 — When nhân viên chuyển từ đơn vị ca 08:30 sang đơn vị ca 07:30 từ ngày 16 Then ngày 1–15 tính muộn theo 08:30, ngày 16 trở đi theo 07:30

## Out of scope
- Tiền phạt đi muộn, hệ số lương theo công (thuộc lương M2 — bảng công chỉ cung cấp số lần/phút/giờ).
- Nghỉ bù cho ngày làm thêm; ca qua đêm phức tạp hơn quy tắc BR-14 đã có.
- Kết nối trực tiếp máy chấm công (SDK/ADMS); các mẫu file máy khác ngoài Wise Eye On 39 và mẫu khai báo cột sẵn có.
- Thông báo đẩy khi công bố/chốt (đi qua TASK-030 thông báo nội bộ).
- Job ghi sổ cộng phép hàng tháng (Q10).
- Giờ làm đêm +30% (Q12: chưa có ca đêm); nhắc quên chấm hằng ngày (chờ TASK-030); ca xoay vòng/lịch trực.

## 3. Solution
### Approach
**A. Nhập file Wise Eye On 39** (attendance)
1. Mẫu "Wise Eye On 39" là **mẫu dựng sẵn** chọn ngay trên màn nhập (`POST …/attendance-imports?format=WISE_EYE_ON39`, không cần `mappingId`);
   `format=COLUMNS` (mặc định) vẫn dùng mẫu khai báo cột như cũ. Lô nhập ghi `format`, `period_from`, `period_to` (`att_import_batch`).
   Tab "Mẫu khai báo cột" đổi tên "Mẫu file máy chấm công".
   _Điều chỉnh khi làm (2026-12-15):_ bỏ ý thêm cột `format` vào `att_import_mapping` + seed một mẫu cho mỗi công ty — mẫu Wise Eye không có gì
   để khai báo, nên một lựa chọn dựng sẵn đơn giản hơn và không phải seed cho công ty mới.
2. `WiseEyeMatrixParser`: tìm dòng "Từ ngày … đến ngày …" lấy kỳ; tìm dòng tiêu đề có `Mã nhân viên`; cột ngày = các ô số 1..31 liên tiếp; cột tổng tìm theo nhãn
   (`Ngày công`, `Vào trễ`, `Ra sớm`, `Tăng ca`, `Vắng KP`, `Ngày nghỉ`) + dòng phụ (`NT`, `Lần`, `Phút`, `TC1`…). Dòng có `Vào` ở cột D + dòng kế `Ra` = một nhân viên.
   Ô `HH:mm` → `ParsedRow` (mã, ngày-giờ); `Off`/`V`/rỗng bỏ. Trả về thêm số liệu máy theo nhân viên.
3. Bảng mới `att_machine_total` (batch, employee, mã + tên trên máy, phòng ban, kỳ, `totals jsonb`, `position` = thứ tự trong file) lưu số liệu máy để hiện cột "Máy tính" đối chiếu trên bảng tạm.
   Các bước khớp nhân viên/chèn lô/đếm trùng giữ nguyên trong `AttendanceImportService`.

**A2. Ca theo buổi và theo thứ** (attendance) — bảng `att_shift_session` (shift_id, `iso_dow` 1..7, `session` `MORNING|AFTERNOON|FULL`, start, end, `units` 0,5|1).
Mỗi thứ có 0–2 buổi; thứ không có buổi = nghỉ tuần của ca đó (Q14). Ca đêm/ca liền = một buổi `FULL` 1 công. Màn ca làm: lưới 7 thứ × buổi.
Migration chuyển ca cũ: T2..T7 trừ `weeklyDaysOff` công ty, tách tại giữa giờ nghỉ (`break_minutes`). `ShiftSpec` thêm `sessions(dow)`; công chuẩn cá nhân = tổng `units` các buổi trong tháng trừ ngày lễ.
Đơn nghỉ (`leave()`, Nghỉ chế độ, Công tác): thêm trường hệ thống `from_session`/`to_session` (Sáng|Chiều, mặc định Sáng→Chiều); `days` tính theo buổi (AC25) — sửa `RequestPolicies`/trừ phép theo buổi.

**B. Quy tắc tính công** (attendance) — bảng `att_rule` (một bản/công ty, `version`), sửa ở màn "Quy tắc tính công":
`late_buckets int[]` (mặc định `{10}`), `rounding_minutes`, `half_day_cutoff time` (vào sau mốc → nửa công chiều; ra trước mốc → nửa công sáng; mặc định 12:00),
`min_hours_full`, `min_hours_half`, `count_late_stay_from_minutes` (về muộn tính từ N phút sau giờ kết thúc), `ot_rate_weekday/weekend/holiday`,
`explain_window_days`, `lose_session_after_minutes` (Q15, null = tắt), `standard_days_mode` (`SHIFT_CALENDAR`|`FIXED`) + `standard_days_fixed` (AC39), `symbols jsonb` (ký hiệu + nhãn, có mặc định). Miễn muộn/sớm lấy từ ca (`att_shift`) như hiện có.
Hạn mức đơn nằm ở **workflow** (mục D) vì là thuộc tính loại đơn.
_Điều chỉnh khi làm (2026-12-15, slice 2):_ bỏ `rounding_minutes`, `half_day_cutoff`, `min_hours_full/half` — từ khi có buổi (A2) ngày công tính theo
buổi: buổi được tính khi giờ vào–ra phủ lên buổi đó, nên không cần mốc nửa ngày hay số giờ tối thiểu; làm tròn phút chưa có yêu cầu cụ thể.
`ASSUMPTION:` một lượt chấm duy nhất: trước điểm giữa các buổi còn phải làm → giờ vào (`KR`), sau → giờ ra (`KV`); giảm giờ lao động nữ trừ vào phút muộn trước,
phần còn lại trừ vào phút về sớm; ngưỡng "mất buổi" so với phút muộn/sớm **sau** khi trừ miễn và giảm giờ.
Đối chiếu với 5 file thật (ca 08:30–17:30, T7 sáng): số lần/phút muộn và về sớm khớp đúng số máy với phần lớn nhân viên văn phòng;
nhân viên lệch là người theo ca giờ khác (chưa có trong file) — ngày công máy tính theo giờ (19,1) còn hệ thống theo buổi.

**C. Bộ tính công** `DayEvaluator` (hàm thuần, không đọc DB, test đơn vị) + `TimesheetService`:
- Đầu vào mỗi ngày: ca hiệu lực (`ShiftScheduleResolver`), ngày lễ/nghỉ tuần, các lượt chấm trong ngày công (`resolvePunchWorkDate`), đơn đã duyệt phủ ngày đó, khoảng làm việc của NV (ngày vào/nghỉ việc), quy tắc.
- Tính **theo buổi**: mỗi buổi có trạng thái riêng (làm / phép / chế độ / công tác / vắng / thiếu chấm); ngày = ghép 2 buổi (`X`, `X/2`, `P/X`, `P/2`…). Muộn đo ở đầu buổi đầu tiên có làm, sớm ở cuối buổi cuối có làm; giảm giờ lao động nữ (Q16, bảng `att_reduced_hours`) trừ trước khi tính.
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

**E3. Vận hành** — chốt kiểm `WorkflowFacade.pendingRequests(company, from, to)` (AC34); cờ `punch_on_leave`, `punch_without_ot` trên ngày (AC35, AC38);
OT = min(giờ đơn duyệt, phút ngoài ca thực tế) (AC37); cột `paid_units` (AC40). Workflow: trạng thái mới `REVOKED` + `WorkflowFacade`/API thu hồi cho HR,
phát `RequestDecided(REVOKED)` → leave hoàn phép, chặn bởi `PeriodLockPort` (AC36).

**E2. Phiên bản & dữ liệu cá nhân**: mỗi lần chốt lưu `att_timesheet_version` (ảnh chụp JSON các dòng tổng + ngày, ai/khi nào/lý do mở khoá trước đó) (AC32).
Giờ chấm và lý do nghỉ ghi vào sổ dữ liệu cá nhân `docs/security`; xem/xuất bảng công của người khác ghi `AuditFacade`.
Quyền: HR = "Chấm công – Sửa"; xem bảng công người khác = "Chấm công – Xem" lọc theo `CallerAccess.reaches` (Q13); nhân viên luôn xem được của mình.
Ngày lễ thêm loại "nghỉ bù lễ" (AC31). Dòng tổng có cờ `no_social_insurance` khi nghỉ không lương ≥ 14 ngày làm việc (AC33); `LeaveCalculator` bỏ tháng đó khỏi cộng phép.

**A3. Ghép mã máy** — kết quả nhập liệt kê mã lạ kèm tên trong file; HR chọn nhân viên → ghi `emp_employee.attendance_code` qua `EmployeeFacade` (hàm mới) rồi nhập lại phần đó (AC28).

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
- Chuyển ca cũ sang buổi làm sai giờ → migration có test với dữ liệu seed; màn ca làm hiển thị lại để HR kiểm.
- Đổi cách tính `days` của đơn nghỉ theo buổi có thể lệch đơn cũ → chỉ áp cho đơn mới; đơn cũ giữ `days` đã lưu.
- Wise Eye đổi bố cục ở bản khác → parser tìm theo nhãn, báo lỗi "không đúng mẫu Wise Eye On 39" thay vì nhập sai.
- Trừ phép hai lần (đơn phép đã trừ khi duyệt + tích áp dụng phép): chỉ cho tích trên ngày không có đơn phép; test riêng.
- Đổi `WorkflowFacade` khi TASK-030 cũng sửa workflow → chỉ thêm hàm mới; rebase trước finish.
- Rollback: các migration chỉ thêm cột/bảng; `kit-task rollback` về `kit/TASK-036/base`.

### Slices
0. Ca theo buổi/thứ + chuyển dữ liệu ca cũ + màn ca làm + buổi trong đơn nghỉ (AC23, AC25, AC26).
1. Parser Wise Eye + ghép mã máy (AC28) + `format` khi nhập + `att_machine_total` + chọn mẫu trên UI (AC7–AC10).
2. `att_rule` + `DayEvaluator` thuần (AC2, AC11–AC14, AC20, AC24, AC27, AC29) — test đơn vị từ dữ liệu thật.
3. Workflow: `approvedRequests` + hạn mức/nhãn vượt (AC15, AC16, AC36).
4. `att_timesheet*` + Tính lại/sửa tay/tính thử + API (AC1, AC17, AC21, AC30).
5. Chốt/mở khoá + `PeriodLockPort` + áp dụng phép qua `LeaveFacade` + phép khi nghỉ việc (AC3, AC4, AC18, AC31–AC35, AC37–AC41).
6. UI Bảng công + Quy tắc + Bảng công của tôi + chú thích ký hiệu + xuất Excel (AC19, AC22).
7. Nhập đầu kỳ quỹ phép + hợp đồng (AC5, AC6).

## 4. Test plan
`docs/qa/TASK-036.md`

## 5. Implementation steps
1. (theo §3 Slices, mỗi slice xanh `kit-run check` + `kit-task checkpoint`)

## 7. Result

**Slice 3 — ghi chú:**
- `ASSUMPTION:` thu hồi đơn đã duyệt cần quyền "Bảng công – Sửa" (`TIMESHEETS:UPDATE`, HR có, quản lý không) — không thêm quyền mới.
- `ASSUMPTION:` loại nghỉ cũ "Hiếu hỷ" (và loại không nhận ra) tính là nghỉ có lương `R`, khớp ký hiệu `R` của Wise Eye.
- Đơn "Đi muộn/về sớm" chỉ miễn phần muộn hoặc sớm tương ứng (giá trị "Đi muộn"/"Về sớm"; khác → cả hai); đơn giải trình miễn cả ngày.
- Hạn mức đếm theo tháng của ngày bắt đầu đơn, không tính đơn huỷ/từ chối/thu hồi; nhãn không chặn gửi hay duyệt.
- AC15 (tính lại sau quyết định) và AC36 (chặn kỳ đã chốt, bảng tạm tính lại) còn chờ slice 4/5 (`PeriodLockPort` thật) — logic tính và API thu hồi đã xong.

**Slice 4 — ghi chú:**
- _Điều chỉnh khi làm:_ không có bảng `att_timesheet_total` — tổng tháng cộng từ các ngày khi đọc, nên ngày sửa tay luôn khớp tổng; slice 5 chụp cả tổng vào phiên bản khi chốt.
- Sửa tay theo **mã từng buổi** (vd. Sáng `ANNUAL`, Chiều `WORK`) + phút muộn/sớm, không gõ ký hiệu tự do: công và ký hiệu tính lại theo quy tắc nên tổng tháng không lệch.
  Khi ca đổi số buổi sau khi sửa tay, mã đầu áp cho mọi buổi (giá trị sửa tay vẫn giữ). Nhật ký ghi tên trường, không ghi lý do (quy ước `audit_log`); lý do lưu trên ngày.
- Đơn được duyệt/thu hồi → tự tính lại các ngày của người gửi trong mọi bảng DRAFT của công ty (sau commit, `TimesheetRequestListener`) — AC15, phần "tính lại" của AC36.
- "Tính thử" cần thêm quyền "Chấm công – Sửa" (như lưu quy tắc); không áp các ngày sửa tay.
- Bảng `att_reduced_hours` + API (Q16): chỉ cho nhân viên nữ, không chồng cùng loại, hành kinh ≤ 3 ngày/tháng. Màn nhập ở slice 6.
- `ASSUMPTION:` nhân viên chưa được gán ca nào trong ngày → ngày đó hiện `NT` (không có buổi phải làm); HR cần gán ca trước khi tính.
- ~~`ASSUMPTION:` đơn vị của nhân viên lấy theo đơn vị hiện tại~~ → slice 5: lấy theo lịch sử nhiệm vụ chính (`emp_assignment` PRIMARY) từng ngày (AC41).

**Slice 5 — ghi chú:**
- Chốt (`POST …/close`): tính lại lần cuối → trừ quỹ phép các ngày "Áp dụng phép" → `CLOSED` → lưu phiên bản (`att_timesheet_version`, ảnh chụp cả bảng dạng JSON, xem lại theo phạm vi dữ liệu của người xem). Mở khoá (`POST …/reopen`) bắt buộc lý do (400), trả lại ngày phép đã trừ, ghi người/lúc/lý do vào phiên bản mới nhất.
- _Điều chỉnh khi làm:_ thêm cột `att_timesheet.versions` (đếm số lần chốt) để đánh số phiên bản, không đếm lại bảng phiên bản.
- Còn đơn chờ duyệt có ngày trong kỳ → 409 `ATT_TIMESHEET_PENDING_REQUESTS` kèm danh sách; `force` + lý do mới cho chốt; lý do lưu vào phiên bản (AC34).
- "Áp dụng phép" (AC18): các buổi không có công và không có đơn của ngày đó thành `P`; kiểm quỹ ngay khi tích (cộng mọi ngày đã tích trong tháng), trừ quỹ thật khi chốt. Ngày sửa tay không tích được; mã `ANNUAL` sửa tay **không** trừ quỹ (HR chịu trách nhiệm, như trước).
- Kỳ đã chốt (AC4): `TimesheetPeriodLock` (thay `OpenPeriodLock` của workflow) chặn gửi/thu hồi đơn; chấm web → 409 `ATT_TIMESHEET_CLOSED`; nhập file → dòng lỗi "Bảng công tháng … đã chốt", các dòng tháng khác vẫn nhập.
- Làm thêm (AC37): = min(giờ đơn duyệt, thời gian ở lại sau buổi cuối) — ngày không có buổi (nghỉ tuần/lễ) tính từ lượt vào đầu; không đơn → 0. Có đơn duyệt thì bỏ cờ "có chấm công chưa có đơn" (AC38). Tổng có thêm giờ làm thêm quy đổi theo hệ số ngày thường/nghỉ tuần/lễ.
- Lễ (AC31, AC40): `att_holiday.kind` HOLIDAY/COMPENSATORY; ngày lễ rơi vào ngày làm việc có `holiday_units` (có lương, không vắng). Tổng có `holidayUnits`, `unpaidUnits`, `insuranceUnits`; `paidUnits` = công + lễ + nghỉ có lương.
- AC33: ≥ 14 công nghỉ không lương → cờ `noSocialInsurance`; tháng đó không cộng phép năm **chỉ khi bảng công đã chốt** (`LeaveAccrualPausePort` của leave, attendance cài đặt bằng `TimesheetAccrualPause`). Q10: phép cộng đến hết tháng có ngày nghỉ việc (`EmployeeSummary.leavingOn`).

**Slice 6 — ghi chú:**
- Màn **Bảng công** (menu "Chấm công & phép", quyền "Bảng công – Xem"): chọn tháng (mặc định tháng trước), Tính lại / Chốt / Mở khoá (HR), Phiên bản, Xuất Excel, lọc "chỉ người thiếu dữ liệu"; lưới NV × ngày tô màu theo ký hiệu (màu lấy từ token giao diện), ✎ = sửa tay, • = áp dụng phép, viền vàng = cần xem; chú thích ký hiệu dưới lưới. Bấm ô → hộp ngày: thông tin, tích "Áp dụng phép", sửa tay cả ngày hoặc theo buổi kèm lý do, bỏ sửa tay.
- Chốt khi còn đơn chờ: hộp chốt liệt kê đơn (từ 409), tích "Vẫn chốt" bắt buộc lý do. Mở khoá bắt buộc lý do. Ngăn kéo Phiên bản xem lại bảng của từng lần chốt.
- Tab **Quy tắc tính công** (quyền "Chấm công – Xem", lưu cần "Chấm công – Sửa"): mốc muộn, về muộn, mất buổi, công chuẩn (theo lịch ca/cố định), hạn giải trình, hệ số làm thêm, ký hiệu riêng; "Tính thử" hiện kết quả tháng chọn với nhãn "Tính thử". Tab **Giảm giờ lao động nữ**.
- **Bảng công của tôi** (trang Cá nhân): `GET /attendance/my-timesheets/{month}` chỉ dòng của mình, bản DRAFT có nhãn và cảnh báo "Tạm tính" (AC19).
- **Xuất Excel** (AC22): `GET …/timesheets/{month}/export` (Apache POI có sẵn) — tiêu đề tháng + trạng thái, cột STT/Mã/Họ tên/Đơn vị, 1 cột/ngày kèm thứ, cột tổng (công chuẩn, công làm, lễ, phép năm, công tác, hưởng lương, không lương, BHXH, vắng, thiếu DL, lần muộn theo mốc, phút muộn/sớm/về muộn, giờ làm thêm, quy đổi, cờ BHXH), ngày không phải làm tô vàng, chú thích ký hiệu dưới bảng. Theo phạm vi dữ liệu người xuất; ghi `audit_log` VIEW_SENSITIVE.
- _Điều chỉnh khi làm:_ sửa tay nhận **một mã cho cả ngày** (áp cho mọi buổi) hoặc một mã/buổi — giao diện không biết ngày có mấy buổi; gửi 2 mã cho ngày một buổi vẫn 422.
- Ngày lễ: thêm chọn loại "Ngày lễ / Nghỉ bù lễ" ở màn Ca làm & lịch (AC31).
- AC36: thêm test thu hồi đơn → bảng tạm tự tính lại (P → V); kỳ đã chốt → 422 `WORKFLOW_PERIOD_LOCKED`.

**Slice 7 — ghi chú:**
- Hai file nhập đồng bộ, **tất cả hoặc không**: một dòng sai → 422 `COMMON_IMPORT_ROWS_INVALID` kèm `totalRows` và `errors` (dòng, cột, lý do), không ghi gì. Giao diện gửi lại `errors` cho `POST /import-error-reports` để tải "file lỗi" (Dòng/Cột/Lý do) — không lưu file tạm trên máy chủ. File sai mẫu/thiếu cột → 422 `COMMON_IMPORT_FILE_INVALID` (`missingColumns`). Giới hạn 10 MB, 5 000 dòng. Tiện ích dùng chung `shared/excel` (`ExcelImports` đọc theo tên cột, `ExcelSheets` mẫu + file lỗi).
- **Hợp đồng đầu kỳ** (AC6, quyền "Hồ sơ – Sửa", khung dưới màn Nhập hồ sơ): Mã NV, Số HĐ, Loại (Thử việc · Có thời hạn · Không thời hạn, nhận cả không dấu), Ngày bắt đầu, Ngày kết thúc, Ghi chú. Kiểm như thêm tay (BR-06): số HĐ không trùng trong công ty và trong file, ngày theo loại, không chồng với HĐ đã có hay dòng khác của cùng NV. NV ngoài phạm vi dữ liệu báo như mã không tồn tại. Ghi `audit_log` CREATE từng HĐ.
- **Quỹ phép đầu kỳ** (AC5, quyền "Chấm công – Sửa", khung trên màn Quỹ phép): Mã NV (đang làm việc), Năm, Số dư đầu kỳ (0–366, bước 0,5), Ghi chú (không lưu). Mỗi dòng tạo sổ phép năm đó + điều chỉnh lý do "Số dư đầu kỳ"; mỗi NV một lần/năm (nhập lại → từng dòng báo "đã có số dư đầu kỳ").
- `ASSUMPTION:` số dư đầu kỳ **cộng thêm** vào phép hệ thống tự tính theo chính sách (không thay thế) — HR nhập phần còn lại mang sang từ hệ thống cũ.
- `ASSUMPTION:` số dư 0 chỉ tạo sổ phép, không ghi điều chỉnh (`lv_adjustment.delta_days <> 0`).

## Risks / rollback notes

## Progress log
- 2026-12-16 09:40 — finished, PR to develop
- 2026-12-16 09:35 — checkpoint cp-19: docs: record review of final delta
- 2026-12-16 09:35 — Review: BLOCKER 0 · MAJOR 6 fixed · MINOR 7 (2 fixed, 5 → TASK-067) · NIT 2 (1 fixed, 1 → TASK-067) — by code-reviewer; delta after cp-15 (org test wait, MSW onUnhandledFrame option) reviewed, no findings [code cdd409a7e668]
- 2026-12-16 09:34 — checkpoint cp-18: test: use MSW onUnhandledFrame option so tsc passes
- 2026-12-16 09:27 — checkpoint cp-17: docs: record review of final delta
- 2026-12-16 09:27 — Review: BLOCKER 0 · MAJOR 6 fixed · MINOR 7 (2 fixed, 5 → TASK-067) · NIT 2 (1 fixed, 1 → TASK-067) — by code-reviewer; delta after cp-15 (org test first-load wait) reviewed, no findings [code 3a3ad58392c0]
- 2026-12-16 09:24 — checkpoint cp-16: test: lengthen first-load wait in org delete test; full testcov green
- 2026-12-16 09:14 — Review: BLOCKER 0 · MAJOR 6 fixed · MINOR 7 (2 fixed, 5 → TASK-067) · NIT 2 (1 fixed, 1 → TASK-067) — by code-reviewer [code 0027df63fae4]
- 2026-12-16 09:12 — checkpoint cp-15: review fixes: closed-month race, approval period lock, revoke scope, strict dates, exact leave refund, workbook inflate guard
- 2026-12-16 08:53 — checkpoint cp-14: stabilise request detail wait under coverage load
- 2026-12-15 22:12 — checkpoint cp-13: slice 7: opening leave balances and contracts import
- 2026-12-15 21:53 — checkpoint cp-12: slice 6: timesheet UI, rule form, my timesheet, legend, Excel export, reduced hours, holiday kind
- 2026-12-15 21:27 — checkpoint cp-11: slice 5: close/reopen with versions, apply leave, period lock, overtime, holidays, accrual pause
- 2026-12-15 20:47 — checkpoint cp-10: slice 4: draft timesheet recompute, hand-set days, preview, scope, reduced hours
- 2026-12-15 20:22 — checkpoint cp-9: slice 3: approved requests for timesheet, monthly quota tag, revoke with leave refund, statutory kinds
- 2026-12-15 17:37 — checkpoint cp-8: slice 2: att_rule + rule API, DayEvaluator by session, month totals
- 2026-12-15 17:25 — checkpoint cp-7: slice 1: Wise Eye On 39 import, machine totals, code links + UI
- 2026-12-15 17:10 — checkpoint cp-6: slice 0c: AC25 leave/trip by half day (WorkdayCalendarPort, session fields + migration)
- 2026-12-15 17:04 — checkpoint cp-5: slice 0b: fix lint (checkstyle/PMD) for shift sessions
- 2026-12-15 17:00 — checkpoint cp-4: slice 0b: att_shift_session + API sessions + weekly plan UI in shift dialog
- 2026-12-15 16:55 — checkpoint cp-3: slice 0a: ShiftSession, sessionsOn/unitsOn, standardUnits, session rules (unit tests green)
- 2026-12-15 16:52 — Plan approved by Tùng Nguyễn
- 2026-12-15 16:39 — checkpoint cp-2: plan: buổi sáng/chiều, ca theo thứ, quyền xem nhóm, 33 ACs
- 2026-12-15 16:27 — checkpoint cp-1: plan: TASK-036 §1–§3, 22 ACs, test plan
- 2026-12-15 16:24 — started in worktree ../HRM-TASK-036 on feature/TASK-036-lap-chot-va-mo-khoa-bang-cong-thang-nhap (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
