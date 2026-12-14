# Requirements — mốc M1 + M2 (G1 … G9)
<!-- kit-ba (TASK-002). Câu chữ quy tắc chỉ nằm ở bảng Business rules; story/UC dẫn chiếu theo ID. Dòng có "CONFIRMED (người dùng, 2026-12-08):" chờ người xác nhận. -->

## Functional requirements (EARS Syntax)
| ID | Requirement (EARS) | Pattern | Priority (MoSCoW) | Goal | Stories |
|---|---|---|---|---|---|
| FR-01 | The system SHALL lưu cơ cấu tổ chức dạng cây nhiều cấp: công ty → chi nhánh → phòng ban. | Ubiquitous | Must | G1 | US-01 |
| FR-02 | IF người dùng xoá một đơn vị còn nhân viên hoặc còn đơn vị con, THEN the system SHALL từ chối và nêu lý do. | Unwanted | Must | G1 | US-01 |
| FR-03 | WHEN HR lưu hồ sơ nhân sự, the system SHALL kiểm tra trường bắt buộc và tính duy nhất (BR-04, BR-07) và sinh mã nhân viên. | Event-driven | Must | G1 | US-02 |
| FR-04 | WHERE công ty đã khai báo trường tuỳ chỉnh, the system SHALL hiển thị và kiểm tra các trường đó trên hồ sơ nhân sự của công ty. | Optional | Must | G1 | US-03 |
| FR-05 | WHEN HR điều chuyển nhân viên hoặc gán kiêm nhiệm, the system SHALL ghi quá trình công tác có ngày hiệu lực và giữ nguyên lịch sử (BR-05). | Event-driven | Must | G1 | US-04 |
| FR-06 | WHEN nhân viên mở mục "Hồ sơ của tôi", the system SHALL hiển thị hồ sơ, hợp đồng và quá trình công tác của chính nhân viên ở chế độ chỉ xem (BR-21). | Event-driven | Must | G6 | US-05 |
| FR-07 | WHEN HR tải lên file Excel theo mẫu, the system SHALL kiểm tra toàn bộ file trước khi ghi và chỉ nhập khi mọi dòng hợp lệ (BR-08). | Event-driven | Must | G1 | US-06 |
| FR-08 | IF file nhập có dòng lỗi, THEN the system SHALL không nhập dòng nào và trả báo cáo lỗi theo dòng, cột, lý do. | Unwanted | Must | G1 | US-06 |
| FR-09 | WHILE hợp đồng còn từ 30 ngày trở xuống tới ngày hết hạn, the system SHALL đánh dấu "Sắp hết hạn" và thông báo cho HR công ty (BR-06, BR-19). | State-driven | Must | G1 | US-07 |
| FR-10 | IF hợp đồng mới chồng thời gian với hợp đồng đang hiệu lực của cùng nhân viên, THEN the system SHALL từ chối lưu (BR-06). | Unwanted | Must | G1 | US-07 |
| FR-11 | WHEN quản trị lưu một vai trò, the system SHALL lưu tập quyền chức năng và phạm vi dữ liệu của vai trò (BR-02). | Event-driven | Must | G6 | US-08 |
| FR-12 | The system SHALL chỉ trả về và cho thao tác dữ liệu nằm trong phạm vi các vai trò của người dùng (BR-01, BR-02). | Ubiquitous | Must | G6 | US-08, US-09, US-23 |
| FR-13 | IF người dùng không có quyền "Xem dữ liệu nhạy cảm", THEN the system SHALL hiển thị trường nhạy cảm ở dạng che (BR-03). | Unwanted | Must | G6 | US-02, US-08 |
| FR-14 | WHEN người dùng xem giá trị trường nhạy cảm hoặc sửa hồ sơ nhân sự, the system SHALL ghi nhật ký truy cập (BR-20). | Event-driven | Must | G6 | US-02 |
| FR-15 | WHEN quản trị tạo tài khoản cho người dùng, the system SHALL gửi email kích hoạt để người dùng tự đặt mật khẩu. | Event-driven | Must | G6 | US-09 |
| FR-16 | IF đăng nhập sai mật khẩu 5 lần liên tiếp, THEN the system SHALL khoá đăng nhập của tài khoản trong một khoảng thời gian. CONFIRMED (người dùng, 2026-12-08): khoá 15 phút sau 5 lần sai liên tiếp; chính sách chi tiết do kit-appsec chốt. | Unwanted | Must | G6 | US-10 |
| FR-17 | WHEN HR lưu loại đơn, the system SHALL lưu danh sách trường của đơn theo kiểu đã chọn và luồng phê duyệt gắn với loại đơn (BR-09, BR-10). | Event-driven | Must | G2 | US-11, US-12 |
| FR-18 | WHEN nhân viên gửi đơn, the system SHALL xác định chuỗi người duyệt theo luồng và điều kiện của loại đơn và giao bước đầu tiên (BR-10). | Event-driven | Must | G2 | US-12, US-13 |
| FR-19 | IF không xác định được người duyệt của một bước, THEN the system SHALL giao bước đó cho HR công ty (BR-10). | Unwanted | Must | G2 | US-12 |
| FR-20 | WHEN người duyệt duyệt hoặc từ chối, the system SHALL chuyển đơn sang bước kế hoặc trạng thái cuối và thông báo cho người gửi (BR-11, BR-19). | Event-driven | Must | G2 | US-14 |
| FR-21 | WHILE một uỷ quyền duyệt còn hiệu lực, the system SHALL giao các bước duyệt mới của người uỷ quyền cho người được uỷ quyền (BR-12). | State-driven | Should | G2 | US-15 |
| FR-22 | WHEN một bước duyệt chờ quá N giờ cấu hình, the system SHALL gửi nhắc tới người duyệt của bước đó (BR-19). | Event-driven | Should | G2 | US-16 |
| FR-23 | WHEN HR đăng thông báo nội bộ, the system SHALL gửi tới người nhận đã chọn qua email và trong ứng dụng (BR-19). | Event-driven | Must | G2 | US-17 |
| FR-24 | WHEN đơn nghỉ phép năm được duyệt xong, the system SHALL trừ số ngày nghỉ vào quỹ phép của nhân viên (BR-13). | Event-driven | Must | G2 | US-14, US-18 |
| FR-25 | IF số ngày xin nghỉ phép năm vượt số phép còn lại, THEN the system SHALL không cho gửi đơn và hiển thị số phép còn lại (BR-13). | Unwanted | Must | G2 | US-13, US-18 |
| FR-26 | WHEN nhân viên bấm chấm công, the system SHALL ghi lượt chấm công nếu IP hoặc vị trí nằm trong vùng cho phép của chi nhánh (BR-18). | Event-driven | Must | G3 | US-20 |
| FR-27 | IF nhân viên chấm công ngoài vùng cho phép, THEN the system SHALL từ chối và hướng dẫn gửi đơn giải trình chấm công (BR-18). | Unwanted | Must | G3 | US-20 |
| FR-28 | WHEN HR nhập file của máy chấm công, the system SHALL ghép mã chấm công với nhân viên, ghi các lượt chấm công và báo các dòng không ghép được. | Event-driven | Must | G3 | US-21 |
| FR-29 | WHEN HR lập bảng công tháng, the system SHALL tính công từng ngày của từng nhân viên theo ca, lượt chấm công, đơn đã duyệt, ngày nghỉ tuần và ngày lễ (BR-14, BR-15, BR-16). | Event-driven | Must | G3 | US-19, US-22 |
| FR-30 | WHILE bảng công của kỳ đã chốt, the system SHALL không cho thêm/sửa lượt chấm công và không cho duyệt đơn có ngày thuộc kỳ đó cho tới khi HR mở khoá kèm lý do (BR-17). | State-driven | Must | G3 | US-22 |
| FR-31 | WHEN người có phạm vi toàn tập đoàn mở báo cáo hợp nhất, the system SHALL hiển thị số liệu nhân sự theo từng công ty và tổng tập đoàn (BR-01). | Event-driven | Must | G1 | US-23 |
| FR-32 | WHEN HR gán ca cho đơn vị hoặc nhân viên, the system SHALL áp dụng ca từ ngày hiệu lực, ưu tiên gán theo nhân viên (BR-14). | Event-driven | Must | G3 | US-19 |
| FR-33 | WHEN HR tải giấy tờ lên hồ sơ nhân viên, the system SHALL kiểm tra định dạng và dung lượng (BR-22) và lưu theo loại giấy tờ, ngày hết hạn nếu có. | Event-driven | Must | G7 | US-24 |
| FR-34 | IF file sai định dạng hoặc lớn hơn 200 MB, THEN the system SHALL từ chối và nêu lý do (BR-22). | Unwanted | Must | G7 | US-24, US-27 |
| FR-35 | WHILE giấy tờ còn từ 30 ngày trở xuống tới ngày hết hạn, the system SHALL đánh dấu "Sắp hết hạn" và thông báo HR công ty (BR-22). | State-driven | Must | G7 | US-25 |
| FR-36 | IF người dùng không có quyền với loại giấy tờ nhạy cảm, THEN the system SHALL không cho xem/tải và ẩn nội dung (BR-23). | Unwanted | Must | G7 | US-24 |
| FR-37 | The system SHALL chỉ hiển thị thư mục và tài liệu mà người dùng có quyền Xem theo quyền thư mục (BR-24). | Ubiquitous | Must | G7 | US-26 |
| FR-38 | WHEN người dùng tải lên file trùng tên trong cùng thư mục, the system SHALL tạo phiên bản mới và giữ các phiên bản cũ (BR-24). | Event-driven | Must | G7 | US-27 |
| FR-39 | WHEN người dùng mở danh bạ hoặc sơ đồ tổ chức, the system SHALL hiển thị nhân viên đang làm việc với các trường của BR-25. | Event-driven | Must | G9 | US-28, US-29 |
| FR-40 | WHEN HR lưu bảng công thức lương, the system SHALL kiểm tra cú pháp, biến, tham chiếu vòng và lưu thành phiên bản mới (BR-26). | Event-driven | Must | G4 | US-30 |
| FR-41 | WHEN HR chạy thử bảng công thức cho một nhân viên và một kỳ, the system SHALL hiển thị giá trị từng khoản cùng các biến đầu vào mà không lưu kết quả. | Event-driven | Must | G4 | US-31 |
| FR-42 | The system SHALL tính bảo hiểm và thuế TNCN theo bảng cấu hình có hiệu lực tại tháng của kỳ lương (BR-28). | Ubiquitous | Must | G4 | US-32, US-34 |
| FR-43 | IF bảng công của tháng chưa chốt, THEN the system SHALL không cho lập kỳ lương tháng đó (BR-29). | Unwanted | Must | G4 | US-34 |
| FR-44 | WHEN HR lập kỳ lương, the system SHALL tính lương mọi nhân viên của công ty theo bảng công đã chốt, thông tin lương nhân viên, bảng công thức và bảng bảo hiểm/thuế (BR-26 … BR-28). | Event-driven | Must | G4 | US-33, US-34 |
| FR-45 | WHEN kỳ lương được duyệt xong và HR chốt, the system SHALL khoá kỳ, phát phiếu lương và cho xuất file chi lương (BR-29, BR-30). | Event-driven | Must | G4 | US-35 |
| FR-46 | WHEN nhân viên mở "Phiếu lương", the system SHALL chỉ hiển thị phiếu lương các kỳ đã chốt của chính nhân viên (BR-30). | Event-driven | Must | G4 | US-36 |
| FR-47 | WHEN HR giao một tài sản cho nhân viên hoặc vị trí, the system SHALL chỉ chấp nhận tài sản Trong kho, ghi người giữ/vị trí, chuyển trạng thái sang Đang dùng và thêm một dòng lịch sử (BR-31). | Event-driven | Must | G5 | US-39 |
| FR-48 | WHEN HR thu hồi tài sản, the system SHALL bỏ người giữ/vị trí, chuyển trạng thái theo tình trạng thu hồi và thêm một dòng lịch sử (BR-31). | Event-driven | Must | G5 | US-39, US-47 |
| FR-49 | WHEN HR chốt đợt kiểm kê, the system SHALL cập nhật trạng thái tài sản theo kết quả kiểm kê (BR-32). Giai đoạn 2 (người dùng, 2026-12-13). | Event-driven | Won't | G5 | US-38 |
| FR-50 | IF lượt đặt phòng giao nhau về thời gian với lượt đặt khác của cùng phòng, THEN the system SHALL từ chối và gợi ý khung giờ trống (BR-33). | Unwanted | Must | G5 | US-40 |
| FR-51 | WHERE phòng họp có cờ "cần duyệt", the system SHALL đưa lượt đặt vào luồng duyệt và giữ chỗ trong lúc chờ (BR-33). | Optional | Should | G5 | US-41 |
| FR-52 | WHEN văn thư đăng ký công văn đến, the system SHALL cấp số đến theo sổ và năm và cho chuyển xử lý kèm ý kiến chỉ đạo, hạn xử lý (BR-34). | Event-driven | Must | G5 | US-42 |
| FR-53 | WHEN công văn đi được duyệt xong, the system SHALL cấp số đi tiếp theo của sổ trong năm, không trùng và không nhảy số (BR-35). | Event-driven | Must | G5 | US-43 |
| FR-54 | WHEN tới thời điểm nhắc của một sự kiện, the system SHALL gửi nhắc tới người tham dự qua email và trong ứng dụng (BR-36). | Event-driven | Must | G8 | US-44, US-45 |
| FR-55 | The system SHALL hiển thị trên lịch của người dùng các sự kiện tự động (phép đã duyệt, ngày lễ, sinh nhật, hạn hợp đồng/giấy tờ) theo đúng người được thấy của BR-36. | Ubiquitous | Must | G8 | US-45 |
| FR-56 | WHEN HR khai báo ngày nghỉ việc của nhân viên, the system SHALL tạo checklist nghỉ việc từ mẫu và liệt kê tài sản đang cấp để thu hồi (BR-37). | Event-driven | Must | G9 | US-46, US-47 |
| FR-57 | IF checklist nghỉ việc còn việc chưa hoàn thành và chưa được bỏ qua kèm lý do, THEN the system SHALL không cho đóng hồ sơ nghỉ việc (BR-37). | Unwanted | Must | G9 | US-47 |
| FR-58 | WHEN người dùng mở bảng tổng quan HR, the system SHALL hiển thị các chỉ số của BR-38 trong phạm vi quyền của người dùng. | Event-driven | Should | G9 | US-48 |
| FR-59 | WHEN người dùng đổi mật khẩu, the system SHALL yêu cầu mật khẩu hiện tại, kiểm mật khẩu mới theo BR-39 và kết thúc mọi phiên khác của người dùng. | Event-driven | Must | G6 | US-49 |
| FR-60 | WHEN người dùng đăng nhập thành công từ thiết bị chưa từng dùng, the system SHALL gửi email cảnh báo kèm thời điểm, IP, trình duyệt (BR-40). | Event-driven | Must | G6 | US-49 |
| FR-61 | WHEN người dùng mở danh sách phiên đăng nhập, the system SHALL liệt kê phiên đang hoạt động và cho đăng xuất từng phiên; quản trị thu hồi được mọi phiên của một tài khoản (BR-40). | Event-driven | Must | G6 | US-49 |
| FR-62 | WHEN ngày nghỉ việc có hiệu lực của nhân viên kết thúc, the system SHALL khoá tài khoản của nhân viên đó và kết thúc mọi phiên (BR-41). | Event-driven | Must | G6 | US-50 |
| FR-63 | WHEN Quản trị hoặc Kiểm toán tra cứu nhật ký truy cập, the system SHALL lọc theo người thao tác, hồ sơ, hành động, khoảng thời gian, cho xuất Excel và ghi nhật ký việc tra cứu/xuất (BR-42). | Event-driven | Should | G6 | US-51 |
| FR-64 | WHEN nhân viên đã nghỉ việc đủ số năm cấu hình của công ty, the system SHALL bút danh hoá các trường định danh và lưu giá trị gốc dạng mã hoá (BR-43). | Event-driven | Should | G6 | US-52 |
| FR-65 | IF người dùng không có vai trò Quản trị dữ liệu hoặc không nhập lý do, THEN the system SHALL từ chối tra lại danh tính (BR-43). | Unwanted | Should | G6 | US-52 |
| FR-66 | WHILE lượt chấm công thuộc kỳ công đã chốt quá 12 tháng, the system SHALL xoá IP và toạ độ của lượt đó, giữ giờ chấm công (BR-43). | State-driven | Should | G6 | US-52 |
| FR-67 | WHEN HR tải file dữ liệu đầu kỳ, the system SHALL kiểm toàn bộ file theo BR-44 trước khi ghi và không ghi dòng nào nếu có lỗi. | Event-driven | Must | G1 | US-53 |
| FR-68 | WHEN HR chọn các tài sản và bấm in tem, the system SHALL tạo trang in A4 gồm một tem mỗi tài sản với QR trỏ tới trang tài sản, mã và tên ngắn (BR-31). | Event-driven | Must | G5 | US-37 |
| FR-69 | WHEN đơn "Tạm ứng mua sắm" được duyệt xong, the system SHALL mở khoản tạm ứng ở trạng thái Chờ chi và báo HR công ty (BR-45). | Event-driven | Must | G5 | US-54 |
| FR-70 | WHEN HR ghi đã chi một khoản tạm ứng, the system SHALL chuyển khoản sang Đã chi, đặt hạn quyết toán theo cấu hình công ty và báo người đề nghị (BR-45). | Event-driven | Must | G5 | US-54 |
| FR-71 | IF dòng quyết toán không có chứng từ và không có lý do, THEN the system SHALL không cho nộp quyết toán và chỉ ra dòng lỗi (BR-45). | Unwanted | Must | G5 | US-55 |
| FR-72 | WHEN HR xác nhận quyết toán, the system SHALL tính chênh lệch (hoàn lại / chi bù), đóng khoản tạm ứng và khoá sửa (BR-45). | Event-driven | Must | G5 | US-55 |
| FR-73 | WHEN HR tạo tài sản từ một dòng quyết toán, the system SHALL điền sẵn tên, giá trị, ngày mua và liên kết tài sản với dòng đó (BR-31, BR-45). | Event-driven | Should | G5 | US-55 |

## Non-functional requirements
| ID | Category | Requirement | Measure |
|---|---|---|---|
| NFR-01 | Performance | Thao tác và trang thông thường với tối đa 500 người dùng đồng thời | p95 < 1 giây (BRIEF câu 11) |
| NFR-02 | Performance | Cao điểm chấm công đầu giờ | 5.000 lượt trong 15 phút, tỉ lệ lỗi < 1%, p95 < 1 giây (BRIEF câu 11) |
| NFR-03 | Security | Trường nhạy cảm (BR-03) được mã hoá khi lưu; kết nối qua HTTPS; mật khẩu chỉ lưu dạng băm một chiều | Kiểm bằng review + test: không đọc được giá trị nhạy cảm trực tiếp từ DB; thuật toán do kit-sa / kit-appsec chọn |
| NFR-04 | Privacy / Compliance | Nhật ký truy cập dữ liệu cá nhân theo Luật 91/2025/QH15 (BR-20) | Lưu ≥ 2 năm; 100% lần xem trường nhạy cảm có bản ghi |
| NFR-05 | Usability | Phân quyền đơn giản, dễ dùng (BRIEF câu 1); giao diện tiếng Việt, dựng sẵn i18n; web responsive | HR tạo một vai trò mới từ vai trò mẫu trong ≤ 5 phút không cần tài liệu; dùng được ở màn hình rộng ≥ 360 px |
| NFR-06 | Performance | Nhập hồ sơ nhân sự và file máy chấm công chạy nền, không khoá giao diện, có báo tiến độ | CONFIRMED (người dùng, 2026-12-08): file 5.000 dòng xử lý xong ≤ 2 phút |
| NFR-07 | Storage | File tài liệu, giấy tờ, biên bản, công văn lưu bền vững và được sao lưu cùng dữ liệu | Dung lượng dự kiến và nơi lưu: kit-sa hỏi; xem trước PDF/ảnh ≤ 20 MB mở trong p95 < 3 giây. CONFIRMED (người dùng, 2026-12-08): ngưỡng 3 giây cho xem trước file |
| NFR-08 | Correctness | Tính lương đúng với bộ số liệu đối chiếu | 100% khoản trong bộ ví dụ đối chiếu do HR cung cấp khớp tới đơn vị đồng |

## User stories
Mỗi story một file trong `docs/ba/stories/`; nhóm theo epic ở `story-map.md`.

- US-01 Dựng cây cơ cấu tổ chức — UC-01, E1 → `stories/US-01-dung-cay-co-cau-to-chuc.md`
- US-02 Tạo và cập nhật hồ sơ nhân sự — UC-02, E1 → `stories/US-02-tao-va-cap-nhat-ho-so-nhan-su.md`
- US-03 Khai báo trường tuỳ chỉnh cho hồ sơ — UC-02, E1 → `stories/US-03-khai-bao-truong-tuy-chinh-cho-ho-so.md`
- US-04 Điều chuyển và kiêm nhiệm — UC-02, E1 → `stories/US-04-dieu-chuyen-va-kiem-nhiem.md`
- US-05 Nhân viên xem hồ sơ của mình — UC-02, E1 → `stories/US-05-nhan-vien-xem-ho-so-cua-minh.md`
- US-06 Nhập hồ sơ nhân sự từ Excel — UC-03, E1 → `stories/US-06-nhap-ho-so-nhan-su-tu-excel.md`
- US-07 Quản lý hợp đồng và cảnh báo hết hạn — UC-04, E1 → `stories/US-07-quan-ly-hop-dong-va-canh-bao-het-han.md`
- US-08 Tạo vai trò và gán quyền — UC-05, E2 → `stories/US-08-tao-vai-tro-va-gan-quyen.md`
- US-09 Tạo tài khoản và gán vai trò — UC-05, E2 → `stories/US-09-tao-tai-khoan-va-gan-vai-tro.md`
- US-10 Đăng nhập, đăng xuất, quên mật khẩu — UC-06, E2 → `stories/US-10-dang-nhap-dang-xuat-quen-mat-khau.md`
- US-11 Cấu hình loại đơn — UC-07, E3 → `stories/US-11-cau-hinh-loai-don.md`
- US-12 Cấu hình luồng phê duyệt có điều kiện — UC-07, E3 → `stories/US-12-cau-hinh-luong-phe-duyet-co-dieu-kien.md`
- US-13 Gửi đơn và theo dõi trạng thái — UC-08, E3 → `stories/US-13-gui-don-va-theo-doi-trang-thai.md`
- US-14 Duyệt hoặc từ chối đơn — UC-09, E3 → `stories/US-14-duyet-hoac-tu-choi-don.md`
- US-15 Uỷ quyền duyệt khi vắng — UC-09, E3 → `stories/US-15-uy-quyen-duyet-khi-vang.md`
- US-16 Nhắc đơn chờ duyệt quá hạn — UC-09, E3 → `stories/US-16-nhac-don-cho-duyet-qua-han.md`
- US-17 Đăng và nhận thông báo nội bộ — UC-10, E5 → `stories/US-17-dang-va-nhan-thong-bao-noi-bo.md`
- US-18 Chính sách phép năm và quỹ phép — UC-11, E4 → `stories/US-18-chinh-sach-phep-nam-va-quy-phep.md`
- US-19 Ca làm, ngày nghỉ tuần, ngày lễ và gán ca — UC-11, E4 → `stories/US-19-ca-lam-ngay-nghi-tuan-ngay-le-va-gan-ca.md`
- US-20 Chấm công trên web — UC-12, E4 → `stories/US-20-cham-cong-tren-web.md`
- US-21 Nhập file máy chấm công — UC-13, E4 → `stories/US-21-nhap-file-may-cham-cong.md`
- US-22 Lập, chốt và mở khoá bảng công tháng — UC-14, E4 → `stories/US-22-lap-chot-va-mo-khoa-bang-cong-thang.md`
- US-23 Báo cáo nhân sự hợp nhất — UC-15, E5 → `stories/US-23-bao-cao-nhan-su-hop-nhat.md`
- US-24 Tải và quản lý giấy tờ của nhân viên — UC-16, E6 → `stories/US-24-tai-va-quan-ly-giay-to-cua-nhan-vien.md`
- US-25 Nhắc giấy tờ sắp hết hạn — UC-16, E6 → `stories/US-25-nhac-giay-to-sap-het-han.md`
- US-26 Thư mục và phân quyền kho tài liệu công ty — UC-17, E6 → `stories/US-26-thu-muc-va-phan-quyen-kho-tai-lieu-cong-ty.md`
- US-27 Phiên bản và thùng rác tài liệu — UC-17, E6 → `stories/US-27-phien-ban-va-thung-rac-tai-lieu.md`
- US-28 Danh bạ nội bộ — UC-18, E6 → `stories/US-28-danh-ba-noi-bo.md`
- US-29 Sơ đồ tổ chức trực quan — UC-18, E6 → `stories/US-29-so-do-to-chuc-truc-quan.md`
- US-30 Cấu hình khoản lương và công thức — UC-19, E7 → `stories/US-30-cau-hinh-khoan-luong-va-cong-thuc.md`
- US-31 Chạy thử công thức lương — UC-19, E7 → `stories/US-31-chay-thu-cong-thuc-luong.md`
- US-32 Bảng bảo hiểm và thuế TNCN theo ngày hiệu lực — UC-19, E7 → `stories/US-32-bang-bao-hiem-va-thue-tncn-theo-ngay-hieu-luc.md`
- US-33 Thông tin lương của nhân viên — UC-20, E7 → `stories/US-33-thong-tin-luong-cua-nhan-vien.md`
- US-34 Lập kỳ lương và rà soát — UC-20, E7 → `stories/US-34-lap-ky-luong-va-ra-soat.md`
- US-35 Duyệt, chốt kỳ lương và xuất file chi lương — UC-20, E7 → `stories/US-35-duyet-chot-ky-luong-va-xuat-file-chi-luong.md`
- US-36 Nhân viên xem phiếu lương — UC-21, E7 → `stories/US-36-nhan-vien-xem-phieu-luong.md`
- US-37 Danh mục tài sản và in tem mã — UC-22, E8 → `stories/US-37-danh-muc-tai-san.md`
- US-38 Kiểm kê tài sản — UC-22, E8 → `stories/US-38-kiem-ke-tai-san.md`
- US-39 Giao và thu hồi tài sản (người giữ, lịch sử) — UC-23, E8 → `stories/US-39-cap-phat-va-thu-hoi-tai-san-co-bien-ban.md`
- US-40 Đặt phòng họp — UC-24, E9 → `stories/US-40-dat-phong-hop.md`
- US-41 Phòng họp cần duyệt — UC-24, E9 → `stories/US-41-phong-hop-can-duyet.md`
- US-42 Công văn đến: đăng ký và chuyển xử lý — UC-25, E9 → `stories/US-42-cong-van-den-dang-ky-va-chuyen-xu-ly.md`
- US-43 Công văn đi: trình ký và cấp số — UC-26, E9 → `stories/US-43-cong-van-di-trinh-ky-va-cap-so.md`
- US-44 Lịch công ty và nhắc sự kiện — UC-27, E10 → `stories/US-44-lich-cong-ty-va-nhac-su-kien.md`
- US-45 Lịch cá nhân và sự kiện tự động — UC-27, E10 → `stories/US-45-lich-ca-nhan-va-su-kien-tu-dong.md`
- US-46 Mẫu checklist tiếp nhận và nghỉ việc — UC-28, E11 → `stories/US-46-mau-checklist-tiep-nhan-va-nghi-viec.md`
- US-47 Thực hiện checklist nghỉ việc và bàn giao tài sản — UC-28, E11 → `stories/US-47-thuc-hien-checklist-nghi-viec-va-ban-giao-tai-san.md`
- US-48 Bảng tổng quan HR — UC-29, E11 → `stories/US-48-bang-tong-quan-hr.md`
- US-49 Đổi mật khẩu và quản lý phiên đăng nhập — UC-30, E2 → `stories/US-49-doi-mat-khau-va-quan-ly-phien-dang-nhap.md`
- US-50 Tự khoá tài khoản khi nghỉ việc — UC-30, E2 → `stories/US-50-tu-khoa-tai-khoan-khi-nghi-viec.md`
- US-51 Xem nhật ký truy cập — UC-31, E2 → `stories/US-51-xem-nhat-ky-truy-cap.md`
- US-52 Bút danh hoá và tra lại danh tính — UC-32, E2 → `stories/US-52-but-danh-hoa-va-tra-lai-danh-tinh.md`
- US-53 Nhập dữ liệu đầu kỳ — UC-33, E1 → `stories/US-53-nhap-du-lieu-dau-ky.md`
- US-54 Đề nghị tạm ứng mua sắm và chi tiền — E12 → `stories/US-54-de-nghi-tam-ung-mua-sam-va-chi-tien.md`
- US-55 Quyết toán tạm ứng mua sắm — E12 → `stories/US-55-quyet-toan-tam-ung-mua-sam.md`

## Business rules
| ID | Rule |
|---|---|
| BR-01 | Mọi dữ liệu nghiệp vụ (nhân viên, hợp đồng, đơn, chấm công, bảng công, thông báo) thuộc đúng một công ty. Người dùng chỉ thấy và thao tác dữ liệu nằm trong phạm vi được gán; báo cáo hợp nhất chỉ dành cho vai trò có phạm vi toàn tập đoàn. |
| BR-02 | Vai trò = tập quyền chức năng (xem / tạo / sửa / xoá / duyệt theo từng nhóm chức năng) + một phạm vi dữ liệu: bản thân · đơn vị (gồm đơn vị con) · công ty · toàn tập đoàn. Mỗi tài khoản có **tối đa một vai trò trong mỗi công ty**; người làm cho nhiều công ty có một vai trò ở từng công ty, và quyền xét theo **công ty đang làm việc** chọn trên header (TASK-057, 2026-12-11). Hệ thống có sẵn 4 vai trò mẫu (Quản trị, HR, Quản lý, Nhân viên) để sửa hoặc tạo vai trò mới — không có ma trận quyền theo từng bản ghi hay từng trường ngoài BR-03. |
| BR-03 | Trường nhạy cảm: CCCD, số tài khoản ngân hàng, mã số thuế, số BHXH, lương. Chỉ vai trò có quyền "Xem dữ liệu nhạy cảm" mới thấy giá trị; người khác thấy dạng che (vd. ********1234). Mặc định quyền này chỉ có ở vai trò Quản trị và HR. |
| BR-04 | Mã nhân viên duy nhất trong công ty, sinh tự động = tiền tố của công ty + số tăng dần (tiền tố cấu hình). CCCD duy nhất trong toàn tập đoàn đối với hồ sơ đang làm việc. Email đăng nhập duy nhất trong toàn hệ thống. |
| BR-05 | Tại một thời điểm, nhân viên thuộc đúng 1 công ty và 1 đơn vị chính, với 1 chức danh chính. Điều chuyển (đơn vị, công ty, chức danh) tạo một bản ghi quá trình công tác có ngày hiệu lực; lịch sử không bị ghi đè. Kiêm nhiệm: thêm chức danh ở đơn vị khác trong CÙNG công ty, có ngày bắt đầu/kết thúc. |
| BR-06 | Loại hợp đồng: thử việc, xác định thời hạn, không xác định thời hạn. Hợp đồng có thời hạn bắt buộc có ngày kết thúc > ngày bắt đầu. Một nhân viên không có hai hợp đồng hiệu lực chồng ngày. Cảnh báo hết hạn từ 30 ngày trước ngày kết thúc. |
| BR-07 | Trường bắt buộc của hồ sơ: họ tên, ngày sinh, giới tính, CCCD, số điện thoại, email, ngày vào làm, công ty, đơn vị, chức danh. Trường tuỳ chọn: địa chỉ, mã số thuế, số BHXH, tài khoản ngân hàng, người phụ thuộc, học vấn, liên hệ khẩn cấp, file giấy tờ. HR mỗi công ty thêm được trường tuỳ chỉnh kiểu chữ / số / ngày / danh sách chọn, đánh dấu bắt buộc hay không. |
| BR-08 | Nhập hồ sơ từ Excel theo file mẫu: kiểm tra toàn bộ file theo BR-04, BR-07 trước khi ghi. CONFIRMED (người dùng, 2026-12-08): có bất kỳ dòng lỗi thì không nhập dòng nào, trả báo cáo lỗi theo dòng/cột để sửa rồi tải lại (all-or-nothing). |
| BR-09 | Loại đơn: bộ mẫu có sẵn (nghỉ phép năm, nghỉ không lương, nghỉ chế độ — ốm, thai sản, hiếu hỷ —, đi muộn/về sớm, giải trình chấm công, làm thêm giờ, công tác) + loại đơn HR tự định nghĩa với trường kiểu chữ / số / ngày / khoảng ngày / danh sách chọn / file đính kèm. Loại đơn thuộc một công ty; loại đơn đã có đơn phát sinh chỉ được ngừng dùng, không xoá. |
| BR-10 | Luồng phê duyệt gắn với loại đơn: dãy bước tuần tự; mỗi bước chỉ định người duyệt theo quan hệ (quản lý trực tiếp, trưởng đơn vị, trưởng đơn vị cấp trên, HR công ty) hoặc một người cụ thể. Bước có thể kèm điều kiện trên trường của đơn (vd. số ngày nghỉ > 3) — không thoả thì bỏ qua bước. Người gửi không tự duyệt đơn của mình: bước rơi vào chính người gửi thì chuyển lên người duyệt của bước kế. CONFIRMED (người dùng, 2026-12-08): không xác định được người duyệt (khuyết quản lý) thì bước đó chuyển cho HR công ty. CONFIRMED (Tùng Nguyễn, 2026-12-11, TASK-026): quản lý trực tiếp là trường riêng trên hồ sơ, trống thì trưởng đơn vị duyệt (Q1); người duyệt là chính người gửi thì lên một cấp trong cây đơn vị, hết cây thì HR công ty (Q2); "HR công ty" = mọi tài khoản có quyền duyệt đơn phạm vi công ty / tập đoàn, một người duyệt là đủ (Q3); điều kiện so sánh số do người nhập đơn điền (vd. số ngày nghỉ > 3), không tự tính (Q4). |
| BR-11 | CONFIRMED (người dùng, 2026-12-08): từ chối bắt buộc nhập lý do; một bước từ chối thì đơn kết thúc ở trạng thái Từ chối. Người gửi tự huỷ được đơn khi chưa duyệt xong; đơn đã duyệt muốn huỷ phải gửi yêu cầu huỷ và đi lại luồng duyệt của loại đơn. |
| BR-12 | Uỷ quyền duyệt: người duyệt chọn một người được uỷ quyền trong cùng công ty với khoảng thời gian từ–đến; trong khoảng đó đơn mới tới lượt người uỷ quyền sẽ giao cho người được uỷ quyền. Không uỷ quyền tiếp (không uỷ quyền chuỗi). |
| BR-13 | Chính sách phép năm cấu hình theo công ty, mặc định theo Bộ luật Lao động 2019: 12 ngày/năm, cộng 1 ngày cho mỗi 5 năm thâm niên; cộng dồn theo tháng làm việc; phép tồn chuyển sang năm sau dùng đến hạn cấu hình (mặc định 31/03). Nghỉ theo đơn vị nửa ngày. CONFIRMED (người dùng, 2026-12-08): quỹ phép chỉ bị trừ khi đơn nghỉ phép năm được duyệt xong; không cho gửi đơn vượt số phép còn lại (nghỉ không lương thì không giới hạn). |
| BR-14 | Ca làm: giờ bắt đầu, giờ kết thúc, giờ nghỉ giữa ca, dung sai đi muộn / về sớm (phút). Ca qua đêm thuộc về ngày bắt đầu ca. Gán ca theo đơn vị hoặc theo nhân viên, có ngày hiệu lực từ–đến; gán theo nhân viên ưu tiên hơn gán theo đơn vị. |
| BR-15 | Công chuẩn tháng = số ngày của tháng − ngày nghỉ hằng tuần (cấu hình thứ 7 / chủ nhật theo công ty) − ngày lễ (danh sách cấu hình theo năm). |
| BR-16 | CONFIRMED (người dùng, 2026-12-08): công một ngày — có cả giờ vào và giờ ra trong ca = 1 công, đi muộn/về sớm vượt dung sai chỉ ghi số phút vi phạm (không trừ công ở M1; khấu trừ tiền là việc của lương ở M2); thiếu giờ vào hoặc giờ ra mà không có đơn giải trình được duyệt = 0 công; ngày nghỉ có đơn được duyệt = công theo loại nghỉ; ngày lễ = công lễ. Nhiều lượt chấm trong ca: lượt đầu là giờ vào, lượt cuối là giờ ra. |
| BR-17 | HR chốt bảng công tháng của công ty. Sau khi chốt không thêm/sửa lượt chấm công và không duyệt đơn có ngày thuộc kỳ đó; muốn sửa, HR mở khoá kèm lý do bắt buộc (ghi nhật ký), sửa rồi chốt lại. |
| BR-18 | Chấm công trên web chỉ được ghi khi thiết bị ở trong vùng cho phép của chi nhánh nhân viên: địa chỉ IP thuộc danh sách mạng của chi nhánh, hoặc vị trí trong bán kính cấu hình quanh toạ độ văn phòng. Ngoài vùng thì từ chối; nhân viên dùng đơn giải trình chấm công. |
| BR-19 | Thông báo gửi qua email và trong ứng dụng khi: có đơn tới lượt duyệt; đơn được duyệt / bị từ chối; hợp đồng vào ngưỡng sắp hết hạn; HR đăng thông báo nội bộ (người nhận chọn theo công ty / đơn vị). Đơn chờ ở một bước quá N giờ (cấu hình theo công ty) thì nhắc người duyệt. |
| BR-20 | Mọi lần xem giá trị trường nhạy cảm (BR-03) và mọi lần sửa hồ sơ nhân sự được ghi nhật ký: ai, lúc nào, hồ sơ nào, trường nào, hành động. Nhật ký lưu tối thiểu 2 năm và không sửa/xoá được qua giao diện. |
| BR-21 | CONFIRMED (người dùng, 2026-12-08): nhân viên (tự phục vụ) chỉ xem hồ sơ, hợp đồng, quỹ phép, bảng công của chính mình; muốn sửa hồ sơ thì báo HR (không tự sửa ở M1). |
| BR-22 | File tải lên: PDF, ảnh (JPG, PNG, HEIC/HEIF, WEBP, GIF, BMP, TIFF), Office (DOC, DOCX, XLS, XLSX, PPT, PPTX, ODT, ODS, ODP, RTF), văn bản thuần (TXT, CSV), file nén (ZIP, RAR, 7Z); tối đa 200 MB/file (người dùng đổi 2026-12-14, TASK-063, ADR-0023); xem trước PDF, JPG, PNG, WEBP, GIF ngay trên web, loại khác tải về. Giấy tờ nhân viên được phân theo loại giấy tờ (danh mục cấu hình theo công ty, vd. CCCD, bằng cấp, chứng chỉ, hợp đồng scan, quyết định); loại có ngày hết hạn thì nhắc HR trước 30 ngày (BRIEF câu 15). |
| BR-23 | Quyền với giấy tờ trong hồ sơ nhân viên theo quyền với hồ sơ đó (BR-01, BR-02). Loại giấy tờ đánh dấu nhạy cảm (vd. CCCD scan, hợp đồng có ghi lương) chỉ người có quyền "Xem dữ liệu nhạy cảm" mới xem/tải (BR-03); mỗi lần xem/tải được ghi nhật ký (BR-20). |
| BR-24 | Kho tài liệu công ty: cây thư mục theo công ty; quyền theo thư mục gồm Xem · Tải lên · Quản lý, gán cho vai trò hoặc đơn vị; thư mục con kế thừa quyền thư mục cha trừ khi đặt riêng. Tải lên file trùng tên trong cùng thư mục tạo phiên bản mới, phiên bản cũ vẫn xem/khôi phục được. CONFIRMED (người dùng, 2026-12-08): xoá tài liệu đưa vào thùng rác, khôi phục được trong 30 ngày rồi mới xoá hẳn. |
| BR-25 | Danh bạ hiển thị: ảnh, họ tên, chức danh, đơn vị, công ty, email công việc, số điện thoại công việc; không hiển thị dữ liệu nhạy cảm hay thông tin cá nhân khác; nhân viên đã nghỉ việc không hiện. CONFIRMED (người dùng, 2026-12-08): danh bạ và sơ đồ tổ chức xem được trên toàn tập đoàn bởi mọi người dùng. |
| BR-26 | Khoản lương có loại: thu nhập chịu thuế · thu nhập không chịu thuế · khấu trừ. Công thức của khoản chỉ dùng biến hệ thống (lương cơ bản, lương đóng bảo hiểm, công thực tế, công chuẩn, công phép, công lễ, giờ làm thêm theo loại ngày, phụ cấp, số người phụ thuộc…) và khoản khác; phép toán: + − × ÷, min, max, round, if(điều kiện, a, b); không tham chiếu vòng. Bảng công thức lưu dạng cây JSON, có phiên bản; kỳ lương ghi lại phiên bản đã dùng (BRIEF câu 20). |
| BR-27 | Làm thêm giờ: hệ số cấu hình theo công ty, mặc định theo mức tối thiểu của Bộ luật Lao động 2019 — ngày thường 150%, ngày nghỉ hằng tuần 200%, ngày lễ 300%; giờ làm thêm lấy từ đơn làm thêm giờ đã duyệt. |
| BR-28 | Bảo hiểm và thuế: tỉ lệ BHXH/BHYT/BHTN của người lao động, mức trần lương đóng, biểu thuế TNCN luỹ tiến và mức giảm trừ gia cảnh (bản thân, người phụ thuộc) là các bảng cấu hình có ngày hiệu lực, không viết cứng trong code; kỳ lương dùng bảng hiệu lực tại tháng của kỳ. Lương đóng bảo hiểm khai báo riêng cho từng nhân viên (BRIEF câu 21). |
| BR-29 | Kỳ lương theo công ty và tháng; chỉ lập được khi bảng công tháng đó đã chốt (BR-17). Trạng thái: Nháp → Chờ duyệt (đi luồng duyệt) → Đã duyệt → Đã chốt; bị từ chối thì về Nháp. Sau khi chốt không sửa; mở lại phải nhập lý do (ghi nhật ký). Xuất file Excel chi lương cho ngân hàng khi đã chốt (BRIEF câu 22). |
| BR-30 | Phiếu lương chỉ hiển thị cho nhân viên sau khi kỳ lương chốt; nhân viên chỉ xem phiếu của chính mình trong ứng dụng; email chỉ báo đã có phiếu lương, không chứa con số. Lương là dữ liệu nhạy cảm (BR-03). |
| BR-31 | CONFIRMED (người dùng, 2026-12-13 — luồng đơn giản): tài sản có mã duy nhất trong công ty, tự sinh = tiền tố của loại tài sản + "-" + 4 chữ số tăng dần (sửa được, vẫn phải duy nhất); trạng thái Trong kho · Đang dùng · Hỏng · Mất · Thanh lý. Chỉ giao tài sản Trong kho; tại một thời điểm tài sản có tối đa một người giữ (nhân viên) hoặc một vị trí (đơn vị + ghi chú). Thanh lý chỉ khi không có người giữ. Giao, thu hồi, đổi trạng thái tạo một dòng lịch sử (ngày, người giữ/vị trí, tình trạng, người thao tác, ghi chú), không sửa, không xoá. Không biên bản, không cần nhân viên xác nhận. Tem in QR chứa đường dẫn trang tài sản; mở đường dẫn phải đăng nhập và có quyền xem tài sản của công ty đó. |
| BR-32 | Kiểm kê: HR mở đợt kiểm kê theo đơn vị; mỗi tài sản trong phạm vi ghi kết quả Khớp · Thiếu · Sai tình trạng; tài sản tìm thấy ngoài danh sách ghi là Thừa. Chốt đợt thì tài sản Thiếu chuyển Mất (nếu HR xác nhận) và tình trạng được cập nhật theo kết quả. |
| BR-33 | Đặt phòng họp: không cho hai lượt đặt cùng phòng giao nhau về thời gian (kể cả lượt đang chờ duyệt); đặt theo bước 15 phút; người đặt và người được mời nhận nhắc theo lịch (BR-36). Phòng có cờ "cần duyệt" đi luồng duyệt của M1. CONFIRMED (người dùng, 2026-12-08): lượt đang chờ duyệt vẫn giữ chỗ; đặt trước tối đa 90 ngày. |
| BR-34 | Công văn đến: số đến tự cấp theo sổ và năm; ghi số/ký hiệu gốc, ngày văn bản, ngày đến, nơi gửi, trích yếu, file scan. Người có quyền chuyển cho người xử lý kèm ý kiến chỉ đạo và hạn xử lý; trạng thái Mới → Đang xử lý → Hoàn thành; quá hạn thì nhắc người xử lý. |
| BR-35 | Công văn đi: soạn dự thảo → trình ký qua luồng duyệt → được duyệt thì cấp số đi tự động theo sổ và năm, số liên tục không trùng, không nhảy số (số chỉ cấp sau khi duyệt) → phát hành, đính kèm bản scan đã ký. Bị từ chối thì về dự thảo. |
| BR-36 | Lịch gồm: sự kiện công ty (HR tạo, mời theo công ty/đơn vị/người); sự kiện cá nhân và nhắc việc (chỉ người tạo thấy); sự kiện tự động: ngày nghỉ có đơn đã duyệt (bản thân và quản lý thấy), ngày lễ (mọi người trong công ty), sinh nhật, hạn hợp đồng và giấy tờ (HR thấy). Sự kiện lặp hằng ngày/tuần/tháng/năm; nhắc trước X phút qua email và trong ứng dụng (mặc định 15 phút). CONFIRMED (người dùng, 2026-12-08): sinh nhật hiển thị ngày/tháng (không năm sinh) cho mọi người trong công ty. |
| BR-37 | Checklist tiếp nhận / nghỉ việc: mẫu theo công ty, mỗi việc có người phụ trách (vai trò hoặc người cụ thể) và hạn tính theo ngày vào làm / ngày nghỉ việc. Checklist nghỉ việc tự liệt kê tài sản đang cấp cho nhân viên để thu hồi (BR-31). CONFIRMED (người dùng, 2026-12-08): hồ sơ nghỉ việc chỉ đóng được khi mọi việc hoàn thành, hoặc HR bỏ qua từng việc kèm lý do. |
| BR-38 | Bảng tổng quan HR chỉ tính trên dữ liệu trong phạm vi quyền của người xem (BR-01, BR-02): tổng nhân sự, vào/nghỉ trong tháng, tỉ lệ nghỉ việc, cơ cấu theo đơn vị/giới tính/loại hợp đồng, hợp đồng và giấy tờ sắp hết hạn, sinh nhật trong tháng, đơn đang chờ duyệt. |
| BR-39 | CONFIRMED (người dùng, 2026-12-09): mật khẩu theo NIST 800-63B (ADR-0014): 10–128 ký tự, không ép loại ký tự, chặn mật khẩu phổ biến/đã lộ, không ép đổi định kỳ; đổi mật khẩu phải nhập mật khẩu hiện tại; đổi xong kết thúc mọi phiên khác. |
| BR-40 | CONFIRMED (người dùng, 2026-12-09): đăng nhập thành công từ thiết bị chưa từng dùng → email cảnh báo (thời điểm, IP, trình duyệt). Người dùng xem phiên đang hoạt động và đăng xuất từ xa; quản trị thu hồi mọi phiên của một tài khoản. Bù cho việc chưa có MFA (R-01). |
| BR-41 | CONFIRMED (người dùng, 2026-12-09): tài khoản của nhân viên tự khoá khi hết ngày nghỉ việc có hiệu lực, mọi phiên bị kết thúc; huỷ quyết định nghỉ việc trước ngày đó thì không khoá. Người đã nghỉ cần phiếu lương cũ → HR xuất PDF gửi. |
| BR-42 | CONFIRMED (người dùng, 2026-12-09): nhật ký truy cập (BR-20) chỉ vai trò Quản trị và Kiểm toán (chỉ đọc) xem, trong phạm vi quyền; lọc theo người thao tác, hồ sơ, hành động, thời gian (tối đa 12 tháng mỗi lần); xuất Excel; việc xem/xuất nhật ký cũng được ghi nhật ký. |
| BR-43 | CONFIRMED (người dùng, 2026-12-09): lưu dữ liệu nhân sự vĩnh viễn; sau N năm nghỉ việc (mặc định 10, cấu hình theo công ty) bút danh hoá trường định danh (ADR-0015). Chỉ vai trò Quản trị dữ liệu tra lại danh tính, nhập lý do ≥ 10 ký tự, xem 5 phút, không xuất file, có nhật ký; một tài khoản không được giữ cùng lúc vai trò Quản trị hệ thống và Quản trị dữ liệu. Giấy tờ không bắt buộc của người nghỉ > 2 năm chỉ Quản trị dữ liệu xem. IP và toạ độ chấm công xoá sau 12 tháng kể từ chốt kỳ công. |
| BR-45 | CONFIRMED (người dùng, 2026-12-13): tạm ứng mua sắm cho việc chung của công ty (văn phòng phẩm, đồ sinh hoạt, giấy tờ/lệ phí, thiết bị, khác). Đề nghị đi luồng duyệt của loại đơn mẫu "Tạm ứng mua sắm" (điều kiện duyệt theo số tiền cấu hình được). Trạng thái: Chờ duyệt → Chờ chi → Đã chi → Chờ xác nhận quyết toán → Đã quyết toán; Từ chối; Đã huỷ (chỉ trước khi chi). HR công ty ghi đã chi (số tiền, ngày, tiền mặt/chuyển khoản); hạn quyết toán = ngày chi + số ngày cấu hình của công ty. Quyết toán gồm các dòng (nội dung, ngày, số tiền, chứng từ hoặc lý do không có); chênh lệch = đã chi − tổng dòng: dương thì nhân viên hoàn lại, âm thì công ty chi bù; HR trả về kèm lý do hoặc xác nhận (ghi đã nhận hoàn / đã chi bù) rồi khoá. Tiền VND số nguyên. Không quản lý tồn kho văn phòng phẩm (giai đoạn 2). |
| BR-44 | CONFIRMED (người dùng, 2026-12-09): dữ liệu đầu kỳ nhập bằng file Excel mẫu theo từng loại: hợp đồng đang hiệu lực, quỹ phép tồn tại ngày bắt đầu, thông tin lương hiện tại, tài sản đang cấp phát. Tham chiếu nhân viên theo mã nhân viên đã có; kiểm toàn bộ file trước khi ghi như BR-08; nhập lại cùng loại cập nhật theo khoá, không tạo trùng; quỹ phép ghi thành điều chỉnh lý do "Số dư đầu kỳ"; thông tin lương cần quyền nhạy cảm (BR-03); mỗi lần nhập ghi nhật ký. |

## Traceability
Goal → FR → US → AC → TASK → Test case: `RTM.md` (kit-plan điền TASK, kit-testcases điền test).
