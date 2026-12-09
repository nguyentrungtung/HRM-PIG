# Roadmap & plan
<!-- kit-plan (TASK-008, 2026-12-09). Task chi tiết nằm ở .agent/tasks/. Kế hoạch M2 lập lại khi M1 gần xong (cần đầu vào lương/ngân hàng). -->

## Milestones
| # | Milestone | Mục tiêu | Tiêu chí hoàn thành | Hạn |
|---|---|---|---|---|
| P0 | Walking skeleton | Backend + frontend + compose + CI + đăng nhập chạy xuyên suốt | TASK-009…TASK-012 + TASK-046, TASK-047 xong; đăng nhập e2e pass trên `kit-run up` | 31/12/2026 |
| M1 | Hồ sơ, phân quyền, đơn từ, chấm công, tài liệu số (G1, G2, G3, G6, G7, G9 danh bạ) | Must + Should của E1–E6, US-49…US-51, US-53 (phần hợp đồng/phép) | Mọi AC của TASK-013…TASK-045 có test pass; go-live trên VPS (TASK-044) | 28/02/2027 |
| M2 | Lương, tài sản, phòng họp, công văn, lịch, checklist, tổng quan (G4, G5, G8, G9) | Stories E7–E11, US-52, US-53 (phần lương/tài sản) | Kỳ lương đầu tiên khớp bộ số liệu đối chiếu (NFR-08) | 31/03/2027 |

Ngày bắt đầu tính: 09/12/2026 (người dùng không đặt ngày khác). Khoảng 37 task M1 trong ~11 tuần → ~3–4 task/tuần; chạy song song bằng worktree khi phụ thuộc cho phép.

## Task breakdown (M1)
| Task | Phase | Story | Depends on | Size | Parallel? | Status | Nội dung |
|---|---|---|---|---|---|---|---|
| TASK-009 | P0 | — | - | M | Yes | todo | Khung backend Spring Modulith (shared, lỗi RFC 9457, health, test kiến trúc) |
| TASK-046 | P0 | — | TASK-009 | M | khi phụ thuộc xong | todo | Mô hình lỗi RFC 9457, BaseEntity, cache bật/tắt, test tích hợp (tách từ TASK-009) |
| TASK-010 | P0 | — | - | M | Yes | todo | Khung frontend React + Ant Design + Tailwind (token, layout, i18n, client API sinh tự động) |
| TASK-047 | P0 | — | TASK-010 | M | khi phụ thuộc xong | todo | Client API sinh từ OpenAPI và trang trạng thái hệ thống (tách từ TASK-010) |
| TASK-011 | P0 | — | TASK-009, TASK-010, TASK-046, TASK-047 | M | khi phụ thuộc xong | todo | Runtime local (Docker Compose) và CI GitHub Actions |
| TASK-012 | P0 | US-10 | TASK-009, TASK-010, TASK-046, TASK-047 | M | khi phụ thuộc xong | todo | Đăng nhập xuyên suốt (walking skeleton hoàn chỉnh) |
| TASK-013 | M1 | — | TASK-012 | M | khi phụ thuộc xong | todo | Tập đoàn, công ty và tách dữ liệu theo công ty (RLS) |
| TASK-014 | M1 | US-01 | TASK-013 | M | khi phụ thuộc xong | todo | Cây đơn vị tổ chức |
| TASK-015 | M1 | US-08 | TASK-014 | M | khi phụ thuộc xong | todo | Vai trò, quyền và phạm vi dữ liệu |
| TASK-016 | M1 | US-09 | TASK-015 | M | khi phụ thuộc xong | todo | Tài khoản, gán vai trò, email kích hoạt (Gmail SMTP qua job) |
| TASK-017 | M1 | US-02 | TASK-015 | M | khi phụ thuộc xong | todo | Hồ sơ nhân sự cơ bản (mã hoá trường nhạy cảm, nhật ký truy cập) |
| TASK-018 | M1 | US-03 | TASK-017 | M | khi phụ thuộc xong | todo | Trường tuỳ chỉnh cho hồ sơ |
| TASK-019 | M1 | US-04 | TASK-017 | M | khi phụ thuộc xong | todo | Điều chuyển và kiêm nhiệm |
| TASK-020 | M1 | US-05 | TASK-017 | M | khi phụ thuộc xong | todo | Nhân viên xem hồ sơ của mình |
| TASK-021 | M1 | US-06 | TASK-017 | M | khi phụ thuộc xong | todo | Nhập hồ sơ nhân sự từ Excel |
| TASK-022 | M1 | US-07 | TASK-017 | M | khi phụ thuộc xong | todo | Hợp đồng lao động và cảnh báo hết hạn |
| TASK-023 | M1 | US-49 | TASK-016 | M | khi phụ thuộc xong | todo | Đổi mật khẩu, quản lý phiên, cảnh báo đăng nhập lạ |
| TASK-024 | M1 | US-50 | TASK-017, TASK-016 | M | khi phụ thuộc xong | todo | Tự khoá tài khoản khi nghỉ việc |
| TASK-025 | M1 | US-51 | TASK-017 | M | khi phụ thuộc xong | todo | Xem và tra cứu nhật ký truy cập |
| TASK-026 | M1 | US-11 | TASK-017 | M | khi phụ thuộc xong | todo | Cấu hình loại đơn |
| TASK-027 | M1 | US-12 | TASK-026 | M | khi phụ thuộc xong | todo | Luồng phê duyệt có điều kiện |
| TASK-028 | M1 | US-13 | TASK-027 | M | khi phụ thuộc xong | todo | Gửi đơn và theo dõi trạng thái |
| TASK-029 | M1 | US-14 | TASK-028 | M | khi phụ thuộc xong | todo | Duyệt hoặc từ chối đơn |
| TASK-030 | M1 | US-15, US-16 | TASK-029 | M | khi phụ thuộc xong | todo | Uỷ quyền duyệt và nhắc đơn quá hạn |
| TASK-031 | M1 | US-17 | TASK-029 | M | khi phụ thuộc xong | todo | Đăng và nhận thông báo nội bộ |
| TASK-032 | M1 | US-19 | TASK-017 | M | khi phụ thuộc xong | todo | Ca làm, ngày nghỉ tuần, ngày lễ, gán ca |
| TASK-033 | M1 | US-18 | TASK-029 | M | khi phụ thuộc xong | todo | Chính sách phép năm và quỹ phép |
| TASK-034 | M1 | US-20 | TASK-032 | M | khi phụ thuộc xong | todo | Chấm công trên web (IP/GPS) |
| TASK-035 | M1 | US-21 | TASK-032 | M | khi phụ thuộc xong | todo | Nhập file máy chấm công |
| TASK-036 | M1 | US-22 | TASK-034, TASK-033 | M | khi phụ thuộc xong | todo | Lập, chốt và mở khoá bảng công tháng |
| TASK-037 | M1 | US-23 | TASK-022 | M | khi phụ thuộc xong | todo | Báo cáo nhân sự hợp nhất |
| TASK-038 | M1 | US-24 | TASK-017, TASK-011 | M | khi phụ thuộc xong | todo | Tải và quản lý giấy tờ nhân viên (MinIO + ClamAV) |
| TASK-039 | M1 | US-25 | TASK-038 | M | khi phụ thuộc xong | todo | Nhắc giấy tờ sắp hết hạn |
| TASK-040 | M1 | US-26 | TASK-038 | M | khi phụ thuộc xong | todo | Thư mục và phân quyền kho tài liệu công ty |
| TASK-041 | M1 | US-27 | TASK-040 | M | khi phụ thuộc xong | todo | Phiên bản và thùng rác tài liệu |
| TASK-042 | M1 | US-28, US-29 | TASK-014, TASK-017 | M | khi phụ thuộc xong | todo | Danh bạ nội bộ và sơ đồ tổ chức trực quan |
| TASK-043 | M1 | US-53 | TASK-022, TASK-033 | M | khi phụ thuộc xong | todo | Nhập dữ liệu đầu kỳ: hợp đồng và quỹ phép |
| TASK-044 | M1 | — | TASK-011 | M | khi phụ thuộc xong | todo | Hạ tầng prod: compose overlay, Traefik HTTPS, deploy GitHub Actions, runbook |
| TASK-045 | M1 | — | TASK-044, TASK-036, TASK-031, TASK-041, TASK-025 | M | khi phụ thuộc xong | todo | Kiểm tra bảo mật và hiệu năng trước go-live M1 |

## M2 backlog (task tạo ở lần kit-plan sau)
| Nhóm | Stories | Phụ thuộc M1 | Đầu vào người dùng cần trước |
|---|---|---|---|
| Lương | US-30, US-31, US-32, US-33, US-34, US-35, US-36 | TASK-017, TASK-036, TASK-029 | **Bộ số liệu lương đối chiếu**, **mẫu file chi lương ngân hàng** |
| Tài sản | US-37, US-39, US-38 | TASK-017 | — |
| Phòng họp & lịch | US-40, US-41, US-44, US-45 | TASK-029 | — |
| Công văn | US-42, US-43 | TASK-029, TASK-038 | — |
| Tiếp nhận/nghỉ việc & tổng quan | US-46, US-47, US-48 | tài sản, TASK-037 | — |
| Quyền riêng tư & dữ liệu đầu kỳ (phần 2) | US-52, US-53 (AC3) | TASK-017, TASK-034, lương, tài sản | — |
| Kiểm tra trước release M2 | — | tất cả | — |

## Dependency graph (M1)
```mermaid
flowchart LR
  TASK009["TASK-009: Khung backend Spring Modulith"]
  TASK010["TASK-010: Khung frontend React + Ant Design + Ta"]
  TASK011["TASK-011: Runtime local"]
  TASK012["TASK-012: Đăng nhập xuyên suốt"]
  TASK013["TASK-013: Tập đoàn, công ty và tách dữ liệu theo"]
  TASK014["TASK-014: Cây đơn vị tổ chức"]
  TASK015["TASK-015: Vai trò, quyền và phạm vi dữ liệu"]
  TASK016["TASK-016: Tài khoản, gán vai trò, email kích hoạ"]
  TASK017["TASK-017: Hồ sơ nhân sự cơ bản"]
  TASK018["TASK-018: Trường tuỳ chỉnh cho hồ sơ"]
  TASK019["TASK-019: Điều chuyển và kiêm nhiệm"]
  TASK020["TASK-020: Nhân viên xem hồ sơ của mình"]
  TASK021["TASK-021: Nhập hồ sơ nhân sự từ Excel"]
  TASK022["TASK-022: Hợp đồng lao động và cảnh báo hết hạn"]
  TASK023["TASK-023: Đổi mật khẩu, quản lý phiên, cảnh báo "]
  TASK024["TASK-024: Tự khoá tài khoản khi nghỉ việc"]
  TASK025["TASK-025: Xem và tra cứu nhật ký truy cập"]
  TASK026["TASK-026: Cấu hình loại đơn"]
  TASK027["TASK-027: Luồng phê duyệt có điều kiện"]
  TASK028["TASK-028: Gửi đơn và theo dõi trạng thái"]
  TASK029["TASK-029: Duyệt hoặc từ chối đơn"]
  TASK030["TASK-030: Uỷ quyền duyệt và nhắc đơn quá hạn"]
  TASK031["TASK-031: Đăng và nhận thông báo nội bộ"]
  TASK032["TASK-032: Ca làm, ngày nghỉ tuần, ngày lễ, gán c"]
  TASK033["TASK-033: Chính sách phép năm và quỹ phép"]
  TASK034["TASK-034: Chấm công trên web"]
  TASK035["TASK-035: Nhập file máy chấm công"]
  TASK036["TASK-036: Lập, chốt và mở khoá bảng công tháng"]
  TASK037["TASK-037: Báo cáo nhân sự hợp nhất"]
  TASK038["TASK-038: Tải và quản lý giấy tờ nhân viên"]
  TASK039["TASK-039: Nhắc giấy tờ sắp hết hạn"]
  TASK040["TASK-040: Thư mục và phân quyền kho tài liệu côn"]
  TASK041["TASK-041: Phiên bản và thùng rác tài liệu"]
  TASK042["TASK-042: Danh bạ nội bộ và sơ đồ tổ chức trực q"]
  TASK043["TASK-043: Nhập dữ liệu đầu kỳ: hợp đồng và quỹ p"]
  TASK044["TASK-044: Hạ tầng prod: compose overlay, Traefik"]
  TASK045["TASK-045: Kiểm tra bảo mật và hiệu năng trước go"]
  TASK009 --> TASK046
  TASK046["TASK-046: Lỗi RFC 9457, BaseEntity, cache"]
  TASK046 --> TASK011
  TASK047["TASK-047: Client API sinh tự động"]
  TASK010 --> TASK047
  TASK047 --> TASK011
  TASK047 --> TASK012
  TASK046 --> TASK012
  TASK009 --> TASK011
  TASK010 --> TASK011
  TASK009 --> TASK012
  TASK010 --> TASK012
  TASK012 --> TASK013
  TASK013 --> TASK014
  TASK014 --> TASK015
  TASK015 --> TASK016
  TASK015 --> TASK017
  TASK017 --> TASK018
  TASK017 --> TASK019
  TASK017 --> TASK020
  TASK017 --> TASK021
  TASK017 --> TASK022
  TASK016 --> TASK023
  TASK017 --> TASK024
  TASK016 --> TASK024
  TASK017 --> TASK025
  TASK017 --> TASK026
  TASK026 --> TASK027
  TASK027 --> TASK028
  TASK028 --> TASK029
  TASK029 --> TASK030
  TASK029 --> TASK031
  TASK017 --> TASK032
  TASK029 --> TASK033
  TASK032 --> TASK034
  TASK032 --> TASK035
  TASK034 --> TASK036
  TASK033 --> TASK036
  TASK022 --> TASK037
  TASK017 --> TASK038
  TASK011 --> TASK038
  TASK038 --> TASK039
  TASK038 --> TASK040
  TASK040 --> TASK041
  TASK014 --> TASK042
  TASK017 --> TASK042
  TASK022 --> TASK043
  TASK033 --> TASK043
  TASK011 --> TASK044
  TASK044 --> TASK045
  TASK036 --> TASK045
  TASK031 --> TASK045
  TASK041 --> TASK045
  TASK025 --> TASK045
```

## Risks & mitigations
| Risk | Impact | Likelihood | Mitigation |
|---|---|---|---|
| Chưa có file mẫu máy chấm công (TASK-035) | Bộ đọc file không khớp máy thật | M | Làm mẫu CSV chung trước; thêm bộ đọc riêng khi có file thật |
| Chưa có danh sách cột dữ liệu hiện có (TASK-021, TASK-043) | HR phải chuyển đổi dữ liệu nhiều | M | File mẫu hệ thống + hướng dẫn; điều chỉnh khi có dữ liệu thật |
| Chưa có bộ số liệu lương (M2) | Không chứng minh được NFR-08 | H | Yêu cầu trước khi lập kế hoạch M2 |
| Task vượt ngân sách 500 dòng (size M) | Hook dừng task | M | Tách tiếp thành luồng đọc / luồng ghi khi plan task |
| Một người duyệt PR cho ~37 task | Chậm merge | M | Gom review theo ngày; chạy song song các nhánh độc lập |
| R-05, R-06 (không giám sát, chỉ snapshot) | Sự cố phát hiện muộn / mất ≤ 24 giờ dữ liệu | L | Snapshot VPS hằng ngày; xem lại khi quy mô tăng |
