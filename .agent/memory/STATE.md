# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-08 · **By:** agent

## Now
- TASK-004 SA xong → PR #4 (docs/TASK-004-sa-kien-truc-giai-phap-hrm-pig → develop), chờ người merge.
- ADR-0001…0009 accepted; ADR-0010…0013 proposed (người dùng đã đồng ý nội dung trong chat, chờ chạy `kit-adr accept`).
- Đăng nhập web: phiên Redis (ADR-0004) — CONFIRMED người dùng 2026-12-08; JWT RS256 chỉ cho API client khi cần (ADR-0013).

## Next up (ordered)
1. Người: `for n in 0010 0011 0012 0013; do .agent/scripts/kit-adr accept $n; done`, merge PR #4, rồi `kit-task merged TASK-004`.
2. TASK-005 kit-appsec (docs/security: THREAT-MODEL, PII-REGISTER theo Luật 91/2025, rate limit đăng nhập, rà ADR-0013).
3. TASK-006 kit-devops (docs/platform: Compose, CI, backup RTO 4h/RPO 15', giám sát, runbook xoay khoá). Độc lập với TASK-005.
4. kit-plan: walking skeleton (shared, identity, organization mẫu đủ lớp ADR-0010, cache ADR-0011, FE AntD+Tailwind) → lát cắt dọc M1.

## Open questions for the human
- Định dạng file máy chấm công · mẫu file chi lương ngân hàng · bộ số liệu lương đối chiếu (chặn payroll M2)
- Dữ liệu hiện có cần chuyển đổi (as-is) · ngày bắt đầu tính 3 tháng · bật branch protection GitHub

## Watch out
- Luật code: `.agent/rules/project/backend.md`, `frontend.md` ghi đè `stack/spring.md` (layer api/application/domain đã thay bằng ADR-0010).
- Commit subject ≤ 100 ký tự (hook chặn) — giữ message checkpoint ngắn.
- Cài dev dependency frontend lỗi ERESOLVE (chưa có app React) — xử lý ở task dựng khung frontend.
