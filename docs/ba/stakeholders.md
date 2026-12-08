# Stakeholders — HRM-PIG

| Stakeholder | Role / org | Interest | Influence (H/M/L) | Needs from the project | Contact cadence |
|---|---|---|---|---|---|
| Chủ dự án (người dùng yêu cầu) | Ra quyết định phạm vi, duyệt ADR | Hệ thống đúng nghiệp vụ, đúng 3 tháng | H | Bản đầu M1/M2 đúng hạn | Mỗi vòng hỏi / mỗi PR |
| Lãnh đạo tập đoàn | Ban điều hành | Báo cáo hợp nhất | H | Số liệu nhân sự theo công ty và tổng | Theo mốc |
| HR các công ty | Hành chính – nhân sự | Giảm việc tay: hồ sơ, đơn, công | M | Cấu hình được theo công ty, nhập Excel | Khi duyệt story |
| Quản lý đơn vị | Trưởng phòng/chi nhánh | Duyệt đơn nhanh | M | Hộp chờ duyệt, nhắc quá hạn | Khi demo |
| Nhân viên | Người dùng cuối | Gửi đơn, chấm công, xem hồ sơ/công | L | Dễ dùng trên điện thoại | Khi demo |

## RACI (key decisions / deliverables)
| Decision / deliverable | Responsible | Accountable | Consulted | Informed |
|---|---|---|---|---|
| Phạm vi M1/M2, ASSUMPTION → CONFIRMED | Agent (BA) | Chủ dự án | HR | Đội phát triển |
| Kiến trúc, ADR | Agent (SA) | Chủ dự án | — | Đội phát triển |
| Cấu hình loại đơn, luồng duyệt, ca, chính sách phép | HR công ty | HR công ty | Quản lý | Nhân viên |
| Chốt bảng công tháng | HR công ty | HR công ty | Quản lý | Nhân viên |
| Vai trò & phân quyền | Quản trị hệ thống | Chủ dự án | HR | Người dùng |

## Personas / user roles
Vai trò là tuỳ chỉnh (BR-02); dưới đây là 4 vai trò mẫu + lãnh đạo (vai trò có phạm vi toàn tập đoàn).

| Role | Goals | Pain points today | Frequency of use | Permissions (mặc định) |
|---|---|---|---|---|
| Quản trị hệ thống | Dựng công ty, đơn vị, vai trò, tài khoản | Chưa thu thập (xem Open questions) | Hằng tuần | Mọi chức năng, phạm vi tập đoàn, xem dữ liệu nhạy cảm |
| HR công ty | Hồ sơ, hợp đồng, cấu hình đơn/ca/phép, bảng công, thông báo | Chưa thu thập | Hằng ngày | Chức năng nhân sự, phạm vi công ty, xem dữ liệu nhạy cảm |
| Quản lý | Duyệt đơn, xem nhân sự & công đơn vị | Chưa thu thập | Hằng ngày | Xem nhân sự + duyệt đơn, phạm vi đơn vị, không xem dữ liệu nhạy cảm |
| Nhân viên | Gửi đơn, chấm công, xem hồ sơ/công/phép | Chưa thu thập | Hằng ngày | Tự phục vụ, phạm vi bản thân |
| Lãnh đạo tập đoàn | Báo cáo hợp nhất | Chưa thu thập | Hằng tuần | Xem báo cáo, phạm vi tập đoàn |
