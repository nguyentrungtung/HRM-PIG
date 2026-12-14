---
id: UC-16
title: Quản lý giấy tờ số hoá trong hồ sơ nhân viên
status: draft               # draft | reviewed | approved
actors: HR, Nhân viên
priority: Must              # MoSCoW
milestone: M1
stories: [US-24, US-25]
rules: [BR-22, BR-23, BR-20]
updated: 2026-12-08
---
# UC-16 Quản lý giấy tờ số hoá trong hồ sơ nhân viên

| Field | Content |
|---|---|
| Goal | Số hoá và tra cứu giấy tờ, hợp đồng scan của từng nhân viên (G7, mốc M1) |
| Primary actor | HR |
| Secondary actors / systems | Nhân viên (xem giấy tờ của mình) |
| Trigger | Tiếp nhận giấy tờ, ký hợp đồng, cập nhật bằng cấp |
| Pre-conditions | HR có quyền với hồ sơ |
| Post-conditions (success) | Giấy tờ lưu đúng loại, có hạn thì được nhắc |
| Post-conditions (failure) | Không lưu file |
| Business rules | BR-22, BR-23, BR-20 |
| Frequency / volume | Hằng ngày; vài file/nhân viên |

## Main flow
1. HR mở hồ sơ nhân viên, tab Giấy tờ
2. Chọn loại giấy tờ, kéo thả file, nhập ngày cấp/ngày hết hạn
3. Hệ thống kiểm tra định dạng, dung lượng và lưu
4. HR xem trước hoặc tải về

## Alternative flows
- A1: gắn file scan vào một hợp đồng cụ thể (tab Hợp đồng)
- A2: nhân viên xem giấy tờ của mình (chỉ xem)

## Exception flows
- E1 (bước 3): sai định dạng hoặc > 200 MB → từ chối
- E2: không có quyền với loại giấy tờ nhạy cảm → không thấy nội dung

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR mở hồ sơ nhân viên, tab Giấy tờ"]
  s --> n1
  n2["2. Chọn loại giấy tờ, kéo thả file, nhập ngày cấp/ngày hết hạn"]
  n1 --> n2
  n3["3. Hệ thống kiểm tra định dạng, dung lượng và lưu"]
  n2 --> n3
  n4["4. HR xem trước hoặc tải về"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 3): sai định dạng hoặc > 200 MB → từ chối"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR mở hồ sơ nhân viên, tab Giấy tờ
  U->>FE: Chọn loại giấy tờ, kéo thả file, nhập ngày cấp/ngày hết hạn
  U->>FE: Hệ thống kiểm tra định dạng, dung lượng và lưu
  U->>FE: HR xem trước hoặc tải về
  FE->>BE: gửi yêu cầu
  alt hợp lệ
    BE-->>FE: kết quả thành công
  else lỗi nghiệp vụ hoặc không đủ quyền
    BE-->>FE: lỗi kèm lý do
  end
  FE-->>U: hiển thị kết quả
```

## Open questions
- none (chi tiết kỹ thuật: kit-sa)
