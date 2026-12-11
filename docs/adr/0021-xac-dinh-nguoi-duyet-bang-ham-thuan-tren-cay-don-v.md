---
id: ADR-0021
title: Xác định người duyệt bằng hàm thuần trên cây đơn vị
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-11
task: TASK-026
---
# ADR-0021: Xác định người duyệt bằng hàm thuần trên cây đơn vị

## Context
BR-10 cần biết ai duyệt từng bước của một đơn: quản lý trực tiếp, trưởng đơn vị, trưởng đơn vị cấp trên, HR công ty hoặc một
người cụ thể; bước có điều kiện; người gửi không tự duyệt; không tìm được ai thì HR công ty. TASK-026 chốt thêm Q1–Q4 (quản lý
trực tiếp là trường riêng, trống thì trưởng đơn vị; trùng người gửi thì lên một cấp cây đơn vị; HR công ty = ai có
`REQUESTS:APPROVE` phạm vi công ty/tập đoàn; điều kiện so sánh giá trị người nhập điền). Màn "xem trước luồng" (TASK-026) và
gửi đơn thật (TASK-028) phải cho **cùng** kết quả. Dữ liệu nằm ở ba module khác (organization: cây và trưởng đơn vị; employee:
quản lý, trạng thái, tài khoản; identity: quyền duyệt), workflow chỉ được gọi qua Facade của chúng (ADR-0002).

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| A. Hàm thuần `ApproverResolver` trong workflow, đọc qua `OrganizationFacade.unitAncestry`, `EmployeeFacade.profile`, `IdentityFacade.companyApprovers`; không lưu gì | Một chỗ cho mọi luật; xem trước = gửi thật; unit test không cần DB; ranh giới module giữ nguyên | Mỗi lần gọi đọc lại dữ liệu (≤ 10 bước, vài truy vấn); TASK-028 phải chụp kết quả khi gửi | Thấp |
| B. Bảng "người duyệt mặc định" tính sẵn cho từng nhân viên, cập nhật khi đổi cây / quản lý / quyền | Đọc nhanh | Phải nghe sự kiện từ ba module để làm mới; dễ lệch; khó giải thích lý do (lên cấp, HR) | Cao |
| C. Bộ máy luật cấu hình được (rule engine / BPMN) | Linh hoạt | Quá sức nhu cầu (5 loại người duyệt, 1 điều kiện mỗi bước), thêm phụ thuộc và học | Cao |

## Decision
Chọn A: `workflow.internal.service.ApproverResolver` trả, cho từng bước, kết quả (`ASSIGNED` / `SKIPPED` / `UNASSIGNED`), lý do
(`NONE`, `CONDITION_NOT_MET`, `FROM_UNIT_HEAD`, `ESCALATED`, `NO_APPROVER`) và danh sách người duyệt. Người duyệt "dùng được" =
nhân viên đang làm, cùng công ty, có tài khoản. TASK-028 gọi đúng hàm này khi gửi và lưu kết quả vào đơn (đổi cấu hình sau đó
không đổi đơn đã gửi).

## Consequences
- Tốt: luật BR-10 nằm một chỗ, có unit test cho từng nhánh (`ApproverResolverTest`); màn xem trước giúp HR kiểm cấu hình.
- Tốt: trưởng đơn vị (`org_unit.head_employee_id`) và quản lý (`emp_employee.manager_id`) là dữ liệu thật trên hồ sơ, không
  suy từ vai trò.
- Chi phí: `head_employee_id` không có khoá ngoại sang `emp_employee` (khác module) — kiểm khi lưu qua SPI `UnitHeadDirectory`;
  nhân viên nghỉ việc vẫn có thể còn là trưởng đơn vị, resolver coi là "không dùng được" và chuyển HR.
- Theo sau: TASK-028 lưu luồng đã xác định vào đơn; khi có uỷ quyền (US-15) thì thêm bước thay người sau resolver.

## Enforcement
- `ModularityTest` (Spring Modulith): workflow chỉ phụ thuộc shared, audit, organization, identity, employee và chỉ qua API gốc.
- `ApproverResolverTest` (13 ca) và `RoutePreviewIntegrationTest` chạy trong `kit-run test` / CI.
- Review: luồng gửi đơn (TASK-028) phải gọi `ApproverResolver`, không tự tính người duyệt.
