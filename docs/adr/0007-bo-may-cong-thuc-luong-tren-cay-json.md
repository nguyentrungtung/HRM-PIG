---
id: ADR-0007
title: Bộ máy công thức lương: biểu thức giới hạn trên cây JSON, tự viết
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0007: Bộ máy công thức lương: biểu thức giới hạn trên cây JSON, tự viết

## Context
G4 yêu cầu đổi cách tính lương bằng cây JSON (BRIEF câu 2, 20); phép toán giới hạn + − × ÷ min max round if (BR-26); phải chặn tham
chiếu vòng, chạy thử, có phiên bản; sai lương là rủi ro lớn (NFR-08). Công thức do HR nhập nên không được chạy được mã tuỳ ý.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **Tự viết bộ đánh giá biểu thức: parser công thức → cây JSON (AST) → đánh giá bằng `BigDecimal`, chỉ các toán tử/hàm cho phép** | An toàn tuyệt đối (không có lời gọi Java), kiểm được biến/vòng/kiểu, giải thích được từng bước | Phải viết và test parser (~vài trăm dòng) | Trung bình |
| Spring Expression Language (SpEL) | Có sẵn | Gọi được class Java → nguy cơ thực thi mã; khó giới hạn | Thấp nhưng rủi ro cao |
| Thư viện rule engine (Drools, JEXL) | Mạnh | Quá lớn so với nhu cầu; JEXL vẫn cần sandbox | Trung bình |

## Decision
Module payroll có bộ máy công thức riêng: công thức dạng chữ (`luong_co_ban / cong_chuan * cong_thuc_te`) được parse thành cây JSON
lưu cùng bảng công thức; đánh giá theo thứ tự topo của đồ thị phụ thuộc giữa các khoản (phát hiện vòng bằng DFS); số học `BigDecimal`
scale 4, làm tròn khi gọi `round` hoặc ở khoản cuối theo cấu hình (mặc định tới đồng, HALF_UP). Không có biến/hàm ngoài danh sách cho phép.

## Consequences
- Tích cực: an toàn, kiểm thử được bằng bảng dữ liệu; giải thích từng khoản trên phiếu chạy thử (FR-41).
- Tiêu cực: thêm hàm mới phải sửa code (có chủ ý).

## Enforcement
Test đơn vị theo bảng (công thức, biến → kết quả) + test thuộc tính: mọi cây hợp lệ đánh giá không ném ngoại lệ; bộ số liệu đối chiếu NFR-08.
