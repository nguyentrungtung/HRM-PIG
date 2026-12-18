# Solution architecture — HRM-PIG
<!-- arc42-lite. Owned by the solution architect (kit-sa) as the MAP of the solution: short sections, links to the specialist docs
     (docs/platform, docs/security, docs/data, docs/api). Decisions → docs/adr/. -->

## 0. Architecture interview (kit-sa §1b)
<!-- questions_per_round closed questions on drivers (team, deploy/scale independence, load, reliability, domain
     complexity, ops & budget, integrations, clients). Rules: .agent/rules/core/questions.md
     FURTHER ROUNDS are normal — the human says "add more", or an answer opens a new unknown. Keep numbering across
     rounds (7, 8, …), put the round in the Round column, never re-ask an answered question. Write a question down
     when you ask it, not when it is answered: kit-questions reads this table, so the next session sees what is owed.
     Unanswered → "ASSUMPTION: <recommended>" — a human turns it into "CONFIRMED: <answer> (who, date)". -->
| # | Round | Driver | Question (options) | Recommended | Answer | Who / date |
|---|---|---|---|---|---|---|
| 1 | 1 | Team | Số người phát triển năm đầu: a) 1–3 (kể cả dùng AI agent) · b) 4–10, một đội · c) nhiều đội độc lập | a hoặc b → modular monolith (Spring Modulith), một bản build, ranh giới module được test kiểm | CONFIRMED (người dùng, 2026-12-08): ≤ 10 người, một đội | người dùng, 2026-12-08 |
| 2 | 1 | Reliability | Ngừng tối đa / mất dữ liệu tối đa khi sự cố: a) 1 ngày / 24 giờ (backup hằng đêm) · b) 4 giờ / 15 phút (backup hằng đêm + lưu WAL liên tục) · c) 15 phút / gần 0 (cụm PostgreSQL dự phòng nóng) | b — dữ liệu chấm công, lương không nên mất cả ngày; chi phí thấp, không cần cụm | CONFIRMED (người dùng, 2026-12-08): b — RTO 4 giờ, RPO 15 phút → điều chỉnh 2026-12-09: không sao lưu riêng, chỉ snapshot VPS hằng ngày (~24 giờ), ADR-0016, R-06 | người dùng, 2026-12-08 |
| 3 | 1 | Ops & budget | Ai vận hành, chạy trên gì: a) IT nội bộ, 1 máy chủ (on-prem hoặc VPS) chạy Docker Compose · b) có đội vận hành, Kubernetes · c) dịch vụ cloud quản lý sẵn (DB, Redis, lưu file) | a — đúng câu 5 inception (Docker, on-prem/VPS); đủ cho ≤ 5.000 nhân sự | CONFIRMED (người dùng, 2026-12-08): a — IT nội bộ, 1 máy chủ Docker Compose | người dùng, 2026-12-08 |
| 4 | 1 | Data / tenancy | Tách dữ liệu theo công ty: a) chung DB và schema, mọi bảng nghiệp vụ có cột tập đoàn + công ty, lọc bắt buộc ở tầng truy cập dữ liệu và PostgreSQL Row-Level Security làm lớp chặn thứ hai · b) schema riêng mỗi công ty · c) DB riêng mỗi công ty | a — báo cáo hợp nhất là một truy vấn; 5.000 nhân sự là nhỏ; có cột tập đoàn từ đầu nên mở SaaS sau không phải đổi cấu trúc | CONFIRMED (người dùng, 2026-12-08): a — chung DB/schema, cột tập đoàn + công ty, lọc bắt buộc + RLS | người dùng, 2026-12-08 |
| 5 | 1 | Clients / auth | Cơ chế đăng nhập cho web: a) phiên phía máy chủ lưu Redis, cookie HttpOnly + SameSite, chống CSRF · b) JWT access + refresh token · c) Keycloak (OIDC) riêng ngay từ đầu | a — chỉ có web, khoá tài khoản có hiệu lực ngay (US-09); Keycloak/SSO để giai đoạn 2 | CONFIRMED (người dùng, 2026-12-08): a — phiên máy chủ trong Redis, cookie HttpOnly | người dùng, 2026-12-08 |
| 6 | 1 | Integrations / storage | Lưu file và dung lượng: a) MinIO (chuẩn S3) chạy trong Docker cùng hệ thống, sau chuyển S3 cloud không sửa code · b) thư mục trên đĩa máy chủ · c) chỉ S3 cloud. Dung lượng năm đầu ước ~100 GB (5.000 nhân viên × ~10 file × ~2 MB) + tài liệu công ty: x) đúng cỡ đó · y) lớn hơn nhiều (ghi số) | a + x — có phiên bản, phân quyền qua đường dẫn ký hạn ngắn, sao lưu tách khỏi DB | CONFIRMED (người dùng, 2026-12-08): a + x — MinIO, ~100 GB năm đầu | người dùng, 2026-12-08 |

## 1. Goals & constraints
| Goal (from BA) | Constraint (tech, legal, budget, team, deadline) |
|---|---|
| G1 hồ sơ, tổ chức, hợp đồng; G6 RBAC; G7 tài liệu số (M1) | Stack cố định (ADR-0001): Spring Boot, PostgreSQL, Redis (cache + queue), React |
| G2 đơn từ + luồng duyệt; G3 chấm công, bảng công (M1) | Bản đầu 3 tháng: M1 hết tháng 2, M2 hết tháng 3 (PROJECT.md) |
| G4 lương cấu hình bằng cây JSON (M2) | Phân quyền đơn giản, dễ dùng (BRIEF câu 1) |
| G5 tài sản, phòng họp, công văn; G8 lịch; G9 danh bạ, checklist, tổng quan | Luật 91/2025/QH15 — dữ liệu cá nhân, nhật ký truy cập ≥ 2 năm |
| Báo cáo hợp nhất tập đoàn | Docker, chạy on-prem hoặc VPS, IT nội bộ vận hành (§0 câu 3, ASSUMPTION) |

## 2. Quality scenarios (ranked)
| # | Attribute | Scenario (stimulus → response) | Measure |
|---|---|---|---|
| Q1 | Security / isolation | Người dùng công ty A gọi API đọc/ghi dữ liệu công ty B (kể cả đoán ID) | 0 bản ghi trả về; 403/404; test tự động cho mọi repository (ADR-0003) |
| Q2 | Performance (peak) | 5.000 lượt chấm công trong 15 phút đầu giờ | p95 < 1 s, lỗi < 1% (NFR-02) |
| Q3 | Performance | 500 người dùng đồng thời thao tác thường | p95 < 1 s (NFR-01) |
| Q4 | Correctness | Lập kỳ lương 5.000 nhân viên | 100% khớp bộ số liệu đối chiếu (NFR-08); chạy nền, xong < 5 phút (CONFIRMED (người dùng, 2026-12-08): 5 phút) |
| Q5 | Recoverability | Máy chủ hỏng ổ đĩa giữa giờ làm việc | Khôi phục từ snapshot VPS, mất dữ liệu ≤ ~24 giờ (§0 câu 2, điều chỉnh 2026-12-09, R-06) |
| Q6 | Modifiability | Luật thuế/BH đổi; công ty đổi luồng duyệt, công thức lương | Chỉ sửa cấu hình, không deploy (BR-26, BR-28, BR-10) |
| Q7 | Privacy / audit | Ai đó xem CCCD/lương của nhân viên | 100% lần xem có nhật ký, lưu ≥ 2 năm (NFR-04) |
| Q8 | Reliability (async) | Ứng dụng khởi động lại khi đang gửi email / nhập file | Không mất việc, không gửi trùng (ADR-0005) |

## 3. Context (C4 level 1)
```mermaid
C4Context
  title HRM-PIG — system context
  Person(staff, "Nhân viên", "Tự phục vụ: chấm công, gửi đơn, xem phiếu lương")
  Person(hr, "HR / Quản lý / Lãnh đạo / Quản trị", "Nghiệp vụ nhân sự, duyệt, báo cáo")
  System(sys, "HRM-PIG", "Hệ thống quản trị nhân sự tập đoàn")
  System_Ext(smtp, "Máy chủ email (SMTP)", "Gửi thông báo")
  System_Ext(tc, "Phần mềm máy chấm công", "Xuất file Excel/CSV")
  System_Ext(bank, "Ngân hàng", "Nhận file chi lương")
  Rel(staff, sys, "Dùng", "HTTPS")
  Rel(hr, sys, "Dùng", "HTTPS")
  Rel(sys, smtp, "Gửi email", "SMTP")
  Rel(hr, tc, "Xuất file rồi tải lên HRM-PIG")
  Rel(hr, bank, "Tải file chi lương lên ngân hàng")
```

## 4. Solution strategy
- **Modular monolith Spring Modulith** (ADR-0002; chấm điểm `options/architecture-style.md`): 16 module, phụ thuộc DAG ở `.agent/rules/project/modules.md`.
- **Một PostgreSQL** dùng chung, tách theo công ty bằng cột + lọc bắt buộc + **RLS** (ADR-0003) → đạt Q1, báo cáo hợp nhất một truy vấn.
- **Redis** cho phiên đăng nhập (ADR-0004), cache đọc nóng (cây tổ chức, quyền), **Redis Streams** cho việc nặng + ShedLock cho job định kỳ (ADR-0005).
- **Outbox** bằng event publication registry của Spring Modulith → Q8.
- **Garage** (API S3) cho file (ADR-0006, ADR-0018); **UUIDv7** làm khoá (ADR-0008).
- Luật hay đổi nằm trong **cấu hình có phiên bản/ngày hiệu lực**: luồng duyệt, công thức lương (bộ máy riêng, ADR-0007), bảng BH/thuế → Q6.
- **Contract-first API** (`docs/api/openapi.yaml`, kit-api), client TypeScript sinh tự động; frontend React + Ant Design + Tailwind (ADR-0009, ADR-0012).
- Q2: chấm công là một INSERT nhỏ, không khoá dòng, index `(employee_id, punched_at)`; kiểm vùng IP/GPS trong bộ nhớ (cấu hình cache Redis).

## 5. Containers (C4 level 2)
```mermaid
C4Container
  title HRM-PIG — containers
  Person(user, "Người dùng", "Trình duyệt")
  System_Boundary(b, "HRM-PIG") {
    Container(web, "Web", "React + Vite, phục vụ bởi Nginx", "SPA tiếng Việt, responsive")
    Container(api, "API", "Spring Boot 4.2, Java 21, Spring Modulith", "REST JSON, nghiệp vụ, worker Redis Streams, job định kỳ")
    ContainerDb(db, "Database", "PostgreSQL 16", "Dữ liệu nghiệp vụ, outbox, nhật ký")
    Container(redis, "Redis", "Redis 7 (AOF)", "Phiên, cache, Streams, khoá ShedLock")
    Container(obj, "File storage", "Garage (S3)", "Giấy tờ, tài liệu, biên bản, công văn")
  }
  System_Ext(smtp, "SMTP")
  Rel(user, web, "Dùng", "HTTPS")
  Rel(web, api, "Gọi /api", "HTTPS JSON, cookie phiên")
  Rel(api, db, "Đọc/ghi", "JDBC")
  Rel(api, redis, "Phiên, cache, jobs", "RESP")
  Rel(api, obj, "Lưu/đọc file, ký URL", "S3 API")
  Rel(user, obj, "Tải file qua URL ký 5 phút", "HTTPS")
  Rel(api, smtp, "Gửi email", "SMTP")
```
| Container | Responsibility | Tech | Owns data | Scales by |
|---|---|---|---|---|
| Edge | Reverse proxy duy nhất ra Internet: TLS, chuyển hướng HTTP→HTTPS, header bảo mật, rate limit | Traefik 3, Let's Encrypt | — | Dọc (ADR-0014) |
| ClamAV | Quét mã độc file tải lên | clamd | chữ ký virus | Dọc (ADR-0014) |
| Web | Giao diện SPA, i18n | React, TypeScript, Vite, Ant Design, Nginx | — | Tĩnh, cache trình duyệt |
| API | Mọi nghiệp vụ, worker, job định kỳ | Spring Boot 4.2, Java 21, Spring Modulith, Spring Security, Spring Session | — (qua DB) | Thêm instance sau load balancer (phiên ở Redis, job có khoá) |
| Database | Nguồn sự thật | PostgreSQL 16 + RLS, Flyway | Mọi bảng nghiệp vụ, outbox, audit | Dọc (CPU/RAM); bản sao đọc khi cần báo cáo |
| Redis | Phiên, cache, hàng đợi | Redis 7, AOF everysec | Phiên, jobs (tạm thời) | Dọc |
| File storage | File | Garage | Đối tượng file | Thêm đĩa |

## 6. Modules & boundaries
Nguồn sự thật: `.agent/rules/project/modules.md`; bố cục thư mục: `docs/architecture/project-structure.md`.
```mermaid
flowchart BT
  shared[shared]
  audit[audit] --> shared
  org[organization] --> audit
  idn[identity] --> org
  doc[document] --> idn
  emp[employee] --> doc
  wf[workflow] --> emp
  lv[leave] --> wf
  att[attendance] --> lv
  pay[payroll] --> att
  ast[asset] --> emp
  onb[onboarding] --> ast
  cal[calendar] --> wf
  cor[correspondence] --> wf
  ntf[notification] --> pay
  ntf --> cal
  ntf --> cor
  ntf --> onb
  rep[reporting] --> wf
```
Mũi tên = "phụ thuộc vào" (chỉ vẽ cạnh chính; danh sách đầy đủ trong modules.md). `attendance` cài SPI `ApprovalGuard` của `workflow` để chặn duyệt đơn thuộc kỳ đã chốt mà không tạo vòng.

## 7. Runtime scenarios
**Đăng nhập (ADR-0004)**
```mermaid
sequenceDiagram
  actor U as Người dùng
  participant W as Web
  participant A as API (identity)
  participant R as Redis
  participant D as PostgreSQL
  U->>W: email + mật khẩu
  W->>A: POST /api/v1/auth/login (X-XSRF-TOKEN)
  A->>D: tìm tài khoản, số lần sai
  alt đúng mật khẩu và không bị khoá
    A->>R: tạo phiên (vai trò, phạm vi)
    A-->>W: 204 + Set-Cookie SESSION HttpOnly Secure SameSite
  else sai hoặc đang khoá
    A->>D: tăng số lần sai, khoá khi đủ 5
    A-->>W: 401 lỗi chung (RFC 9457)
  end
```
**Gửi đơn → duyệt → trừ phép → thông báo (outbox, ADR-0005)**
```mermaid
sequenceDiagram
  actor NV as Nhân viên
  participant WF as workflow
  participant ATT as attendance (ApprovalGuard)
  participant OB as Outbox (event_publication)
  participant LV as leave
  participant NT as notification
  participant Q as Redis Streams
  NV->>WF: gửi đơn nghỉ phép
  WF->>ATT: kỳ công đã chốt?
  ATT-->>WF: chưa
  WF->>OB: lưu đơn + RequestSubmitted (cùng transaction)
  OB-->>NT: RequestStepAssigned (sau commit)
  NT->>Q: job gửi email người duyệt
  Note over WF: người duyệt bước cuối bấm Duyệt
  WF->>OB: RequestApproved
  OB-->>LV: trừ quỹ phép
  OB-->>NT: báo người gửi
  alt listener lỗi hoặc ứng dụng tắt
    OB-->>LV: phát lại khi khởi động, xử lý idempotent theo request_id
  end
```
**Lập kỳ lương (job nặng)**
```mermaid
sequenceDiagram
  actor HR
  participant P as payroll
  participant Q as Redis Streams
  participant WK as Worker
  participant D as PostgreSQL
  HR->>P: lập kỳ lương tháng
  P->>D: kiểm bảng công đã chốt, tạo pay_run Nháp
  P->>Q: XADD jobs:payroll {run_id}
  P-->>HR: 202 + theo dõi tiến độ
  Q->>WK: XREADGROUP
  WK->>D: tính theo lô 500 nhân viên, lưu payslip
  alt lỗi
    WK->>Q: thử lại có giãn cách, quá 5 lần vào jobs:dead
  else xong
    WK->>Q: XACK
    WK->>D: cập nhật tiến độ 100%
  end
```

## 7b. Patterns & core logic hotspots
| Hotspot (BR / FR) | Pattern | Algorithm / data structure | Complexity & limits | Consistency / concurrency | Test approach |
|---|---|---|---|---|---|
| Định tuyến phê duyệt (BR-10, BR-12, FR-18, FR-19) | Strategy cho kiểu người duyệt + Specification cho điều kiện | Khi gửi: duyệt từng bước, đánh giá điều kiện bằng bộ máy biểu thức ADR-0007 (chỉ so sánh), giải người duyệt (quản lý trực tiếp = trưởng đơn vị của đơn vị chính; nếu là chính người gửi → cấp trên), áp uỷ quyền, rỗng → HR công ty; **chụp lại tuyến** vào đơn | O(số bước × độ sâu cây) | Mỗi lượt duyệt dùng khoá lạc quan (`version`) → thao tác thứ hai bị từ chối (UC-09 E3) | Bảng quyết định: loại người duyệt × điều kiện × uỷ quyền × người gửi là người duyệt |
| Khoá tạm khi đăng nhập sai (US-10 AC3, TASK-012) | Bộ đếm trên `iam_account` | `SELECT … FOR UPDATE` dòng tài khoản khi đăng nhập → so mật khẩu (Argon2id) → tăng/đặt lại bộ đếm; lần sai thứ 5 đặt `locked_until = now + 15'`; email lạ → băm giả để thời gian như nhau | O(1); mỗi tài khoản xử lý tuần tự (~0,3–0,5 s/lần) | Khoá dòng tuần tự hoá các lần thử song song → không mất lượt đếm (khoá lạc quan làm mất lượt và trả 409) | Test đồng thời 8 lần sai song song → đều 401, tài khoản bị khoá; Clock giả cho biên 14:59/15:00 |
| Cây đơn vị: thêm / chuyển nhánh (US-01 AC4, AC7, TASK-013) | Materialized path + khoá theo công ty | `SELECT … FOR UPDATE` dòng `org_company` → kiểm cha không thuộc nhánh của chính nó (`unit_path` bắt đầu bằng path của nó) → đổi `parent_id` + một câu `UPDATE` thay tiền tố `unit_path` cả nhánh; insert tính path bằng trigger | ≤ 500 đơn vị/công ty: O(số đơn vị trong nhánh) | Khoá bi quan theo công ty: hai thao tác cây đồng thời chạy lần lượt, không sinh vòng | Test tích hợp chuyển nhánh/vòng; test đồng thời hai lần chuyển chéo |
| Phạm vi dữ liệu (BR-01…BR-03) | Policy object + query filter | `unit_path` (materialized path, vd. `/c1/u3/u7/`) → lọc `LIKE prefix%`; quyền cache theo phiên | O(1) mỗi truy vấn | RLS lớp hai (ADR-0003) | Test chống lọt dữ liệu cho mọi repository; test che trường nhạy cảm |
| Tính công ngày (BR-14…BR-16) | Class tính toán thuần trong `attendance/internal/service/timesheet/` (ADR-0010) | Với mỗi (nhân viên, ngày): ca hiệu lực (gán theo nhân viên > đơn vị) → cửa sổ ca (ca qua đêm thuộc ngày bắt đầu) → lượt đầu/cuối trong cửa sổ ± biên → muộn/sớm − dung sai → loại ngày (lễ, nghỉ tuần, đơn đã duyệt) | O(lượt chấm) mỗi kỳ; 5.000 NV × 31 ngày theo lô | Bảng công `Đã chốt` khoá ghi (BR-17) bằng kiểm trạng thái + `ApprovalGuard` | Bảng ví dụ: ca thường, ca đêm, thiếu lượt, lễ, phép nửa ngày, dung sai biên |
| Quỹ phép (BR-13) | Class tính toán thuần trong `leave/internal/service/` + job tháng | được hưởng = (ngày cơ bản + ⌊thâm niên/5⌋) × tháng làm việc/12, cộng dồn theo tháng; phép tồn về 0 sau hạn | O(1) mỗi NV | Trừ phép trong listener `RequestApproved` idempotent | Bảng ví dụ thâm niên, vào giữa năm, hết hạn phép tồn |
| Công thức lương (BR-26…BR-28) | Interpreter trên AST JSON (ADR-0007) | Parse → AST; đồ thị phụ thuộc giữa khoản → sắp xếp topo (Kahn), phát hiện vòng; đánh giá `BigDecimal`; bảng thuế luỹ tiến tra theo bậc | O(khoản) mỗi NV | Kỳ lương ghi phiên bản công thức + bảng thuế đã dùng; tính lại idempotent | Bảng ví dụ + bộ đối chiếu NFR-08 + test thuộc tính |
| Cấp số công văn đi (BR-35) | Sequence theo sổ trong transaction | `SELECT … FOR UPDATE` dòng sổ → +1 → gán số; ràng buộc duy nhất `(register_id, year, number)` | O(1) | Khoá dòng tuần tự hoá; số chỉ cấp khi duyệt xong (không nhảy số khi bị từ chối) | Test đồng thời 2 luồng duyệt cùng lúc → 2 số liên tiếp |
| Chống đặt trùng phòng (BR-33) | Ràng buộc DB | PostgreSQL **exclusion constraint** `EXCLUDE USING gist (room_id WITH =, tstzrange(start,end) WITH &&)` trên lượt đặt còn hiệu lực | O(log n) | DB đảm bảo kể cả khi đặt đồng thời | Test đồng thời 2 lượt đặt giao nhau → 1 thành công |
| Nhập Excel all-or-nothing (BR-08) | Job hai pha | Pha 1: đọc streaming (Apache POI SAX), kiểm từng dòng, gom lỗi; pha 2: nếu không lỗi → ghi theo lô trong một transaction | O(dòng); ≤ 5.000 dòng < 2 phút (NFR-06) | Một transaction; job idempotent theo hash file | File mẫu hợp lệ, lỗi rải rác, trùng trong file, sai cột |

## 7c. Background jobs catalogue (ADR-0005)
Một bảng duy nhất cho mọi việc nền; job mới phải thêm dòng ở đây. Lịch định kỳ chạy `@Scheduled` + ShedLock; việc nặng qua Redis Streams
(`jobs:<loại>`), idempotent theo `jobId`, thử lại 5 lần rồi vào `jobs:dead`.

| Job | Module | Kích hoạt | Lịch / nguồn | Idempotent theo | Ghi chú |
|---|---|---|---|---|---|
| Gửi email | notification | Redis Streams `jobs:email` | sự kiện các module | `jobId` | SMTP ngoài transaction |
| Nhập Excel nhân sự | employee | Redis Streams `jobs:import` | người dùng tải file | hash file | all-or-nothing (§7b) |
| Nhập file chấm công | attendance | Redis Streams `jobs:import` | người dùng tải file | hash file | báo lỗi theo dòng |
| Lập / tính lại kỳ lương | payroll | Redis Streams `jobs:payroll` | người dùng bấm lập kỳ | `runId` + phiên bản | Q4 < 5 phút |
| Nhắc duyệt quá hạn | workflow | `@Scheduled` + ShedLock | mỗi giờ | (đơn, bước, ngày) | |
| Quét hợp đồng sắp hết hạn | employee | `@Scheduled` + ShedLock | 07:00 hằng ngày | (hợp đồng, mốc) | phát `ContractExpiring` |
| Quét giấy tờ sắp hết hạn | document | `@Scheduled` + ShedLock | 07:00 hằng ngày | (giấy tờ, mốc) | phát `DocumentExpiring` |
| Cộng phép tháng | leave | `@Scheduled` + ShedLock | 00:30 ngày 1 hằng tháng | (nhân viên, tháng) | |
| Nhắc lịch / phòng họp | calendar | `@Scheduled` + ShedLock | mỗi phút | (sự kiện, mốc nhắc) | phát `EventReminderDue` |
| Nhắc quá hạn công văn đến | correspondence | `@Scheduled` + ShedLock | 08:00 hằng ngày | id lượt chuyển xử lý (`reminded_at`) | phát `CorrespondenceOverdue` (AC3, nhắc 1 lần) |
| Dọn thùng rác tài liệu | document | `@Scheduled` + ShedLock | 02:00 hằng ngày | id file | xoá hẳn khi quá hạn lưu |
| Bút danh hoá người nghỉ việc ≥ 10 năm | employee | `@Scheduled` + ShedLock | 03:00 hằng tuần | id nhân viên | ADR-0015 |
| Xoá IP/toạ độ chấm công cũ | attendance | `@Scheduled` + ShedLock | 03:30 hằng tháng | id lượt chấm | PII register (CONFIRMED (người dùng, 2026-12-09): 12 tháng) |
| Mã hoá lại khi xoay khoá | shared/crypto | thủ công (quản trị) | khi đổi `key_version` | id bản ghi | ADR-0013 |
| ADR-0014 | ASVS L2; HTTPS qua Traefik; ClamAV; mật khẩu NIST; chưa MFA | proposed |
| ADR-0015 | Lưu vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc, mã tái định danh mã hoá | proposed |

Giờ chạy theo `Asia/Ho_Chi_Minh`. DevOps giám sát độ dài stream, `jobs:dead`, job định kỳ không chạy quá 2 chu kỳ.

## 8. Platform (owned by DevOps → `docs/platform/PLATFORM.md`)
Chốt ở TASK-007 (ADR-0016): 1 VPS trong VN + Docker Compose (prod 4 vCPU / 8 GB cho ~100 người), GitHub Actions + GHCR, triển khai cuốn chiếu;
không giám sát (R-05), chỉ snapshot VPS (R-06), email qua Gmail SMTP. Chi tiết: `docs/platform/PLATFORM.md`, `docs/platform/sizing.md`.

## 9. Security (owned by AppSec → `docs/security/`) · Data
Chốt ở TASK-005 (kit-appsec): **ASVS L2**, chỉ HTTPS qua **Traefik** (Let's Encrypt), DB/Redis/Garage không mở cổng, **ClamAV** quét file,
mật khẩu NIST 800-63B, chưa MFA (ADR-0014); phiên cookie (ADR-0004); RLS (ADR-0003); chuẩn mật mã (ADR-0013); lưu vĩnh viễn +
bút danh hoá sau 10 năm nghỉ việc (ADR-0015). Yêu cầu SEC-01…SEC-20 và rủi ro chấp nhận R-01…R-04: `docs/security/THREAT-MODEL.md`;
dữ liệu cá nhân: `docs/security/PII-REGISTER.md`. Data/analytics: không có (báo cáo nằm trong module reporting).

## 9b. Cross-cutting decisions
- AuthN/Z: ADR-0004 (phiên Redis) + RBAC phạm vi theo đơn vị (BR-02) trong module identity.
- Multitenancy: ADR-0003. · ID strategy: ADR-0008 (UUIDv7).
- Error model: RFC 9457 `application/problem+json`, mã lỗi nghiệp vụ trong `type` (kit-api).
- Configuration: biến môi trường (`.env.example`), cấu hình nghiệp vụ trong DB theo công ty.
- i18n: backend trả mã lỗi + tham số; frontend dịch bằng i18next (vi mặc định, sẵn en). Múi giờ lưu UTC (`timestamptz`), hiển thị Asia/Ho_Chi_Minh; ngày công theo giờ địa phương.

## 9c. Cost envelope
Một máy chủ 8 vCPU / 16 GB RAM / 500 GB SSD đủ cho ≤ 5.000 nhân sự (ước lượng, DevOps đo lại bằng k6). Thuê VPS cỡ này: khoảng vài triệu đồng/tháng;
on-prem: chi phí máy sẵn có + lưu trữ sao lưu ngoài máy. Không có phí bản quyền (toàn mã nguồn mở).

## 10. Decisions
| ADR | Decision | Status |
|---|---|---|
| ADR-0001 | Stack Spring Boot + PostgreSQL + Redis + React | accepted |
| ADR-0002 | Modular monolith Spring Modulith | accepted |
| ADR-0003 | Tách dữ liệu theo công ty: cột + lọc + RLS | accepted |
| ADR-0004 | Phiên máy chủ lưu Redis, cookie HttpOnly | accepted |
| ADR-0005 | Outbox Spring Modulith + Redis Streams + ShedLock | accepted |
| ADR-0006 | Kho file S3 (công cụ: Garage theo ADR-0018) | accepted |
| ADR-0017 | React 19 + Ant Design 6 | accepted |
| ADR-0018 | Thay MinIO bằng Garage làm kho file S3 | accepted |
| ADR-0007 | Bộ máy công thức lương tự viết trên cây JSON | accepted |
| ADR-0008 | Khoá chính UUIDv7 | accepted |
| ADR-0009 | Frontend React + Vite + Ant Design | accepted |
| ADR-0010 | Trong module: controller → service → repository; gọi chéo qua Facade (phần MapStruct được sửa đổi bởi ADR-0026) | accepted |
| ADR-0011 | Cache tập trung `shared/cache`, bật/tắt + TTL bằng cấu hình, key có công ty | proposed |
| ADR-0012 | Giao diện Ant Design + Tailwind CSS, chung token | proposed |
| ADR-0013 | Chuẩn mật mã & token: Argon2id, AES-256-GCM + HMAC-SHA256, token một lần băm SHA-256, JWT RS256 cho API client | proposed |
| ADR-0026 | Gỡ MapStruct, dùng lớp mapper Java thuần trong `internal/service/` (sửa đổi phần MapStruct của ADR-0010) | proposed |

## 11. Risks & technical debt
| Risk | Probability | Impact | Mitigation | Owner |
|---|---|---|---|---|
| Phạm vi M1+M2 vượt 3 tháng | Cao | Cao | Walking skeleton trước; lát cắt dọc; kit-plan đo lại và đề xuất dời mục Should sang sau | Chủ dự án + planner |
| Lọt dữ liệu giữa công ty | Trung bình | Rất cao | ADR-0003 hai lớp + test tự động bắt buộc | SA + AppSec |
| Sai lương | Trung bình | Cao | ADR-0007, bộ đối chiếu NFR-08 (chưa có — câu hỏi mở BRIEF) | HR/kế toán + dev |
| Một máy chủ là điểm lỗi duy nhất | Trung bình | Trung bình | RTO 4 h chấp nhận được (ASSUMPTION); sao lưu + quy trình khôi phục thử định kỳ | DevOps |
| Redis ngừng → không đăng nhập, job dừng | Thấp | Cao | AOF, restart tự động, giám sát; sự kiện vẫn nằm trong outbox DB | DevOps |
