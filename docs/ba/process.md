# Process — mốc M1

## As-is
Chưa có thông tin về cách công ty đang quản lý nhân sự, đơn từ và chấm công (Excel, giấy, phần mềm khác?) — xem BRIEF › Câu hỏi mở.
Không vẽ as-is để tránh đoán; bổ sung khi có câu trả lời.

## To-be 1 — Gửi và duyệt đơn (UC-08, UC-09; BR-10, BR-11, BR-12, BR-13, BR-19)
```mermaid
flowchart LR
  subgraph NV["Nhân viên"]
    n1([Cần nghỉ / giải trình / OT]) --> n2["Chọn loại đơn, nhập trường"]
    n9["Nhận kết quả"]
  end
  subgraph HT["Hệ thống"]
    h1{"Hợp lệ? quỹ phép, kỳ công chưa chốt"}
    h2["Xác định chuỗi người duyệt theo luồng + điều kiện"]
    h3["Giao bước, gửi thông báo"]
    h4{"Còn bước?"}
    h5["Đã duyệt: trừ quỹ phép nếu phép năm"]
    h6["Nhắc khi chờ quá N giờ"]
  end
  subgraph ND["Người duyệt / người được uỷ quyền"]
    d1{"Duyệt?"}
  end
  n2 --> h1
  h1 -- Không --> n2
  h1 -- Có --> h2 --> h3 --> d1
  h3 -.-> h6 -.-> d1
  d1 -- Duyệt --> h4
  d1 -- "Từ chối + lý do" --> n9
  h4 -- Có --> h3
  h4 -- Không --> h5 --> n9
  n9 --> e([Kết thúc])
```

| # | Actor | Input | Output | Rule |
|---|---|---|---|---|
| 1 | Nhân viên | Loại đơn, trường đơn | Đơn Chờ duyệt | BR-09, BR-13, BR-17 |
| 2 | Hệ thống | Luồng của loại đơn, cây tổ chức | Chuỗi người duyệt | BR-10, BR-12 |
| 3 | Người duyệt | Đơn | Duyệt / Từ chối | BR-11 |
| 4 | Hệ thống | Kết quả | Thông báo, trừ quỹ phép | BR-13, BR-19 |

## To-be 2 — Chấm công → bảng công tháng (UC-12, UC-13, UC-14; BR-14 … BR-18)
```mermaid
flowchart LR
  subgraph NV["Nhân viên"]
    a1["Chấm công web"] 
    a2["Gửi đơn giải trình khi thiếu"]
  end
  subgraph HR["HR công ty"]
    b1["Nhập file máy chấm công"]
    b2["Lập / tính lại bảng công"]
    b3{"Đủ dữ liệu?"}
    b4["Chốt bảng công"]
  end
  subgraph HT["Hệ thống"]
    c1{"Trong vùng cho phép?"}
    c2[("Lượt chấm công")]
    c3["Tính công: ca + lượt + đơn + nghỉ tuần + lễ"]
  end
  a1 --> c1
  c1 -- Có --> c2
  c1 -- Không --> a2
  b1 --> c2
  c2 --> b2 --> c3 --> b3
  b3 -- "Thiếu: nhắc nhân viên" --> a2 --> b2
  b3 -- Đủ --> b4 --> z([Đầu vào lương M2])
```

## Trạng thái đơn (BR-11)
```mermaid
stateDiagram-v2
  [*] --> ChoDuyet: gửi
  ChoDuyet --> DangDuyet: bước 1 duyệt, còn bước
  ChoDuyet --> DaDuyet: bước duy nhất duyệt
  DangDuyet --> DaDuyet: bước cuối duyệt
  ChoDuyet --> TuChoi: từ chối
  DangDuyet --> TuChoi: từ chối
  ChoDuyet --> DaHuy: người gửi huỷ
  DangDuyet --> DaHuy: người gửi huỷ
  DaDuyet --> DaHuy: yêu cầu huỷ được duyệt
  DaDuyet --> [*]
  TuChoi --> [*]
  DaHuy --> [*]
```
ChoDuyet = Chờ duyệt · DangDuyet = Đang duyệt · DaDuyet = Đã duyệt · TuChoi = Từ chối · DaHuy = Đã huỷ.

## Trạng thái bảng công (BR-17)
```mermaid
stateDiagram-v2
  [*] --> DangLap: lập bảng công
  DangLap --> DangLap: tính lại
  DangLap --> DaChot: HR chốt
  DaChot --> DangLap: HR mở khoá + lý do
```

## Trạng thái hợp đồng (BR-06)
```mermaid
stateDiagram-v2
  [*] --> HieuLuc: tới ngày bắt đầu
  HieuLuc --> SapHetHan: còn 30 ngày trở xuống
  SapHetHan --> HetHan: qua ngày kết thúc
  HieuLuc --> ChamDut: chấm dứt sớm
  SapHetHan --> ChamDut: chấm dứt sớm
  HetHan --> [*]
  ChamDut --> [*]
```

## To-be 3 — Kỳ lương (UC-19, UC-20, UC-21; BR-26 … BR-30)
```mermaid
flowchart LR
  subgraph HR["HR công ty"]
    p1["Chốt bảng công tháng"] --> p2["Lập kỳ lương"]
    p4["Rà soát, nhập thưởng/khấu trừ, tính lại"]
    p6["Chốt kỳ, xuất file chi lương"]
  end
  subgraph HT["Hệ thống"]
    p3["Tính lương: công thức + BH/thuế hiệu lực"]
    p7["Phát phiếu lương, báo nhân viên"]
  end
  subgraph ND["Người duyệt kỳ lương"]
    p5{"Duyệt?"}
  end
  subgraph NV["Nhân viên"]
    p8["Xem phiếu lương trong ứng dụng"]
  end
  p2 --> p3 --> p4 --> p5
  p5 -- "Từ chối + lý do" --> p4
  p5 -- Duyệt --> p6 --> p7 --> p8
```

## To-be 4 — Công văn đi (UC-26; BR-35)
```mermaid
flowchart LR
  subgraph NS["Người soạn"]
    c1["Tạo dự thảo"] --> c2["Trình ký"]
  end
  subgraph ND["Người duyệt"]
    c3{"Duyệt?"}
  end
  subgraph HT["Hệ thống"]
    c4["Cấp số đi kế tiếp của sổ"]
  end
  subgraph VT["Văn thư"]
    c5["Phát hành, đính kèm bản scan đã ký"]
  end
  c2 --> c3
  c3 -- Từ chối --> c1
  c3 -- Duyệt --> c4 --> c5
```

## Trạng thái kỳ lương (BR-29)
```mermaid
stateDiagram-v2
  [*] --> Nhap: lập kỳ
  Nhap --> ChoDuyet: trình duyệt
  ChoDuyet --> Nhap: từ chối
  ChoDuyet --> DaDuyet: duyệt xong
  DaDuyet --> DaChot: HR chốt
  DaChot --> Nhap: mở lại + lý do
```

## Trạng thái tài sản (BR-31; kiểm kê BR-32 để giai đoạn 2)
```mermaid
stateDiagram-v2
  [*] --> TrongKho: thêm vào danh mục
  TrongKho --> DangDung: giao người giữ / vị trí
  DangDung --> TrongKho: thu hồi, tình trạng tốt
  DangDung --> Hong: thu hồi, hỏng
  DangDung --> Mat: thu hồi, mất
  TrongKho --> Mat: báo mất
  Hong --> TrongKho: sửa xong
  TrongKho --> ThanhLy: thanh lý
  Hong --> ThanhLy: thanh lý
  ThanhLy --> [*]
  Mat --> [*]
```

## Trạng thái tạm ứng mua sắm (BR-45)
```mermaid
stateDiagram-v2
  [*] --> ChoDuyet: gửi đề nghị (đơn Tạm ứng mua sắm)
  ChoDuyet --> TuChoi: người duyệt từ chối
  ChoDuyet --> ChoChi: duyệt bước cuối
  ChoChi --> DaHuy: người đề nghị huỷ
  ChoChi --> DaChi: HR ghi đã chi
  DaChi --> ChoXacNhan: nộp quyết toán
  ChoXacNhan --> DaChi: HR trả về kèm lý do
  ChoXacNhan --> DaQuyetToan: HR xác nhận (đã nhận hoàn / đã chi bù)
  TuChoi --> [*]
  DaHuy --> [*]
  DaQuyetToan --> [*]
```

## Trạng thái công văn đến (BR-34)
```mermaid
stateDiagram-v2
  [*] --> Moi: đăng ký, cấp số đến
  Moi --> DangXuLy: chuyển xử lý
  DangXuLy --> HoanThanh: người xử lý hoàn thành
  HoanThanh --> [*]
```
