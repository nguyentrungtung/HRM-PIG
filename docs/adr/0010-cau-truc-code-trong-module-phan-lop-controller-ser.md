---
id: ADR-0010
title: Cấu trúc code trong module: phân lớp controller → service → repository, gọi chéo module qua Facade
status: accepted
decided_by: "Tùng Nguyễn "
decided: 2026-12-08
date: 2026-12-08
task: TASK-004
---
# ADR-0010: Cấu trúc code trong module: phân lớp controller → service → repository, gọi chéo module qua Facade

## Context
ADR-0002 chọn modular monolith (Spring Modulith) và đề xuất hexagonal bên trong các module phức tạp. Người dùng (2026-12-08) yêu cầu
code bên trong mỗi module theo kiểu phân lớp quen thuộc của cộng đồng Spring: controller, service, repository, entity, DTO, mapper,
unit test. Lý do: đội dễ đọc, dễ tái sử dụng model và logic service, CodeGraph và công cụ khác dễ nhận biết. Gọi sang module khác
phải qua một lớp mặt tiền (Facade). ADR này thay câu "dùng hexagonal: domain không import Spring" trong ADR-0002. Phần còn lại của
ADR-0002 giữ nguyên.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **Phân lớp trong từng module (controller → service → repository) + Facade công khai ở gốc module** | Quen thuộc, nhiều tài liệu/mẫu; dễ sinh code, dễ review; ranh giới module vẫn được Spring Modulith kiểm | Logic nghiệp vụ dễ phình trong service → cần tách class tính toán thuần | Thấp |
| Hexagonal (domain / application / infrastructure, port–adapter) | Domain độc lập framework, test thuần | Nhiều lớp/giao diện hơn, lạ với đội, chậm cho mốc 3 tháng | Trung bình |
| Gọi thẳng service của module khác | Ít code nhất | Phá ranh giới, Spring Modulith báo lỗi, khó tách service sau này | Thấp nhưng nợ kỹ thuật |

## Decision
Mỗi module có bố cục cố định (ví dụ `employee`):
```
vn/hrmpig/employee/
  package-info.java            # @ApplicationModule(allowedDependencies = …) — khớp modules.md
  EmployeeFacade.java          # INTERFACE công khai duy nhất để module khác gọi đồng bộ
  dto/                         # @NamedInterface("dto"): record trao đổi giữa module (EmployeeSummaryDto, …)
  event/                       # @NamedInterface("event"): sự kiện công bố (EmployeeHired, …)
  internal/
    controller/                # @RestController; nhận XxxRequest (@Valid), trả XxxResponse; khớp docs/api/openapi.yaml
    service/                   # @Service, @Transactional; EmployeeFacadeImpl (chỉ uỷ quyền sang service)
    service/<chủ đề>/          # class tính toán thuần (không Spring) cho luật khó: công thức lương, tính công, định tuyến duyệt
    repository/                # Spring Data JPA (+ Specification cho lọc động)
    entity/                    # @Entity, kế thừa shared BaseEntity (id UUIDv7, group_id, company_id, cột audit, version)
    dto/                       # XxxRequest / XxxResponse của REST
    mapper/                    # MapStruct: entity ↔ dto
```
Luật:
1. Một chiều: controller → service → repository. Controller không dùng repository và không trả entity; entity không ra khỏi `internal/`.
2. Module khác chỉ inject `XxxFacade` (constructor injection) và dùng `dto/`, `event/` của module đó. Facade trả DTO, dùng cho đọc
   và kiểm tra đồng bộ (vd. `findSummary(id)`, `isActive(id)`); thay đổi dữ liệu chéo module ưu tiên sự kiện (ADR-0005).
3. `XxxFacadeImpl` không chứa logic, chỉ gọi service của chính module.
4. Service là class cụ thể (không bắt buộc interface + Impl); chỉ Facade là interface.
5. Dùng chung trong `shared`: `BaseEntity`, `PageResponse<T>`, `BusinessException` + `ErrorCode` → `GlobalExceptionHandler`
   (RFC 9457), cấu hình MapStruct chung, `CurrentTenant`.
6. Đặt tên: `XxxController`, `XxxService`, `XxxRepository`, `XxxFacade`/`XxxFacadeImpl`, `XxxRequest`/`XxxResponse`/`XxxDto`,
   `XxxMapper`, test `XxxServiceTest`, `XxxControllerTest`, `XxxRepositoryIT`.
7. Test theo lớp: service = JUnit 5 + Mockito (unit); controller = `@WebMvcTest`; repository = `@DataJpaTest` + Testcontainers
   PostgreSQL; cả module = `@ApplicationModuleTest`.

Thư viện thêm: **MapStruct** (sinh code mapping lúc biên dịch, không reflection, thay cho mapping tay lặp lại).

> **Sửa đổi (2026-12-18, `TASK-094`):** Điều khoản sử dụng MapStruct và thư mục `internal/mapper/` ở trên đã được gỡ bỏ tại `ADR-0026` (`accepted`, Tùng Nguyễn, 2026-12-18 — chuyển sang lớp mapper Java thuần trong `internal/service/`). Toàn bộ phần còn lại của `ADR-0010` (phân lớp `controller → service → repository`, gọi chéo qua `XxxFacade`, `XxxFacadeImpl` chỉ uỷ quyền) giữ nguyên hiệu lực.

## Consequences
- Tích cực: cấu trúc giống nhau ở 16 module → agent và người đều biết đặt file ở đâu; Facade là điểm nối duy nhất nên tách module
  thành service riêng sau này chỉ cần đổi cài đặt Facade (gọi HTTP).
- Tiêu cực: service lớn dần. Giảm bằng cách tách luật khó ra `service/<chủ đề>/` dạng class thuần có unit test riêng.
- Việc tiếp theo: task walking skeleton dựng `shared` (BaseEntity, lỗi, phân trang), module mẫu đủ các lớp, sửa `ArchitectureTest`
  theo luật dưới. Dùng Lombok cho entity hay không: quyết ở task walking skeleton.

## Enforcement
- `ModularityTest`: `ApplicationModules.verify()`, chặn module chạm `internal` của module khác.
- `ArchitectureTest` (ArchUnit): lớp `..internal.controller..` chỉ được dùng bởi không ai; `..internal.service..` chỉ được dùng
  bởi controller/service; `..internal.repository..` chỉ được dùng bởi service; controller không phụ thuộc `..internal.entity..` và
  `..internal.repository..`; class tên `*Facade` phải là interface ở package gốc module; không field injection.
