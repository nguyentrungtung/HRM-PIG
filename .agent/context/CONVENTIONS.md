# Coding conventions — summary
<!-- One line per rule that matters, with the tool that enforces it. Full rules + rationale live in .agent/rules/. -->
<!-- kit-onboard fills "Observed in code" with what the codebase ACTUALLY does where it differs from the standard. -->

| Area | Rule | Source | Enforced by |
|---|---|---|---|
| Formatting | Community formatter of each stack, config in repo is law | `.agent/rules/stack/*.md` | `kit-run format_check` (pre-push, CI) |
| Lint / static analysis | Zero new warnings | `.agent/rules/stack/*.md` | `kit-run lint`, `kit-run typecheck` |
| Architecture | Layer/module boundaries | `.agent/rules/project/`, `docs/architecture/` | `kit-run arch` (ArchUnit / deptrac / dependency-cruiser / import-linter / NetArchTest) |
| Errors | No swallowed exceptions, Problem Details on HTTP | `.agent/rules/core/error-handling.md` | review, lint |
| Logging | Structured, no secrets/PII | `.agent/rules/core/logging.md` | security review |
| Tests | Every AC + every bug fix has a test | `.agent/rules/core/testing.md` | CI, coverage ≥ `coverage_min` |
| Security | OWASP baseline, no secrets in repo | `.agent/rules/core/security.md` | secrets scan, semgrep, trivy, audit |
| Database | Versioned, backward-compatible migrations | `.agent/rules/core/database.md` | review, migration tool |
| Commits & branches | Conventional Commits, `<type>/TASK-NNN-slug` | `.agent/rules/core/git-workflow.md` | commit-msg hook, CI guard |

## Project-specific (override stack rules)
| Area | Rule | Source | Enforced by |
|---|---|---|---|
| Backend layers | controller → service → repository trong module; gọi chéo qua `XxxFacade` | ADR-0010, `.agent/rules/project/backend.md` | ArchUnit + Spring Modulith (`kit-run arch`) |
| Tenancy | `companyId` từ `CurrentTenant`; test chống lọt dữ liệu mỗi repository | ADR-0003 | test tích hợp, review |
| Cache | Chỉ qua `shared/cache`; tên trong `CacheNames`, cấu hình `app.cache.*` | ADR-0011 | ArchUnit |
| Frontend styling | Ant Design cho component phức tạp, Tailwind cho bố cục + component tự viết, token một nguồn | ADR-0012, `.agent/rules/project/frontend.md` | ESLint, dependency-cruiser |

## Observed in code (differences from the standard)
- Backend (TASK-009): Spring Boot 4.2 (starter `spring-boot-starter-webmvc`, `@WebMvcTest` ở `org.springframework.boot.webmvc.test.autoconfigure`),
  Jackson 3. Định dạng google-java-format (thụt 2 dấu cách) qua Spotless; Checkstyle `google_checks`; PMD ruleset `backend/config/pmd-ruleset.xml`.
- Lỗi (TASK-046): ném `BusinessException(<Module>ErrorCode.X)`; mã có tiền tố module (vd. `COMMON_NOT_FOUND`) và là khoá i18n ở frontend;
  `GlobalExceptionHandler` trả RFC 9457 kèm `code`, `correlationId`. Entity kế thừa `BaseEntity`; danh sách trả `PageResponse<T>`.
- Cache: khai báo tên trong `CacheNames`, TTL/bật-tắt trong `app.cache.specs` (application.yml); không dùng Redis trực tiếp ngoài `shared`.
- Luật kiến trúc chạy bằng test: `ModularityTest` (Spring Modulith) và `ArchitectureTest` (ArchUnit, ADR-0010/0011/0013).
