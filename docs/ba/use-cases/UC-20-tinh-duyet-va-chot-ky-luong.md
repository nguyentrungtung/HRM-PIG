---
id: UC-20
title: Tính, duyệt và chốt kỳ lương
status: draft               # draft | reviewed | approved
actors: HR, Lãnh đạo/Kế toán
priority: Must              # MoSCoW
milestone: M2
stories: [US-33, US-34, US-35]
rules: [BR-26, BR-27, BR-28, BR-29, BR-30]
updated: 2026-12-08
---
# UC-20 Tính, duyệt và chốt kỳ lương

| Field | Content |
|---|---|
| Goal | Chạy kỳ lương đúng, có kiểm soát (G4, mốc M2) |
| Primary actor | HR |
| Secondary actors / systems | Người duyệt kỳ lương |
| Trigger | Sau khi chốt bảng công tháng |
| Pre-conditions | Bảng công đã chốt; nhân viên có thông tin lương |
| Post-conditions (success) | Kỳ lương Đã chốt, phiếu lương phát hành |
| Post-conditions (failure) | Kỳ ở trạng thái Nháp |
| Business rules | BR-26, BR-27, BR-28, BR-29, BR-30 |
| Frequency / volume | Mỗi tháng/công ty; ≤ 5.000 nhân viên |

## Main flow
1. HR lập kỳ lương cho tháng
2. Hệ thống tính lương từng nhân viên
3. HR rà soát, nhập thưởng/khấu trừ khác, tính lại
4. HR trình duyệt; người duyệt duyệt qua luồng duyệt
5. HR chốt kỳ, phát phiếu lương, xuất file chi lương

## Alternative flows
- A1: mở lại kỳ đã chốt kèm lý do
- A2: xuất bảng lương chi tiết ra Excel

## Exception flows
- E1 (bước 1): bảng công chưa chốt → không cho lập
- E2 (bước 4): bị từ chối → về Nháp kèm lý do

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR lập kỳ lương cho tháng"]
  s --> n1
  n2["2. Hệ thống tính lương từng nhân viên"]
  n1 --> n2
  n3["3. HR rà soát, nhập thưởng/khấu trừ khác, tính lại"]
  n2 --> n3
  n4["4. HR trình duyệt, người duyệt duyệt qua luồng duyệt"]
  n3 --> n4
  n5["5. HR chốt kỳ, phát phiếu lương, xuất file chi lương"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 1): bảng công chưa chốt → không cho lập"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR lập kỳ lương cho tháng
  U->>FE: Hệ thống tính lương từng nhân viên
  U->>FE: HR rà soát, nhập thưởng/khấu trừ khác, tính lại
  U->>FE: HR trình duyệt, người duyệt duyệt qua luồng duyệt
  U->>FE: HR chốt kỳ, phát phiếu lương, xuất file chi lương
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
