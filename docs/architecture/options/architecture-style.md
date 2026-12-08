# Option analysis: kiểu kiến trúc backend

Context: đội ≤ 10 người, một máy chủ Docker Compose (SOLUTION §0 câu 1, 3 — ASSUMPTION), 15 miền nghiệp vụ, ≤ 500 người dùng đồng thời,
phải xong bản đầu trong 3 tháng; quality scenarios Q1–Q8 (SOLUTION §2). Điểm 1–5 (5 = tốt nhất).

| Criterion (weight) | A. Layered MVC một khối | B. Modular monolith (Spring Modulith) | C. Microservices |
|---|---|---|---|
| Đáp ứng Q1 hiệu năng, Q2 cao điểm chấm công (×3) | 4 | 4 | 4 |
| Q3 cách ly dữ liệu công ty, Q6 sửa luật an toàn — ranh giới rõ (×3) | 2 | 5 | 5 |
| Độ phức tạp / kỹ năng đội nhỏ, hạn 3 tháng (×2) | 5 | 4 | 1 |
| Chi phí hạ tầng / tháng (×2) | 5 | 5 | 2 |
| Vận hành on-prem bởi IT nội bộ (×1) | 5 | 5 | 1 |
| Khả năng tách dần / đảo ngược (×1) | 2 | 5 | 3 |
| **Weighted score** | **45** | **55** | **37** |

Cách tính: A = 4·3 + 2·3 + 5·2 + 5·2 + 5·1 + 2·1 = 45; B = 4·3 + 5·3 + 4·2 + 5·2 + 5·1 + 5·1 = 55; C = 4·3 + 5·3 + 1·2 + 2·2 + 1·1 + 3·1 = 37.

Recommendation: **B — modular monolith Spring Modulith**, cao nhất và không phức tạp hơn A quá nhiều. Đổi ý khi: có nhiều đội độc lập
hoặc một phần (vd. chấm công) cần scale riêng → tách module đó thành service theo ranh giới sẵn có. → ADR 0002
