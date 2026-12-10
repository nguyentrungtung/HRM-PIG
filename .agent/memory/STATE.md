# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-09 · **By:** agent

## Now
- Xong: TASK-009 (#9), TASK-046 (#10) đã merge. TASK-010 khung frontend → PR #11 chờ merge (kèm đổi ngân sách + gộp task).
- 2026-12-09: ngân sách size M = 2000 dòng (agent-kit 0.26: số lấy từ `.agent/project.yaml`, test tính 50%); 16 cặp task đã gộp (xem docs/plan/ROADMAP.md) → còn 20 task M1.

## Next up (ordered)
1. TASK-011 Runtime local + CI + client API sinh từ OpenAPI (đã gộp TASK-047) — sau khi #11 merge.
2. TASK-012 Đăng nhập xuyên suốt (+ Playwright/axe) → xong walking skeleton (hạn 31/12/2026).
3. TASK-013 Tổ chức + RLS (+ cây đơn vị).

## Open questions for the human
- File mẫu máy chấm công (TASK-035) · danh sách cột dữ liệu hiện có (TASK-021, TASK-043)
- Bộ số liệu lương đối chiếu + mẫu file chi lương ngân hàng (trước khi lập kế hoạch M2)

## Watch out
- Luật code: `.agent/rules/project/backend.md`, `frontend.md` (ghi đè stack). Mỗi task size M ≤ `size_loc_m` (2000) dòng — vượt thì hỏi người, không tự tách; plan → người chạy `kit-task plan-ok`.
- Công ty hiện ~100 người; hạ tầng đơn giản (ADR-0016): không giám sát (R-05), chỉ snapshot VPS (R-06). Repo đang public.
- Commit subject ≤ 100 ký tự. Hook guardrail chặn lệnh shell có tên file biến môi trường hoặc lệnh nâng quyền trong nội dung.
