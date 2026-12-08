# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-08 · **By:** agent

## Now
- Active task: TASK-001 Inception (docs) — charter xong, chờ người duyệt ADR-0001
- Branch: docs/TASK-001-inception-hrm-pig

## Next up (ordered)
1. Người duyệt ADR-0001 (stack): `.agent/scripts/kit-adr accept 0001` hoặc `reject`
2. kit-ba — use case, user story, quy tắc nghiệp vụ cho mốc M1 (G1, G2, G3, G6) rồi M2 (G4, G5)
3. kit-sa — kiểu kiến trúc, module, mô hình tách dữ liệu theo công ty, hàng đợi Redis Streams, ADR
4. kit-plan — walking skeleton trước, rồi các lát cắt dọc

## Open questions for the human
- Quy mô đội phát triển, tải thực tế (kit-sa) · định dạng file máy chấm công, loại đơn & bước duyệt, mẫu phiếu lương (kit-ba) · ngày bắt đầu tính 3 tháng

## Watch out
- `develop` local đã fast-forward lên commit cài kit (1c0e592); remote chỉ có `master` (README) — chưa push gì.
- Cài dev dependency frontend lỗi ERESOLVE (chưa có app React) — xử lý ở task dựng khung frontend.
