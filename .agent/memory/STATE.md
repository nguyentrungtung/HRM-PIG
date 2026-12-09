# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-09 · **By:** agent

## Now
- Tài liệu xong: BA (US-01…US-53), SA (ADR-0001…0016 accepted), AppSec (THREAT-MODEL, PII), DevOps (PLATFORM, sizing).
- TASK-008 kit-plan M1 → PR chờ người duyệt/merge. ROADMAP: docs/plan/ROADMAP.md (37 task TASK-009…TASK-045).

## Next up (ordered)
1. TASK-009 Khung backend Spring Modulith và TASK-010 Khung frontend — độc lập, chạy song song (`kit-task start TASK-NNN --worktree`).
2. TASK-011 Runtime local + CI (sau 009, 010).
3. TASK-012 Đăng nhập xuyên suốt (sau 009, 010) → xong walking skeleton (hạn 31/12/2026).

## Open questions for the human
- File mẫu máy chấm công (TASK-035) · danh sách cột dữ liệu hiện có (TASK-021, TASK-043)
- Bộ số liệu lương đối chiếu + mẫu file chi lương ngân hàng (trước khi lập kế hoạch M2)

## Watch out
- Luật code: `.agent/rules/project/backend.md`, `frontend.md` (ghi đè stack). Mỗi task size M ≤ 500 dòng; plan → người chạy `kit-task plan-ok`.
- Công ty hiện ~100 người; hạ tầng đơn giản (ADR-0016): không giám sát (R-05), chỉ snapshot VPS (R-06). Repo đang public.
- Commit subject ≤ 100 ký tự. Hook guardrail chặn lệnh shell có tên file biến môi trường hoặc lệnh nâng quyền trong nội dung.
