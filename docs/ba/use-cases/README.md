# Use cases — mốc M1

```mermaid
flowchart LR
  QT(["Quản trị"])
  HR(["HR"])
  QL(["Quản lý"])
  NV(["Nhân viên"])
  LD(["Lãnh đạo tập đoàn"])
  subgraph SYS["HRM-PIG — mốc M1"]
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
