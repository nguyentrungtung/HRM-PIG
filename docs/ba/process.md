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
