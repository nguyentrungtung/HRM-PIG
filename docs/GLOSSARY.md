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
| Vai trò | Tập quyền do quản trị tự định nghĩa (RBAC), gán cho người dùng kèm phạm vi đơn vị tổ chức. Mỗi người có tối đa một vai trò ở mỗi công ty. |
| Công ty đang làm việc | Công ty người dùng chọn trên thanh trên cùng; mọi trang theo công ty (cơ cấu, nhân sự, vai trò, tài khoản) và các nút được phép bấm đều theo công ty này. |
| Nhân viên tự phục vụ | Nhân viên tự xem hồ sơ, gửi đơn, chấm công, xem phiếu lương mà không qua HR. |
| Đơn từ | Yêu cầu nhân viên gửi để được duyệt (nghỉ phép và các loại đơn khác). |
| Luồng phê duyệt | Chuỗi bước duyệt một loại đơn, cấu hình được theo công ty; bước có thể kèm điều kiện trên trường số hoặc trường lựa chọn của đơn — không thoả thì bỏ qua (BR-10). |
| Loại đơn | Một kiểu đơn từ của công ty (nghỉ phép năm, làm thêm giờ…): tên, các trường và luồng phê duyệt. Loại đơn mẫu (BR-09) có sẵn ở mọi công ty, chỉ ngừng dùng được; HR tự tạo thêm loại khác. |
| Trường hệ thống | Trường của loại đơn mẫu mà phân hệ khác đọc (vd. "Số ngày nghỉ" để trừ phép): không xoá, không đổi kiểu. |
| Quản lý trực tiếp | Người duyệt đơn đầu tiên của một nhân viên, ghi trên hồ sơ; để trống thì trưởng đơn vị của nhân viên duyệt thay. |
| Trưởng đơn vị | Nhân viên đứng đầu một chi nhánh / phòng ban, ghi trên đơn vị. "Trưởng đơn vị cấp trên" = trưởng của đơn vị cha. |
| HR công ty (người duyệt) | Mọi tài khoản có quyền duyệt đơn phạm vi cả công ty trong công ty đó; một người duyệt là đủ. Nhận các bước không tìm được người duyệt. |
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
| Phạm vi dữ liệu | Phần dữ liệu một vai trò được thấy: bản thân · đơn vị (gồm đơn vị con) · công ty · toàn tập đoàn (BR-02). |
| Dữ liệu nhạy cảm | CCCD, số tài khoản, mã số thuế, số BHXH, lương — chỉ vai trò có quyền mới xem, mỗi lần xem được ghi nhật ký (BR-03, BR-20). |
| Kiêm nhiệm | Chức danh thứ hai của nhân viên ở đơn vị khác trong cùng công ty. |
| Quá trình công tác | Lịch sử đơn vị, công ty, chức danh của nhân viên theo ngày hiệu lực. |
| Uỷ quyền duyệt | Người duyệt giao quyền duyệt cho người khác trong một khoảng thời gian. |
| Quỹ phép | Số ngày phép năm được hưởng, tồn năm trước, đã dùng, còn lại của nhân viên. |
| Mã chấm công | Mã của nhân viên trên máy chấm công, dùng để ghép dữ liệu file. |
| Công chuẩn | Số ngày làm việc chuẩn của tháng = ngày trong tháng − nghỉ tuần − ngày lễ. |
| Chốt bảng công | Khoá bảng công của kỳ, không sửa được nữa trừ khi HR mở khoá kèm lý do. |
| Giấy tờ số hoá | File scan/ảnh của giấy tờ nhân viên (CCCD, bằng cấp, hợp đồng…) lưu trong hồ sơ, phân theo loại giấy tờ. |
| Kho tài liệu công ty | Cây thư mục tài liệu chung (quy chế, biểu mẫu, quyết định), phân quyền theo thư mục, có phiên bản. |
| Phiên bản tài liệu | Mỗi lần tải lên file cùng tên trong cùng thư mục; bản cũ vẫn xem/khôi phục được. |
| Bảng công thức lương | Danh sách khoản lương và công thức của từng công ty, lưu dạng cây JSON, có phiên bản. |
| Khoản lương | Một dòng trên phiếu lương: thu nhập chịu thuế, không chịu thuế, hoặc khấu trừ. |
| Kỳ lương | Lần tính lương một tháng của một công ty: Nháp → Chờ duyệt → Đã duyệt → Đã chốt. |
| File chi lương | File Excel gửi ngân hàng để chuyển lương. |
| Tem tài sản | Nhãn in khổ A4 dán lên tài sản: QR trỏ tới trang tài sản trên hệ thống, mã và tên ngắn. |
| Người giữ tài sản | Nhân viên đang giữ tài sản, hoặc vị trí (đơn vị + ghi chú) nơi đặt tài sản dùng chung. Bản đầu không có biên bản tài sản. |
| Kiểm kê | Đợt đối chiếu tài sản thực tế với danh mục (giai đoạn 2). |
| Tạm ứng mua sắm | Tiền công ty ứng trước cho nhân viên đi mua đồ dùng chung (văn phòng phẩm, đồ sinh hoạt, giấy tờ, thiết bị); đề nghị đi luồng duyệt đơn. |
| Quyết toán tạm ứng | Kê các khoản đã mua kèm chứng từ để đóng khoản tạm ứng; chênh lệch dương thì nhân viên hoàn lại, âm thì công ty chi bù. |
| Sổ công văn | Sổ đến hoặc sổ đi theo năm, cấp số liên tục cho công văn. |
| Checklist tiếp nhận / nghỉ việc | Danh sách việc phải làm khi nhân viên vào làm hoặc nghỉ việc, có người phụ trách và hạn. |
| Mã nhân viên | Mã duy nhất trong công ty = tiền tố của công ty + 5 chữ số tăng dần (vd. PIG00001); cấp khi tạo hồ sơ, không sửa được. |
| Quyền thao tác | Việc được làm trên một chức năng (xem, tạo, sửa…) trong một công ty, do vai trò mang lại. |
| Che dữ liệu | Hiện dữ liệu nhạy cảm dạng `****1234` cho người không có quyền xem đầy đủ. |
| Nhật ký truy cập | Bản ghi không sửa, không xoá được về mỗi lần xem đầy đủ dữ liệu nhạy cảm và mỗi lần tạo/sửa hồ sơ: ai, lúc nào, trường nào (không lưu giá trị). |
| Liên kết tài khoản – hồ sơ | Gắn tài khoản đăng nhập với hồ sơ nhân viên có cùng email, để nhân viên xem "Hồ sơ của tôi". Đã gắn thì không tự chuyển sang hồ sơ khác. |
