# Data model (logic) — mốc M1
<!-- Mô hình nghiệp vụ, không phải thiết kế vật lý: khoá, kiểu cột, index, cách tách theo công ty do kit-sa / kit-datamodel quyết. -->

```mermaid
erDiagram
  CONG_TY ||--o{ DON_VI : "gồm"
  DON_VI ||--o{ DON_VI : "đơn vị con"
  CONG_TY ||--o{ NHAN_VIEN : "sử dụng"
  NHAN_VIEN ||--o{ QUA_TRINH_CONG_TAC : "có"
  DON_VI ||--o{ QUA_TRINH_CONG_TAC : "tại"
  NHAN_VIEN ||--o{ HOP_DONG : "ký"
  CONG_TY ||--o{ TRUONG_TUY_CHINH : "khai báo"
  NHAN_VIEN ||--o| TAI_KHOAN : "đăng nhập bằng"
  TAI_KHOAN ||--o{ GAN_VAI_TRO : "được gán"
  VAI_TRO ||--o{ GAN_VAI_TRO : "dùng trong"
  VAI_TRO ||--o{ QUYEN_VAI_TRO : "gồm"
  CONG_TY ||--o{ LOAI_DON : "định nghĩa"
  LOAI_DON ||--o{ BUOC_DUYET : "luồng"
  LOAI_DON ||--o{ DON : "phân loại"
  NHAN_VIEN ||--o{ DON : "gửi"
  DON ||--o{ LUOT_DUYET : "lịch sử"
  NHAN_VIEN ||--o{ UY_QUYEN : "uỷ quyền"
  CONG_TY ||--o{ CHINH_SACH_PHEP : "áp dụng"
  NHAN_VIEN ||--o{ QUY_PHEP : "có"
  CONG_TY ||--o{ CA_LAM : "khai báo"
  CA_LAM ||--o{ GAN_CA : "gán"
  CONG_TY ||--o{ NGAY_LE : "lịch"
  NHAN_VIEN ||--o{ LUOT_CHAM_CONG : "chấm"
  CONG_TY ||--o{ BANG_CONG : "lập"
  BANG_CONG ||--o{ CONG_NGAY : "gồm"
  CONG_TY ||--o{ THONG_BAO : "đăng"
  TAI_KHOAN ||--o{ NHAT_KY_TRUY_CAP : "để lại"
  NHAN_VIEN ||--o{ GIAY_TO : "có"
  LOAI_GIAY_TO ||--o{ GIAY_TO : "phân loại"
  CONG_TY ||--o{ THU_MUC : "kho tài liệu"
  THU_MUC ||--o{ THU_MUC : "thư mục con"
  THU_MUC ||--o{ TAI_LIEU : "chứa"
  TAI_LIEU ||--o{ PHIEN_BAN : "có"
  CONG_TY ||--o{ BANG_CONG_THUC : "phiên bản"
  BANG_CONG_THUC ||--o{ KHOAN_LUONG : "gồm"
  CONG_TY ||--o{ BANG_BH_THUE : "hiệu lực"
  NHAN_VIEN ||--o{ THONG_TIN_LUONG : "theo ngày hiệu lực"
  CONG_TY ||--o{ KY_LUONG : "lập"
  KY_LUONG ||--o{ PHIEU_LUONG : "gồm"
  CONG_TY ||--o{ TAI_SAN : "sở hữu"
  TAI_SAN ||--o{ BIEN_BAN_TAI_SAN : "lịch sử"
  NHAN_VIEN ||--o{ BIEN_BAN_TAI_SAN : "nhận/trả"
  CONG_TY ||--o{ DOT_KIEM_KE : "mở"
  DOT_KIEM_KE ||--o{ KET_QUA_KIEM_KE : "ghi"
  CONG_TY ||--o{ PHONG_HOP : "có"
  PHONG_HOP ||--o{ DAT_PHONG : "được đặt"
  CONG_TY ||--o{ SO_CONG_VAN : "sổ theo năm"
  SO_CONG_VAN ||--o{ CONG_VAN : "ghi"
  CONG_TY ||--o{ SU_KIEN : "lịch"
  SU_KIEN ||--o{ NGUOI_THAM_DU : "mời"
  CONG_TY ||--o{ MAU_CHECKLIST : "định nghĩa"
  NHAN_VIEN ||--o{ CHECKLIST : "vào/nghỉ"
```

## Data dictionary
| Thực thể | Trường chính (bắt buộc *) | Quy tắc |
|---|---|---|
| CONG_TY | tên*, mã*, tiền tố mã nhân viên*, ngày nghỉ tuần*, N giờ nhắc duyệt | BR-01, BR-04, BR-15, BR-19 |
| DON_VI | tên*, mã* (duy nhất trong công ty), loại* (chi nhánh/phòng ban), đơn vị cha, trưởng đơn vị; với chi nhánh: danh sách IP, toạ độ + bán kính chấm công | BR-18, FR-02 |
| NHAN_VIEN | mã* (sinh tự động), họ tên*, ngày sinh*, giới tính*, CCCD* (nhạy cảm), SĐT*, email*, ngày vào làm*, mã chấm công, địa chỉ, MST (nhạy cảm), số BHXH (nhạy cảm), tài khoản ngân hàng (nhạy cảm), người phụ thuộc, học vấn, liên hệ khẩn cấp, file giấy tờ, giá trị trường tuỳ chỉnh, trạng thái (đang làm/nghỉ việc) | BR-03, BR-04, BR-07 |
| QUA_TRINH_CONG_TAC | nhân viên*, công ty*, đơn vị*, chức danh*, loại* (chính/kiêm nhiệm), từ ngày*, đến ngày | BR-05 |
| HOP_DONG | nhân viên*, số*, loại*, từ ngày*, đến ngày (bắt buộc nếu có thời hạn), file, ngày chấm dứt, lý do | BR-06 |
| TRUONG_TUY_CHINH | công ty*, tên*, kiểu*, lựa chọn, bắt buộc* | BR-07 |
| TAI_KHOAN | email*, nhân viên, trạng thái* (chờ kích hoạt/hoạt động/khoá), số lần sai liên tiếp | BR-04, FR-16 |
| VAI_TRO / QUYEN_VAI_TRO | tên*, phạm vi* (bản thân/đơn vị/công ty/tập đoàn); quyền = nhóm chức năng × hành động, cờ xem dữ liệu nhạy cảm | BR-02, BR-03 |
| GAN_VAI_TRO | tài khoản*, vai trò*, công ty/đơn vị gốc của phạm vi* | BR-02 |
| LOAI_DON | công ty*, tên*, danh sách trường (tên, kiểu, bắt buộc)*, trạng thái (dùng/ngừng), có trừ quỹ phép | BR-09 |
| BUOC_DUYET | loại đơn*, thứ tự*, kiểu người duyệt*, người cụ thể, điều kiện (trường, phép so sánh, giá trị) | BR-10 |
| DON | loại đơn*, người gửi*, giá trị các trường*, ngày áp dụng (từ–đến), trạng thái*, bước hiện tại | BR-11, BR-17 |
| LUOT_DUYET | đơn*, bước*, người duyệt*, người được uỷ quyền, hành động*, lý do, thời điểm* | BR-11, BR-12 |
| UY_QUYEN | người uỷ quyền*, người nhận*, từ*, đến* | BR-12 |
| CHINH_SACH_PHEP | công ty*, số ngày/năm*, ngày cộng mỗi mốc thâm niên*, số năm mỗi mốc*, cộng dồn theo tháng*, hạn dùng phép tồn* | BR-13 |
| QUY_PHEP | nhân viên*, năm*, được hưởng*, tồn năm trước*, đã dùng*, điều chỉnh + lý do | BR-13 |
| CA_LAM / GAN_CA | ca: tên*, giờ vào*, giờ ra*, nghỉ giữa ca, dung sai*; gán: ca*, đơn vị hoặc nhân viên*, từ*, đến | BR-14 |
| NGAY_LE | công ty*, ngày*, tên* | BR-15 |
| LUOT_CHAM_CONG | nhân viên*, thời điểm*, nguồn* (web/file), IP, vị trí | BR-16, BR-18 |
| BANG_CONG / CONG_NGAY | công ty*, kỳ*, trạng thái* (đang lập/đã chốt), công chuẩn*; từng ngày: nhân viên, ngày, ca, giờ vào, giờ ra, công, loại (làm/phép/lễ/nghỉ), phút muộn/sớm, cờ thiếu dữ liệu | BR-15, BR-16, BR-17 |
| THONG_BAO | công ty*, tiêu đề*, nội dung*, đính kèm, người nhận (công ty/đơn vị)*, đã đọc theo người | BR-19 |
| NHAT_KY_TRUY_CAP | tài khoản*, thời điểm*, hồ sơ*, trường, hành động* (xem nhạy cảm/sửa/mở khoá bảng công) | BR-20 |
| LOAI_GIAY_TO / GIAY_TO | loại: tên*, có hạn*, nhạy cảm*; giấy tờ: nhân viên*, loại*, file*, ngày cấp, ngày hết hạn, người tải*, thời điểm* | BR-22, BR-23 |
| THU_MUC / TAI_LIEU / PHIEN_BAN | thư mục: tên*, cha, quyền riêng (vai trò/đơn vị × Xem/Tải lên/Quản lý); tài liệu: tên*, thư mục*, phiên bản hiện tại*, trạng thái (dùng/thùng rác), ngày xoá; phiên bản: số*, file*, người tải*, thời điểm* | BR-22, BR-24 |
| BANG_CONG_THUC / KHOAN_LUONG | bảng: công ty*, phiên bản*, cây JSON*, người lưu*, thời điểm*; khoản: mã*, tên*, loại*, công thức*, thứ tự* | BR-26, BR-27 |
| BANG_BH_THUE | công ty*, loại bảng* (tỉ lệ BH, mức trần, biểu thuế, giảm trừ), hiệu lực từ*, dữ liệu* | BR-28 |
| THONG_TIN_LUONG | nhân viên*, hiệu lực từ*, lương cơ bản*, lương đóng BH*, phụ cấp, số người phụ thuộc*, tài khoản nhận lương — nhạy cảm | BR-03, BR-28 |
| KY_LUONG / PHIEU_LUONG | kỳ: công ty*, tháng*, trạng thái*, phiên bản công thức*, bảng BH/thuế dùng*; phiếu: nhân viên*, giá trị từng khoản*, thực lĩnh* — nhạy cảm | BR-29, BR-30 |
| LOAI_TAI_SAN / TAI_SAN / LICH_SU_TAI_SAN | loại: công ty*, tên*, tiền tố mã*; tài sản: mã*, tên*, loại*, serial, giá trị, ngày mua, nhà cung cấp, trạng thái*, người giữ (nhân viên) hoặc vị trí (đơn vị + ghi chú), ảnh, ghi chú, dòng quyết toán nguồn; lịch sử: tài sản*, hành động*, người giữ/vị trí, tình trạng, ngày*, người thao tác*, ghi chú — chỉ thêm | BR-31 |
| TAM_UNG / DONG_QUYET_TOAN | tạm ứng: mã*, công ty*, người đề nghị*, danh mục*, mục đích*, số đề nghị*, ngày cần tiền, đơn duyệt*, số đã chi, ngày chi, hình thức chi, người chi, hạn quyết toán, tổng quyết toán, chênh lệch, người xác nhận, lý do trả về, trạng thái*; dòng: tạm ứng*, nội dung*, ngày*, số tiền*, file chứng từ, lý do không có chứng từ, tài sản tạo ra | BR-45 |
| DOT_KIEM_KE / KET_QUA_KIEM_KE | đợt: đơn vị*, ngày*, trạng thái*; kết quả: tài sản, kết quả* (khớp/thiếu/thừa/sai tình trạng), ghi chú | BR-32 |
| PHONG_HOP / DAT_PHONG | phòng: tên*, sức chứa*, thiết bị, chi nhánh*, cần duyệt*; đặt: phòng*, người đặt*, từ*, đến*, tiêu đề*, trạng thái*, người tham dự | BR-33 |
| SO_CONG_VAN / CONG_VAN | sổ: loại* (đến/đi), năm*, số hiện tại*; công văn: số*, số/ký hiệu gốc, ngày*, nơi gửi/nhận*, trích yếu*, file*, người xử lý, ý kiến chỉ đạo, hạn, trạng thái* | BR-34, BR-35 |
| SU_KIEN / NGUOI_THAM_DU | tiêu đề*, thời gian*, lặp, loại* (công ty/cá nhân), nhắc trước (phút)*, phòng họp; người tham dự theo người/đơn vị | BR-36 |
| MAU_CHECKLIST / CHECKLIST | mẫu: loại*, danh sách việc (tên, người phụ trách, hạn ± ngày)*; checklist: nhân viên*, loại*, từng việc (trạng thái, người làm, lý do bỏ qua) | BR-37 |
| THIET_BI_DANG_NHAP | tài khoản*, mã thiết bị (băm)*, trình duyệt, lần đầu*, lần cuối*, IP cuối | BR-40 |
| BUT_DANH | mã PSN*, nhân viên*, giá trị định danh gốc (mã hoá)*, ngày bút danh hoá* | BR-43 |
| LO_NHAP_DAU_KY | công ty*, loại*, file*, người nhập*, thời điểm*, số dòng*, kết quả* | BR-44 |

Dữ liệu cá nhân (Luật 91/2025/QH15): toàn bộ NHAN_VIEN, HOP_DONG, LUOT_CHAM_CONG (IP, vị trí); nhạy cảm theo BR-03; thêm GIAY_TO loại nhạy cảm, THONG_TIN_LUONG, PHIEU_LUONG. Đăng ký dữ liệu cá nhân và căn cứ pháp lý: kit-appsec.
