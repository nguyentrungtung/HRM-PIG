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
| TASK-009 | P0 | — | - | M | Yes | todo | Khung backend Spring Modulith (shared, lỗi RFC 9457, health, test kiến trúc) |
| TASK-046 | P0 | — | TASK-009 | M | khi phụ thuộc xong | todo | Mô hình lỗi RFC 9457, BaseEntity, cache bật/tắt, test tích hợp (tách từ TASK-009) |
| TASK-010 | P0 | — | - | M | Yes | todo | Khung frontend React + Ant Design + Tailwind (token, layout, i18n, client API sinh tự động) |
| TASK-011 | P0 | — | TASK-009, TASK-010, TASK-046 | M | khi phụ thuộc xong | todo | Runtime local (Docker Compose) và CI GitHub Actions + Client API sinh từ OpenAPI và trang trạng thái hệ thống (tách từ TASK-010) |
| TASK-012 | P0 | US-10 | TASK-009, TASK-010, TASK-011, TASK-046 | M | khi phụ thuộc xong | todo | Đăng nhập xuyên suốt (walking skeleton hoàn chỉnh) |
| TASK-013 | M1 | US-01 | TASK-012 | M | khi phụ thuộc xong | todo | Tập đoàn, công ty và tách dữ liệu theo công ty (RLS) + Cây đơn vị tổ chức |
| TASK-015 | M1 | US-08, US-09 | TASK-013 | M | khi phụ thuộc xong | todo | Vai trò, quyền và phạm vi dữ liệu + Tài khoản, gán vai trò, email kích hoạt (Gmail SMTP qua job) |
| TASK-017 | M1 | US-02, US-05 | TASK-015 | M | khi phụ thuộc xong | todo | Hồ sơ nhân sự cơ bản (mã hoá trường nhạy cảm, nhật ký truy cập) + Nhân viên xem hồ sơ của mình |
| TASK-018 | M1 | US-03, US-04 | TASK-017 | M | khi phụ thuộc xong | todo | Trường tuỳ chỉnh cho hồ sơ + Điều chuyển và kiêm nhiệm |
| TASK-021 | M1 | US-06, US-07 | TASK-017 | M | khi phụ thuộc xong | todo | Nhập hồ sơ nhân sự từ Excel + Hợp đồng lao động và cảnh báo hết hạn |
| TASK-023 | M1 | US-49, US-50 | TASK-015, TASK-017 | M | khi phụ thuộc xong | todo | Đổi mật khẩu, quản lý phiên, cảnh báo đăng nhập lạ + Tự khoá tài khoản khi nghỉ việc |
| TASK-025 | M1 | US-51, US-23 | TASK-017, TASK-021 | M | khi phụ thuộc xong | todo | Xem và tra cứu nhật ký truy cập + Báo cáo nhân sự hợp nhất |
| TASK-026 | M1 | US-11, US-12 | TASK-017 | M | khi phụ thuộc xong | todo | Cấu hình loại đơn + Luồng phê duyệt có điều kiện |
| TASK-028 | M1 | US-13, US-14 | TASK-026 | M | khi phụ thuộc xong | todo | Gửi đơn và theo dõi trạng thái + Duyệt hoặc từ chối đơn |
| TASK-030 | M1 | US-15, US-16, US-17 | TASK-028 | M | khi phụ thuộc xong | todo | Uỷ quyền duyệt và nhắc đơn quá hạn + Đăng và nhận thông báo nội bộ |
| TASK-032 | M1 | US-19, US-18 | TASK-017, TASK-028 | M | khi phụ thuộc xong | todo | Ca làm, ngày nghỉ tuần, ngày lễ, gán ca + Chính sách phép năm và quỹ phép |
| TASK-034 | M1 | US-20, US-21 | TASK-032 | M | khi phụ thuộc xong | todo | Chấm công trên web (IP/GPS) + Nhập file máy chấm công |
| TASK-036 | M1 | US-22, US-53 | TASK-021, TASK-032, TASK-034 | M | khi phụ thuộc xong | todo | Lập, chốt và mở khoá bảng công tháng + Nhập dữ liệu đầu kỳ: hợp đồng và quỹ phép |
| TASK-038 | M1 | US-24, US-25 | TASK-011, TASK-017 | M | khi phụ thuộc xong | todo | Tải và quản lý giấy tờ nhân viên (MinIO + ClamAV) + Nhắc giấy tờ sắp hết hạn |
| TASK-040 | M1 | US-26, US-27 | TASK-038 | M | khi phụ thuộc xong | todo | Thư mục và phân quyền kho tài liệu công ty + Phiên bản và thùng rác tài liệu |
| TASK-042 | M1 | US-28, US-29 | TASK-013, TASK-017 | M | khi phụ thuộc xong | todo | Danh bạ nội bộ và sơ đồ tổ chức trực quan |
| TASK-044 | M1 | — | TASK-011 | M | khi phụ thuộc xong | todo | Hạ tầng prod: compose overlay, Traefik HTTPS, deploy GitHub Actions, runbook |
| TASK-045 | M1 | — | TASK-025, TASK-030, TASK-036, TASK-040, TASK-044 | M | khi phụ thuộc xong | todo | Kiểm tra bảo mật và hiệu năng trước go-live M1 |

## M2 backlog (task tạo ở lần kit-plan sau)
| Nhóm | Stories | Phụ thuộc M1 | Đầu vào người dùng cần trước |
|---|---|---|---|
| Lương | US-30, US-31, US-32, US-33, US-34, US-35, US-36 | TASK-017, TASK-036, TASK-029 | **Bộ số liệu lương đối chiếu**, **mẫu file chi lương ngân hàng** |
| ~~Tài sản~~ → đã lập task (TASK-060, TASK-061, xem bên dưới) | US-37, US-39 (US-38 giai đoạn 2); US-54, US-55 | TASK-017 | — |
| Phòng họp & lịch | US-40, US-41, US-44, US-45 | TASK-029 | — |
| Công văn | US-42, US-43 | TASK-029, TASK-038 | — |
| Tiếp nhận/nghỉ việc & tổng quan | US-46, US-47, US-48 | TASK-060 (`AssetFacade`), TASK-037 | — |
| Quyền riêng tư & dữ liệu đầu kỳ (phần 2) | US-52, US-53 (AC3) | TASK-017, TASK-034, lương, tài sản | — |
| Kiểm tra trước release M2 | — | tất cả | — |

## Task breakdown (M2 — tài sản & tạm ứng mua sắm)
> kit-plan TASK-059 (2026-12-13): người dùng chốt tài sản theo luồng đơn giản (danh mục + tem QR + người giữ/vị trí + lịch sử;
> kiểm kê US-38 và biên bản để giai đoạn 2) và thêm tạm ứng mua sắm (US-54, US-55, BR-45). Thiết kế module: ADR-0022 (proposed).
| Task | Phase | Story | Depends on | Size | Parallel? | Status | Nội dung |
|---|---|---|---|---|---|---|---|
| TASK-060 | M2 | US-37, US-39 | - (TASK-017 đã xong) | M | Yes — chạy song song với TASK-021 | todo | Module `asset`: loại tài sản, danh mục, mã tự sinh, in tem QR A4, giao/thu hồi người giữ hoặc vị trí, lịch sử, "Tài sản của tôi"; dựng `AttachmentFacade` (document) và `AssetFacade` |
| TASK-061 | M2 | US-54, US-55 | TASK-060 | M | sau TASK-060 | todo | Module `advance`: đề nghị tạm ứng qua loại đơn `ADVANCE_PURCHASE` (`WorkflowFacade`), HR ghi chi, quyết toán kèm chứng từ, hoàn lại/chi bù, tạo tài sản từ dòng quyết toán, danh sách chưa quyết toán |

```mermaid
flowchart LR
  TASK017["TASK-017: Hồ sơ nhân sự cơ bản (đã xong)"] --> TASK060["TASK-060: Tài sản — danh mục, tem QR, người giữ"]
  TASK028["TASK-028: Gửi và duyệt đơn (đã xong)"] --> TASK061
  TASK060 --> TASK061["TASK-061: Tạm ứng mua sắm và quyết toán"]
  TASK060 -.-> ONB["onboarding US-47 (chưa lập task)"]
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
| Chưa có bộ số liệu lương (M2) | Không chứng minh được NFR-08 | H | Yêu cầu trước khi lập kế hoạch M2 |
| Task vượt ngân sách 500 dòng (size M) | Hook dừng task | M | Tách tiếp thành luồng đọc / luồng ghi khi plan task |
| Một người duyệt PR cho ~37 task | Chậm merge | M | Gom review theo ngày; chạy song song các nhánh độc lập |
| TASK-061 gần trần 6000 dòng (2 module mới chạm workflow + document + asset) | Hook dừng task | M | Dựng `AttachmentFacade` ở TASK-060; nếu vượt thì hỏi người dùng nâng ngân sách, không tự tách |
| Thêm API công khai cho `workflow` (`WorkflowFacade`) khi TASK-030 cũng sửa workflow | Xung đột merge | L | TASK-061 chỉ thêm file mới + một mẫu trong `RequestTypeTemplate`; rebase trước khi finish |
| R-05, R-06 (không giám sát, chỉ snapshot) | Sự cố phát hiện muộn / mất ≤ 24 giờ dữ liệu | L | Snapshot VPS hằng ngày; xem lại khi quy mô tăng |
