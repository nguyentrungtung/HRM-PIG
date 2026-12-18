---
id: ADR-0026
title: Gỡ MapStruct, dùng mapper Java thuần trong internal service
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-18
task: TASK-094
---
# ADR-0026: Gỡ MapStruct, dùng mapper Java thuần trong internal service

## Context
`ADR-0010` (2026-12-08) đề xuất dùng **MapStruct** (`internal/mapper/`, cấu hình `mapstruct-processor` với `-Amapstruct.unmappedTargetPolicy=ERROR`) để sinh code ánh xạ entity ↔ DTO lúc biên dịch. Sau khi hoàn tất M1 và M2 (17 module Spring Modulith), đo đạc thực tế ngày 2026-12-18 cho thấy:
- Không có bất kỳ lớp `@Mapper` hay `import org.mapstruct.*` nào trong `backend/src/` (0 lần sử dụng).
- Toàn bộ 8 lớp `*Mapper` đang vận hành (`AdvanceMapper`, `CorrespondenceMapper`, `EmployeeMapper`, `importing/EmployeeRowMapper`, `ChecklistResponseMapper`, `TemplateResponseMapper`, `RequestMapper`, `RequestTypeMapper`) đều là helper Java thuần đặt trong `internal/service/`, ánh xạ trực tiếp sang Java `record` DTO và đôi khi kết hợp tra cứu/format cục bộ.
- Việc giữ `org.mapstruct:mapstruct` và `mapstruct-processor` trong `backend/pom.xml` làm phát sinh phụ thuộc không dùng, chạy annotation processor vô ích ở mỗi lần biên dịch và gây lệch giữa quy ước tài liệu với thực tế mã nguồn.

ADR này **chỉ sửa đổi điều khoản MapStruct và thư mục `internal/mapper/`** trong `ADR-0010`. Mọi quy định còn lại của `ADR-0010` (phân lớp `controller → service → repository`, Facade công khai, `XxxFacadeImpl` chỉ uỷ quyền, lớp tính toán thuần trong `service/<chủ đề>/`, tên lớp và tầng kiểm thử) giữ nguyên hoàn toàn.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **Gỡ MapStruct, chuẩn hoá mapper Java thuần trong `internal/service/`** | Khớp 100% thực tế 17 module; bỏ hẳn annotation processor lúc `mvn compile`; dễ đọc, dễ debug, compiler Java kiểm tra đủ tham số `record` ngay khi khởi tạo; 0 thay đổi logic hiện hữu | Phải viết tường minh constructor của Java `record` (đã gọn nhờ Java 21 `record`) | Thấp |
| Giữ MapStruct và viết lại 8 `*Mapper` thành `@Mapper` interface | Đúng chữ nguyên bản `ADR-0010` | Phải viết lại code đang chạy ổn định, thêm mã sinh ẩn khó truy vết, không xử lý đẹp các mapper cần tra cứu nhãn phụ hoặc định dạng | Trung bình |
| Giữ `pom.xml` nguyên trạng, không dùng | Không cần sửa gì | Nợ phụ thuộc chết (`mapstruct` + processor), gây nhầm lẫn cho lập trình viên & agent khi tạo module mới | Thấp nhưng nợ kỹ thuật |

## Decision
Gỡ hoàn toàn phụ thuộc `org.mapstruct:mapstruct`, `org.mapstruct:mapstruct-processor` và các cờ `-Amapstruct.*` khỏi `backend/pom.xml`. Các ánh xạ entity ↔ DTO (Java `record`) được viết bằng Java thuần dạng phương thức tĩnh hoặc `@Component` package-private `XxxMapper` ngay trong `internal/service/` (hoặc `internal/service/<chủ đề>/`). Không tạo thư mục `internal/mapper/` và không trả `@Entity` trực tiếp từ controller.

## Consequences
- Tích cực: Giảm phụ thuộc build và bỏ annotation processing thừa; codebase và tài liệu kiến trúc (`.agent/rules/project/backend.md`, `.agent/context/ARCHITECTURE.md`, `docs/architecture/project-structure.md`, `docs/architecture/SOLUTION.md`) khớp nhau 100%.
- Tiêu cực: Khi DTO có nhiều trường phải truyền tường minh vào constructor `record`; rủi ro bỏ sót trường được trình biên dịch Java chặn tại thời điểm compile vì `record` không có constructor rỗng.
- Theo dõi: Sau khi người dùng chấp thuận (`kit-adr accept 0026`), các module mới tiếp tục theo chuẩn mapper Java thuần này.

## Enforcement
- `backend/pom.xml`: không khai báo `org.mapstruct` (kiểm tra tự động bằng `mvn -B compile` và `grep`).
- `ArchitectureTest` (ArchUnit): tiếp tục chặn controller chạm `..internal.entity..` hoặc `..internal.repository..` và bảo đảm `*Mapper` trong `..internal.service..` chỉ được dùng bởi controller/service.
- `ModularityTest`: tiếp tục kiểm tra ranh giới module Spring Modulith.
