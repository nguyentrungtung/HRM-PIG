# Glossary
<!-- Ubiquitous language of this project: domain terms used consistently across code, docs and tests. No implementation details.
     Add domain/bounded-context plugins (`ba`, `sa`, `eng-skills`) if you want structured domain modeling helpers. -->

| Thuật ngữ | Nghĩa (theo cách người dùng dùng) |
|---|---|
| Tập đoàn | Đơn vị cao nhất dùng chung một hệ thống HRM-PIG; xem báo cáo hợp nhất của mọi công ty con. |
| Công ty (công ty con) | Một pháp nhân trong tập đoàn. Dữ liệu nhân sự tách riêng theo công ty. |
| Chi nhánh | Đơn vị trực thuộc một công ty. |
| Đơn vị tổ chức | Một nút trong cơ cấu tổ chức (công ty → chi nhánh → phòng ban); dùng để giới hạn phạm vi dữ liệu của một vai trò. |
| Báo cáo hợp nhất | Báo cáo gộp số liệu của nhiều công ty trong tập đoàn. |
| Hồ sơ nhân sự | Thông tin của một nhân viên: lý lịch, giấy tờ, hợp đồng, quá trình công tác. |
| Hợp đồng | Hợp đồng lao động giữa nhân viên và công ty. |
| Vai trò | Tập quyền do quản trị tự định nghĩa (RBAC), gán cho người dùng kèm phạm vi đơn vị tổ chức. |
| Nhân viên tự phục vụ | Nhân viên tự xem hồ sơ, gửi đơn, chấm công, xem phiếu lương mà không qua HR. |
| Đơn từ | Yêu cầu nhân viên gửi để được duyệt (nghỉ phép và các loại đơn khác). |
| Luồng phê duyệt | Chuỗi bước duyệt một loại đơn, cấu hình được theo công ty. |
| Chấm công | Ghi nhận giờ vào/ra: tự chấm trên web (giới hạn IP/vị trí công ty) hoặc nhập file từ máy chấm công. |
| Ca làm | Khung giờ làm việc được gán cho nhân viên. |
| Bảng công | Tổng hợp ngày công/giờ công của nhân viên trong một kỳ, đầu vào để tính lương. |
| Kỳ lương | Một lần tính lương cho một khoảng thời gian (thường là tháng). |
| Cấu hình công thức lương | Cây cấu hình JSON mô tả cách tính công/lương, đổi được mà không sửa code. |
| Khấu trừ bắt buộc | BHXH, BHYT, BHTN và thuế TNCN luỹ tiến trừ vào lương. |
| Phiếu lương | Bảng chi tiết thu nhập và khấu trừ của nhân viên trong một kỳ lương. |
| Thông báo nội bộ | Tin gửi tới nhân viên qua email và trong ứng dụng. |
| Tài sản cấp phát | Thiết bị/tài sản công ty giao cho nhân viên sử dụng. |
| Công văn đến/đi | Văn bản hành chính công ty nhận vào hoặc gửi ra. |
