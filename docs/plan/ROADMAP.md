# Roadmap & plan
<!-- kit-plan (TASK-008, 2026-12-09). Task chi tiết nằm ở .agent/tasks/. Kế hoạch M2 lập lại khi M1 gần xong (cần đầu vào lương/ngân hàng). -->

## Milestones
| # | Milestone | Mục tiêu | Tiêu chí hoàn thành | Hạn |
|---|---|---|---|---|
| P0 | Walking skeleton | Backend + frontend + compose + CI + đăng nhập chạy xuyên suốt | TASK-009…TASK-012 + TASK-046 xong; đăng nhập e2e pass trên `kit-run up` | 31/12/2026 |
| M1 | Hồ sơ, phân quyền, đơn từ, chấm công, tài liệu số (G1, G2, G3, G6, G7, G9 danh bạ) | Must + Should của E1–E6, US-49…US-51, US-53 (phần hợp đồng/phép) | Mọi AC của TASK-013…TASK-045 có test pass; go-live trên VPS (TASK-044) | 28/02/2027 |
| M2 | Lương, tài sản, phòng họp, công văn, lịch, checklist, tổng quan (G4, G5, G8, G9) | Stories E7–E11, US-52, US-53 (phần lương/tài sản) | Kỳ lương đầu tiên khớp bộ số liệu đối chiếu (NFR-08) | 31/03/2027 |

Ngày bắt đầu tính: 09/12/2026 (người dùng không đặt ngày khác). Khoảng 37 task M1 trong ~11 tuần → ~3–4 task/tuần; chạy song song bằng worktree khi phụ thuộc cho phép.

## Task breakdown (M1)
> 2026-12-09: người dùng yêu cầu task lớn gấp đôi để giảm số PR → ngân sách size M = 1000 dòng (`.agent/project.yaml`), các cặp task
> liền mạch được gộp (task bị gộp có `status: abandoned` và ghi "Đã gộp vào …"): 047→011, 014→013, 016→015, 020→017, 019→018,
> 022→021, 024→023, 037→025, 027→026, 029→028, 031→030, 033→032, 035→034, 043→036, 039→038, 041→040.
| Task | Phase | Story | Depends on | Size | Parallel? | Status | Nội dung |
|---|---|---|---|---|---|---|---|
| TASK-009 | P0 | — | - | M | Yes | done | Khung backend Spring Modulith (shared, lỗi RFC 9457, health, test kiến trúc) |
| TASK-046 | P0 | — | TASK-009 | M | khi phụ thuộc xong | done | Mô hình lỗi RFC 9457, BaseEntity, cache bật/tắt, test tích hợp (tách từ TASK-009) |
| TASK-010 | P0 | — | - | M | Yes | done | Khung frontend React + Ant Design + Tailwind (token, layout, i18n, client API sinh tự động) |
| TASK-011 | P0 | — | TASK-009, TASK-010, TASK-046 | M | khi phụ thuộc xong | done | Runtime local (Docker Compose) và CI GitHub Actions + Client API sinh từ OpenAPI và trang trạng thái hệ thống (tách từ TASK-010) |
| TASK-012 | P0 | US-10 | TASK-009, TASK-010, TASK-011, TASK-046 | M | khi phụ thuộc xong | done | Đăng nhập xuyên suốt (walking skeleton hoàn chỉnh) |
| TASK-013 | M1 | US-01 | TASK-012 | M | khi phụ thuộc xong | done | Tập đoàn, công ty và tách dữ liệu theo công ty (RLS) + Cây đơn vị tổ chức |
| TASK-015 | M1 | US-08, US-09 | TASK-013 | M | khi phụ thuộc xong | done | Vai trò, quyền và phạm vi dữ liệu + Tài khoản, gán vai trò, email kích hoạt (Gmail SMTP qua job) |
| TASK-017 | M1 | US-02, US-05 | TASK-015 | M | khi phụ thuộc xong | done | Hồ sơ nhân sự cơ bản (mã hoá trường nhạy cảm, nhật ký truy cập) + Nhân viên xem hồ sơ của mình |
| TASK-018 | M1 | US-03, US-04 | TASK-017 | M | khi phụ thuộc xong | done | Trường tuỳ chỉnh cho hồ sơ + Điều chuyển và kiêm nhiệm |
| TASK-021 | M1 | US-06, US-07 | TASK-017 | M | khi phụ thuộc xong | done | Nhập hồ sơ nhân sự từ Excel + Hợp đồng lao động và cảnh báo hết hạn |
| TASK-023 | M1 | US-49, US-50 | TASK-015, TASK-017 | M | khi phụ thuộc xong | done | Đổi mật khẩu, quản lý phiên, cảnh báo đăng nhập lạ + Tự khoá tài khoản khi nghỉ việc |
| TASK-025 | M1 | US-51, US-23 | TASK-017, TASK-021 | M | khi phụ thuộc xong | done | Xem và tra cứu nhật ký truy cập + Báo cáo nhân sự hợp nhất |
| TASK-026 | M1 | US-11, US-12 | TASK-017 | M | khi phụ thuộc xong | done | Cấu hình loại đơn + Luồng phê duyệt có điều kiện |
| TASK-028 | M1 | US-13, US-14 | TASK-026 | M | khi phụ thuộc xong | done | Gửi đơn và theo dõi trạng thái + Duyệt hoặc từ chối đơn |
| TASK-030 | M1 | US-15, US-16, US-17 | TASK-028 | M | khi phụ thuộc xong | done | Uỷ quyền duyệt và nhắc đơn quá hạn + Đăng và nhận thông báo nội bộ |
| TASK-032 | M1 | US-19, US-18 | TASK-017, TASK-028 | M | khi phụ thuộc xong | done | Ca làm, ngày nghỉ tuần, ngày lễ, gán ca + Chính sách phép năm và quỹ phép |
| TASK-034 | M1 | US-20, US-21 | TASK-032 | M | khi phụ thuộc xong | done | Chấm công trên web (IP/GPS) + Nhập file máy chấm công |
| TASK-036 | M1 | US-22, US-53 | TASK-021, TASK-032, TASK-034 | M | khi phụ thuộc xong | done | Lập, chốt và mở khoá bảng công tháng + Nhập dữ liệu đầu kỳ: hợp đồng và quỹ phép |
| TASK-038 | M1 | US-24, US-25 | TASK-011, TASK-017 | M | khi phụ thuộc xong | done | Tải và quản lý giấy tờ nhân viên (MinIO + ClamAV) + Nhắc giấy tờ sắp hết hạn |
| TASK-040 | M1 | US-26, US-27 | TASK-038 | M | khi phụ thuộc xong | done | Thư mục và phân quyền kho tài liệu công ty + Phiên bản và thùng rác tài liệu |
| TASK-042 | M1 | US-28, US-29 | TASK-013, TASK-017 | M | khi phụ thuộc xong | done | Danh bạ nội bộ và sơ đồ tổ chức trực quan |
| TASK-044 | M1 | — | TASK-011 | M | khi phụ thuộc xong | done | Hạ tầng prod: compose overlay, Traefik HTTPS, deploy GitHub Actions, runbook |
| TASK-045 | M1 | — | TASK-025, TASK-030, TASK-036, TASK-040, TASK-044 | M | khi phụ thuộc xong | in-progress | Kiểm tra bảo mật và hiệu năng trước go-live M1 (worktree `../HRM-TASK-045`, `cp-1`, chờ duyệt `plan-ok` + 4 assumption) |

## Task breakdown (M2 — tài sản & tạm ứng mua sắm)
> kit-plan TASK-059 (2026-12-13): người dùng chốt tài sản theo luồng đơn giản (danh mục + tem QR + người giữ/vị trí + lịch sử;
> kiểm kê US-38 và biên bản để giai đoạn 2) và thêm tạm ứng mua sắm (US-54, US-55, BR-45). Thiết kế module: ADR-0022 (accepted).
| Task | Phase | Story | Depends on | Size | Parallel? | Status | Nội dung |
|---|---|---|---|---|---|---|---|
| TASK-060 | M2 | US-37, US-39 | - (TASK-017 đã xong) | M | Yes | done | Module `asset`: loại tài sản, danh mục, mã tự sinh, in tem QR A4, giao/thu hồi người giữ hoặc vị trí, lịch sử, "Tài sản của tôi"; dựng `AttachmentFacade` (document) và `AssetFacade` |
| TASK-061 | M2 | US-54, US-55 | TASK-060 | M | sau TASK-060 | done | Module `advance`: đề nghị tạm ứng qua loại đơn `ADVANCE_PURCHASE` (`WorkflowFacade`), HR ghi chi, quyết toán kèm chứng từ, hoàn lại/chi bù, tạo tài sản từ dòng quyết toán, danh sách chưa quyết toán |

## Task breakdown (M2 — phần còn lại & follow-up TASK-023)
> kit-plan TASK-068 (2026-12-16): tách toàn bộ phần M2 còn lại thành 10 task dọc + 1 task follow-up TASK-023 (`TASK-078`). Kiểm kê tài sản (`US-38`) vẫn để giai đoạn 2. Chạy song song theo 3 đợt (Wave 1: `TASK-069`, `TASK-071`, `TASK-072`, `TASK-074`, `TASK-078`, và `TASK-073` ngay khi `TASK-067` merge; Wave 2: `TASK-070`, `TASK-075`, `TASK-077` sau `TASK-025`; Wave 3: `TASK-076` sau khi có đầu vào `NFR-08`/file ngân hàng; Wave 4: `TASK-079`).

| Task | Phase | Story | Depends on | Size | Parallel? | Status | Nội dung |
|---|---|---|---|---|---|---|---|
| TASK-069 | M2 | US-44, US-45 | - | M | Wave 1 (song song ngay) | done | Module `calendar`: lịch công ty/cá nhân, lặp sự kiện, sự kiện tự động (phép, ngày lễ từ `attendance`, sinh nhật), job nhắc `EventReminderDue` |
| TASK-070 | M2 | US-40, US-41 | TASK-069 | M | Wave 2 (sau TASK-069) | done | Module `calendar`: phòng họp, đặt phòng bước 15 phút chống trùng (`EXCLUDE USING gist`), mời tham dự, duyệt phòng qua `WorkflowFacade` |
| TASK-071 | M2 | US-42, US-43 | - | M | Wave 1 (song song ngay) | done | Module `correspondence`: sổ công văn theo năm, công văn đến & chuyển xử lý/nhắc hạn, công văn đi trình ký (`WorkflowFacade`) & cấp số `FOR UPDATE` |
| TASK-072 | M2 | US-46, US-47 | - | M | Wave 1 (song song ngay) | done | Module `onboarding`: mẫu & checklist tiếp nhận/nghỉ việc, liệt kê thu hồi tài sản qua `AssetFacade` (không biên bản), chặn đóng hồ sơ nếu chưa xong/chưa có lý do |
| TASK-073 | M2 | US-52 | TASK-067 | M | Wave 1 (sau TASK-067 merge) | done | Bút danh hoá hồ sơ nghỉ việc ≥ 10 năm (`emp_reidentification`, `APP_REID_KEY`, màn hình tra danh tính `privacy.reidentify`) & job xoá IP/toạ độ chấm công > 12 tháng |
| TASK-074 | M2 | US-30, US-31, US-32 | - | M | Wave 1 (song song ngay) | done | Module `payroll` phần 1: bộ máy công thức AST JSON (`ADR-0007`), phát hiện vòng & Kahn, chạy thử, hệ số làm thêm & bảng BH/thuế TNCN theo ngày hiệu lực |
| TASK-075 | M2 | US-33, US-53 | TASK-074 | M | Wave 2 (sau TASK-074) | done | Module `payroll` phần 2: hồ sơ lương nhân viên nhạy cảm (`pay_employee_salary`, `audit_log`) & nhập Excel đầu kỳ thông tin lương + tài sản đang cấp phát |
| TASK-076 | M2 | US-34, US-35, US-36 | TASK-074, TASK-075, TASK-067 | M | Wave 3 (chờ đầu vào NFR-08 & file NH) | todo | Module `payroll` phần 3: lập kỳ lương (`jobs:payroll`), thưởng/khấu trừ, duyệt/chốt (`WorkflowFacade`), xuất file chi lương ngân hàng & phiếu lương PDF |
| TASK-077 | M2 | US-48 | TASK-025 | M | Wave 2 (sau TASK-025) | done | Mở rộng `reporting`: Bảng tổng quan HR theo phạm vi quyền (`BR-38`) và điều hướng chi tiết |
| TASK-078 | M1/M2 | US-49, US-50 | - | S | Wave 1 (song song ngay) | done | Follow-up `TASK-023`: email báo khi đổi mật khẩu (`SEC-20`) & đồng bộ hạn khoá khi gán tài khoản cho hồ sơ đã ghi nhận nghỉ việc |
| TASK-079 | M2 | — | TASK-070, TASK-071, TASK-072, TASK-073, TASK-076, TASK-077, TASK-078, TASK-045 | M | Wave 4 (chốt release M2) | todo | Kiểm tra bảo mật, hiệu năng (kỳ lương 5.000 NV < 5 phút), đối chiếu 100% `NFR-08`, rà soát `SEC-18`/`R-01` & RTM trước release M2 |

## Task breakdown (Wave 1 — UX, SSE, Hiệu năng & Ổn định CI · 2026-12-17)
> Đợt nâng cấp trải nghiệm, hiệu năng, dữ liệu mẫu dev và ổn định CI chạy song song sau khi khép Wave 2 M2; toàn bộ đã merge vào `develop` (`cbc2a14`) ngày 2026-12-17.

| Task | Loại | PR | Size | Status | Nội dung |
|---|---|---|---|---|---|
| TASK-082 | feature | #78 | M | done | Bổ sung dữ liệu mẫu dev: `NotificationDevSeed` (`COMPANY`/`UNIT`), bảng công tháng trước nháp (`AttendanceDevSeed`), uỷ quyền sắp tới (`RequestDevSeed`) & IT |
| TASK-084 | fix | #71 | M | done | Hardening 14 góp ý sau review `TASK-074`: snapshot bảng công chốt, tách trần BHYT, chống tràn số AST, `/payroll-employees`, cô lập cache FE theo `accountId` |
| TASK-085 | bugfix | #72 | S | done | Sửa lệch múi giờ `Asia/Ho_Chi_Minh` vs `TZ=UTC` trong `DocumentRetentionIntegrationTest` và `PseudonymizationIntegrationTest` |
| TASK-086 | feature | #76 | M | done | Nâng cấp UX Lịch (`/calendar`): highlight hôm nay giờ VN, lưới khung giờ 24h Tuần/Ngày, click ô tạo sự kiện, kéo-thả HTML5 DnD kèm `CALENDAR:UPDATE` & `useConfirm` |
| TASK-087 | feature | #77 | M | done | Biểu đồ tương tác Home Dashboard bằng Apache ECharts 6 (`ADR-0025`, `SVGRenderer`, `langVI`, `tokens.chart`) & chuỗi xu hướng biến động nhân sự 6 tháng (`monthlyTrend`) |
| TASK-088 | feature | #79 | M | done | Nâng cấp chuông thông báo lên SSE (`GET .../notifications/stream`) + Redis Pub/Sub (`ADR-0024`, `shared/redis/RedisPubSub`), đóng theo phiên/khoá tài khoản, fallback polling 60s |
| TASK-089 | perf | #75 | M | done | Tối ưu hiệu năng Frontend: `QueryClient` defaults, lazy i18n `en.ts`, shell entrypoints & Vite 8 vendor chunking (-89,7% entry bundle, 0 cảnh báo > 500 kB) |
| TASK-090 | bugfix | #80 | S | done | Sửa 2 lỗi flake CI phòng họp: khoá `cal_room` (`FOR UPDATE`) chống deadlock GiST `40P01` và bỏ `reset(mail)` trong `@BeforeEach` ở 11 test tích hợp |
| TASK-091 | chore | #81 | S | done | Nâng `parallel_test_jobs` từ `1` lên `2` trong `.agent/project.yaml` cho phép chạy song song 2 worktree local |

## Kế hoạch Wave 2 (Refactor hiệu năng & kiến trúc — chờ nghiệm thu Wave 1)
> Thực thi ngay sau khi người dùng nghiệm thu local Wave 1 (`./deploy/dev-rebuild.sh --reset-data`); gom thành 2 luồng chạy song song tận dụng `parallel_test_jobs: 2` (`TASK-091`), sẽ cấp mã task khi khởi tạo nhánh.

| Luồng | Trọng tâm | Hạng mục chính |
|---|---|---|
| Wave 2A | Backend Runtime Perf, TX Safety & vá 4 test flake nhẹ | Tối ưu `FileUploadPipeline`, tách gọi SMTP ra khỏi giao dịch DB, bật Hibernate batching, nối Redis cache cho các danh mục đã khai (`org-unit-tree`, `company-settings`, `leave-types`), bổ sung 3 index Flyway (`>= V202612171100`), rà `@SchedulerLock`, vá 4 test flake nhẹ (`failed.resubmit`, `LoginPage.test.tsx:118`, …) |
| Wave 2B | Backend Hygiene, gỡ `MapStruct` & tách Hot-Service / Large Page | Gỡ phụ thuộc `MapStruct` chưa dùng thực tế (cập nhật `ADR-0010`), tách các service nóng (`RoomBookingService`, `AssetService`, `EmployeeFacadeImpl`) và tách trang/thành phần frontend cỡ lớn (`DocumentLibraryPage`, `OutgoingLetterDetailPage`, `SettlementSection`) |

## Dependency graph (M2)
```mermaid
flowchart LR
  TASK017["TASK-017: Hồ sơ nhân sự cơ bản (đã xong)"] --> TASK060["TASK-060: Tài sản (đã xong)"]
  TASK028["TASK-028: Gửi và duyệt đơn (đã xong)"] --> TASK061["TASK-061: Tạm ứng mua sắm (đã xong)"]
  TASK060 --> TASK061
  TASK060 --> TASK072["TASK-072: Mẫu & checklist tiếp nhận/nghỉ việc"]
  TASK060 --> TASK075["TASK-075: Hồ sơ lương & đầu kỳ"]

  TASK069["TASK-069: Lịch công ty, cá nhân & tự động"] --> TASK070["TASK-070: Phòng họp & đặt phòng"]
  TASK071["TASK-071: Công văn đến & đi"]
  TASK067["TASK-067: Hardening công (đã xong)"] --> TASK073["TASK-073: Bút danh hoá & xoá vị trí cũ"]
  TASK067 --> TASK076["TASK-076: Kỳ lương, chốt & phiếu lương"]
  TASK074["TASK-074: Lương AST, chạy thử & BH/thuế"] --> TASK075
  TASK074 --> TASK076
  TASK075 --> TASK076
  TASK025["TASK-025: Báo cáo hợp nhất (đã xong)"] --> TASK077["TASK-077: Bảng tổng quan HR"]
  TASK078["TASK-078: Email đổi MK & hạn khoá nghỉ việc"]
  TASK045["TASK-045: Kiểm tra bảo mật/hiệu năng M1"] --> TASK079["TASK-079: Kiểm tra trước release M2"]

  TASK070 --> TASK079
  TASK071 --> TASK079
  TASK072 --> TASK079
  TASK073 --> TASK079
  TASK076 --> TASK079
  TASK077 --> TASK079
  TASK078 --> TASK079
```

## Dependency graph (M1)
```mermaid
flowchart LR
  TASK009["TASK-009: Khung backend Spring Modulith"]
  TASK010["TASK-010: Khung frontend React + Ant Design + Ta"]
  TASK011["TASK-011: Runtime local"]
  TASK012["TASK-012: Đăng nhập xuyên suốt"]
  TASK013["TASK-013: Tập đoàn, công ty và tách dữ liệu theo"]
  TASK015["TASK-015: Vai trò, quyền và phạm vi dữ liệu"]
  TASK017["TASK-017: Hồ sơ nhân sự cơ bản"]
  TASK018["TASK-018: Trường tuỳ chỉnh cho hồ sơ"]
  TASK021["TASK-021: Nhập hồ sơ nhân sự từ Excel"]
  TASK023["TASK-023: Đổi mật khẩu, quản lý phiên, cảnh báo "]
  TASK025["TASK-025: Xem và tra cứu nhật ký truy cập"]
  TASK026["TASK-026: Cấu hình loại đơn"]
  TASK028["TASK-028: Gửi đơn và theo dõi trạng thái"]
  TASK030["TASK-030: Uỷ quyền duyệt và nhắc đơn quá hạn"]
  TASK032["TASK-032: Ca làm, ngày nghỉ tuần, ngày lễ, gán c"]
  TASK034["TASK-034: Chấm công trên web"]
  TASK036["TASK-036: Lập, chốt và mở khoá bảng công tháng"]
  TASK038["TASK-038: Tải và quản lý giấy tờ nhân viên"]
  TASK040["TASK-040: Thư mục và phân quyền kho tài liệu côn"]
  TASK042["TASK-042: Danh bạ nội bộ và sơ đồ tổ chức trực q"]
  TASK044["TASK-044: Hạ tầng prod: compose overlay, Traefik"]
  TASK045["TASK-045: Kiểm tra bảo mật và hiệu năng trước go"]
  TASK009 --> TASK046
  TASK046["TASK-046: Lỗi RFC 9457, BaseEntity, cache"]
  TASK046 --> TASK011
  TASK010 --> TASK011
  TASK011 --> TASK012
  TASK046 --> TASK012
  TASK009 --> TASK011
  TASK009 --> TASK012
  TASK010 --> TASK012
  TASK012 --> TASK013
  TASK013 --> TASK015
  TASK015 --> TASK017
  TASK017 --> TASK018
  TASK017 --> TASK021
  TASK015 --> TASK023
  TASK017 --> TASK023
  TASK017 --> TASK025
  TASK017 --> TASK026
  TASK026 --> TASK028
  TASK028 --> TASK030
  TASK017 --> TASK032
  TASK028 --> TASK032
  TASK032 --> TASK034
  TASK034 --> TASK036
  TASK032 --> TASK036
  TASK021 --> TASK025
  TASK017 --> TASK038
  TASK011 --> TASK038
  TASK038 --> TASK040
  TASK013 --> TASK042
  TASK017 --> TASK042
  TASK021 --> TASK036
  TASK011 --> TASK044
  TASK044 --> TASK045
  TASK036 --> TASK045
  TASK030 --> TASK045
  TASK040 --> TASK045
  TASK025 --> TASK045
```

## Risks & mitigations
| Risk | Impact | Likelihood | Mitigation |
|---|---|---|---|
| Chưa có file mẫu máy chấm công (TASK-035) | Bộ đọc file không khớp máy thật | M | Làm mẫu CSV chung trước; thêm bộ đọc riêng khi có file thật |
| Chưa có danh sách cột dữ liệu hiện có (TASK-021, TASK-043) | HR phải chuyển đổi dữ liệu nhiều | M | File mẫu hệ thống + hướng dẫn; điều chỉnh khi có dữ liệu thật |
| Chưa có bộ số liệu lương & mẫu file chi lương ngân hàng (TASK-076) | Không chứng minh được `NFR-08` hoặc lệch cột file ngân hàng | H | Tách Lương thành 3 task: chạy song song `TASK-074` (công thức/BH-thuế) và `TASK-075` (hồ sơ lương) trước; nhận đủ bộ đối chiếu + mẫu ngân hàng trước khi code `TASK-076` |
| Task vượt ngân sách 500 dòng (size M) | Hook dừng task | M | Tách tiếp thành luồng đọc / luồng ghi khi plan task |
| Một người duyệt PR cho ~37 task | Chậm merge | M | Gom review theo ngày; chạy song song các nhánh độc lập |
| TASK-061 gần trần 6000 dòng (2 module mới chạm workflow + document + asset) | Hook dừng task | M | Dựng `AttachmentFacade` ở TASK-060; nếu vượt thì hỏi người dùng nâng ngân sách, không tự tách |
| Thêm API công khai cho `workflow` (`WorkflowFacade`) khi TASK-030 cũng sửa workflow | Xung đột merge | L | TASK-061 chỉ thêm file mới + một mẫu trong `RequestTypeTemplate`; rebase trước khi finish |
| R-05, R-06 (không giám sát, chỉ snapshot) | Sự cố phát hiện muộn / mất ≤ 24 giờ dữ liệu | L | Snapshot VPS hằng ngày; xem lại khi quy mô tăng |
