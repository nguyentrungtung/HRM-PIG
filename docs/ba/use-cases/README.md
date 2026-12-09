# Use cases — mốc M1 + M2

```mermaid
flowchart LR
  QT(["Quản trị"])
  HR(["HR"])
  QL(["Quản lý"])
  NV(["Nhân viên"])
  LD(["Lãnh đạo tập đoàn"])
  subgraph SYS["HRM-PIG — mốc M1 + M2"]
    U01["UC-01 Quản lý cơ cấu tổ chức"]
    U02["UC-02 Quản lý hồ sơ nhân sự"]
    U03["UC-03 Nhập hồ sơ nhân sự từ Excel"]
    U04["UC-04 Quản lý hợp đồng lao động"]
    U05["UC-05 Quản lý vai trò và phân quyền"]
    U06["UC-06 Đăng nhập"]
    U07["UC-07 Cấu hình loại đơn và luồng phê duyệt"]
    U08["UC-08 Gửi đơn và theo dõi"]
    U09["UC-09 Duyệt đơn"]
    U10["UC-10 Đăng thông báo nội bộ"]
    U11["UC-11 Cấu hình ca làm, lịch làm việc và chính sách phép"]
    U12["UC-12 Chấm công trên web"]
    U13["UC-13 Nhập file máy chấm công"]
    U14["UC-14 Lập và chốt bảng công tháng"]
    U15["UC-15 Xem báo cáo nhân sự hợp nhất"]
    U16["UC-16 Quản lý giấy tờ số hoá trong hồ sơ nhân viên"]
    U17["UC-17 Kho tài liệu công ty"]
    U18["UC-18 Danh bạ nội bộ và sơ đồ tổ chức"]
    U19["UC-19 Cấu hình công thức lương"]
    U20["UC-20 Tính, duyệt và chốt kỳ lương"]
    U21["UC-21 Xem phiếu lương"]
    U22["UC-22 Quản lý danh mục tài sản và kiểm kê"]
    U23["UC-23 Cấp phát và thu hồi tài sản"]
    U24["UC-24 Đặt phòng họp"]
    U25["UC-25 Quản lý công văn đến"]
    U26["UC-26 Quản lý công văn đi"]
    U27["UC-27 Lịch và nhắc nhở"]
    U28["UC-28 Checklist tiếp nhận và nghỉ việc"]
    U29["UC-29 Bảng tổng quan HR"]
    U30["UC-30 Bảo mật tài khoản và phiên"]
    U31["UC-31 Tra cứu nhật ký truy cập"]
    U32["UC-32 Bút danh hoá và tra lại danh tính"]
    U33["UC-33 Nhập dữ liệu đầu kỳ"]
  end
  QT --- U01
  HR --- U01
  HR --- U02
  NV --- U02
  HR --- U03
  HR --- U04
  QT --- U05
  QT --- U06
  HR --- U06
  QL --- U06
  NV --- U06
  LD --- U06
  HR --- U07
  NV --- U08
  QL --- U09
  HR --- U09
  HR --- U10
  NV --- U10
  HR --- U11
  NV --- U12
  HR --- U13
  HR --- U14
  LD --- U15
  HR --- U16
  NV --- U16
  HR --- U17
  NV --- U17
  NV --- U18
  QL --- U18
  HR --- U18
  LD --- U18
  HR --- U19
  HR --- U20
  LD --- U20
  NV --- U21
  HR --- U22
  HR --- U23
  NV --- U23
  NV --- U24
  HR --- U25
  LD --- U25
  NV --- U26
  LD --- U26
  HR --- U27
  NV --- U27
  HR --- U28
  HR --- U29
  LD --- U29
  QL --- U29
  NV --- U30
  QT --- U30
  KT(["Kiểm toán"]) --- U31
  QT --- U31
  QTDL(["Quản trị dữ liệu"]) --- U32
  HR --- U33
```

| UC | Tên | Goal | Stories |
|---|---|---|---|
| UC-01 | [Quản lý cơ cấu tổ chức](UC-01-quan-ly-co-cau-to-chuc.md) | G1 | US-01 |
| UC-02 | [Quản lý hồ sơ nhân sự](UC-02-quan-ly-ho-so-nhan-su.md) | G1 | US-02, US-03, US-04, US-05 |
| UC-03 | [Nhập hồ sơ nhân sự từ Excel](UC-03-nhap-ho-so-nhan-su-tu-excel.md) | G1 | US-06 |
| UC-04 | [Quản lý hợp đồng lao động](UC-04-quan-ly-hop-dong-lao-dong.md) | G1 | US-07 |
| UC-05 | [Quản lý vai trò và phân quyền](UC-05-quan-ly-vai-tro-va-phan-quyen.md) | G6 | US-08, US-09 |
| UC-06 | [Đăng nhập](UC-06-dang-nhap.md) | G6 | US-10 |
| UC-07 | [Cấu hình loại đơn và luồng phê duyệt](UC-07-cau-hinh-loai-don-va-luong-phe-duyet.md) | G2 | US-11, US-12 |
| UC-08 | [Gửi đơn và theo dõi](UC-08-gui-don-va-theo-doi.md) | G2 | US-13 |
| UC-09 | [Duyệt đơn](UC-09-duyet-don.md) | G2 | US-14, US-15, US-16 |
| UC-10 | [Đăng thông báo nội bộ](UC-10-dang-thong-bao-noi-bo.md) | G2 | US-17 |
| UC-11 | [Cấu hình ca làm, lịch làm việc và chính sách phép](UC-11-cau-hinh-ca-lam-lich-lam-viec-va-chinh-sach-phep.md) | G3 | US-18, US-19 |
| UC-12 | [Chấm công trên web](UC-12-cham-cong-tren-web.md) | G3 | US-20 |
| UC-13 | [Nhập file máy chấm công](UC-13-nhap-file-may-cham-cong.md) | G3 | US-21 |
| UC-14 | [Lập và chốt bảng công tháng](UC-14-lap-va-chot-bang-cong-thang.md) | G3 | US-22 |
| UC-15 | [Xem báo cáo nhân sự hợp nhất](UC-15-xem-bao-cao-nhan-su-hop-nhat.md) | G1 | US-23 |

| UC-16 | [Quản lý giấy tờ số hoá trong hồ sơ nhân viên](UC-16-quan-ly-giay-to-so-hoa-trong-ho-so-nhan-vien.md) | G7 (M1) | US-24, US-25 |
| UC-17 | [Kho tài liệu công ty](UC-17-kho-tai-lieu-cong-ty.md) | G7 (M1) | US-26, US-27 |
| UC-18 | [Danh bạ nội bộ và sơ đồ tổ chức](UC-18-danh-ba-noi-bo-va-so-do-to-chuc.md) | G9 (M1) | US-28, US-29 |
| UC-19 | [Cấu hình công thức lương](UC-19-cau-hinh-cong-thuc-luong.md) | G4 (M2) | US-30, US-31, US-32 |
| UC-20 | [Tính, duyệt và chốt kỳ lương](UC-20-tinh-duyet-va-chot-ky-luong.md) | G4 (M2) | US-33, US-34, US-35 |
| UC-21 | [Xem phiếu lương](UC-21-xem-phieu-luong.md) | G4 (M2) | US-36 |
| UC-22 | [Quản lý danh mục tài sản và kiểm kê](UC-22-quan-ly-danh-muc-tai-san-va-kiem-ke.md) | G5 (M2) | US-37, US-38 |
| UC-23 | [Cấp phát và thu hồi tài sản](UC-23-cap-phat-va-thu-hoi-tai-san.md) | G5 (M2) | US-39 |
| UC-24 | [Đặt phòng họp](UC-24-dat-phong-hop.md) | G5 (M2) | US-40, US-41 |
| UC-25 | [Quản lý công văn đến](UC-25-quan-ly-cong-van-den.md) | G5 (M2) | US-42 |
| UC-26 | [Quản lý công văn đi](UC-26-quan-ly-cong-van-di.md) | G5 (M2) | US-43 |
| UC-27 | [Lịch và nhắc nhở](UC-27-lich-va-nhac-nho.md) | G8 (M2) | US-44, US-45 |
| UC-28 | [Checklist tiếp nhận và nghỉ việc](UC-28-checklist-tiep-nhan-va-nghi-viec.md) | G9 (M2) | US-46, US-47 |
| UC-29 | [Bảng tổng quan HR](UC-29-bang-tong-quan-hr.md) | G9 (M2) | US-48 |
| UC-30 | [Bảo mật tài khoản và phiên đăng nhập](UC-30-bao-mat-tai-khoan-va-phien-dang-nhap.md) | G6 (M1) | US-49, US-50 |
| UC-31 | [Tra cứu nhật ký truy cập](UC-31-tra-cuu-nhat-ky-truy-cap.md) | G6 (M1) | US-51 |
| UC-32 | [Bút danh hoá và tra lại danh tính](UC-32-but-danh-hoa-va-tra-lai-danh-tinh.md) | G6 (M2) | US-52 |
| UC-33 | [Nhập dữ liệu đầu kỳ](UC-33-nhap-du-lieu-dau-ky.md) | G1 (M1) | US-53 |
