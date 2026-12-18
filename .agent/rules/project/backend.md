# Backend rules — HRM-PIG (Java 21, Spring Boot 3, Spring Modulith)
<!-- Project rules override .agent/rules/stack/spring.md where they differ (project > stack > core). Source: ADR-0002…0011, SOLUTION.md. -->

## 1. Layers & modules (ADR-0010) — overrides the `api/application/domain/infrastructure` line in spring.md
- Per module: `XxxFacade` + `dto/` + `event/` (public) · `internal/{controller,service,repository,entity,dto}` (plain Java `*Mapper` helpers live in `internal/service/`, `ADR-0026`).
- One direction: controller → service → repository. Controller: no repository, no entity, no business logic.
- Other modules call only `XxxFacade` (constructor injection) and use its `dto/`/`event/`. Facade returns DTOs; `XxxFacadeImpl` only delegates.
- Cross-module writes go through events (`@ApplicationModuleListener`, ADR-0005), not chained facade calls inside one transaction.
- Hard rules (payroll formula, timesheet calculation, approval routing) live in `service/<topic>/` as plain classes with unit tests.

## 2. Tenancy & access (ADR-0003, BR-01…BR-03)
- Every business entity extends `BaseEntity` (UUIDv7 `id`, `groupId`, `companyId`, `createdAt/By`, `updatedAt/By`, `@Version version`).
- `companyId` comes from `CurrentTenant`, never from a request body or path. Each transaction sets `app.company_id` for RLS.
- Every repository/integration test includes a **cross-company leak test** (company A cannot read or change company B data).
- Permissions: `@PreAuthorize` with constants per module (`EmployeePermissions.VIEW`); data scope (unit subtree) via `AccessPolicy`.
- Reading sensitive fields (CCCD, salary, bank account, tax/BHXH numbers) calls `AuditFacade.record(...)` (BR-20).

- Crypto only via `shared/crypto` per ADR-0013 (Argon2id, AES-256-GCM, HMAC-SHA256, SHA-256 one-time tokens, JWT RS256); no `MD5`/`SHA1`/`Random` for secrets.

## 3. Transactions & concurrency
- `@Transactional` on public service methods; `readOnly = true` for queries. Never on controllers.
- No SMTP/MinIO/HTTP calls inside a DB transaction — publish an event and act after commit (job via `JobPublisher`).
- User-edited aggregates use optimistic locking (`@Version`) → `409 Conflict` with the current version.
- Pessimistic lock (`SELECT … FOR UPDATE`) only where SOLUTION §7b says so (letter numbering, payroll run close); room booking relies on the exclusion constraint.
- Background jobs are idempotent by `jobId`; imports are all-or-nothing per file.

## 4. API, validation & errors (kit-api, RFC 9457)
- Base path `/api/v1`; contract `docs/api/openapi.yaml` changes in the same PR as the controller.
- Paths are English REST resources: plural nouns, lowercase kebab-case, ids as `{id}` (`/employees/{id}`,
  `/companies/{companyId}/units`); an action that is not CRUD is a sub-resource noun/verb (`/units/{id}/move`,
  `/accounts/{id}/unlock`); never Vietnamese. The SPA uses the **same words** for its page URLs (frontend.md "URLs", TASK-056);
  links the backend sends (e-mails) point at those page URLs (`/activate?token=`).
- Request/response are Java `record`s with Bean Validation (`@Valid`) → `400` with field errors.
- Business rule violations throw `BusinessException(ErrorCode)` → `422`; `ErrorCode` enum per module (`EMP_CONTRACT_OVERLAP`, …) carries
  HTTP status + i18n key; `GlobalExceptionHandler` maps to `ProblemDetail` with `code` and `correlationId`. No stack traces to clients.
- Lists: `Pageable`, `size` ≤ 100, stable sort, response `PageResponse<T>`; filters are explicit query params.
- Plain Java `*Mapper` helpers in `internal/service/` (`ADR-0026`, no MapStruct); entities never serialised.

## 5. Data & types (docs/architecture/data-model.md)
- Money `BigDecimal` (scale 0 for VND, explicit `RoundingMode`); time `Instant` stored UTC, `LocalDate` for business dates;
  inject `Clock` (no `now()` in logic) so tests control time.
- JPA: `LAZY` by default, fetch join/entity graph for lists (no N+1), `open-in-view: false`, `ddl-auto: validate`; Flyway only.
- Finders return `Optional` for single results, never `null` collections.

## 6. Cache & Redis (ADR-0011)
- `@Cacheable(cacheNames = CacheNames.X)` / `@CacheEvict` or `CacheService` only; new cache = constant in `CacheNames` + entry in `app.cache.specs`.
- Cache DTOs, never entities or sensitive data; the write method evicts in the same method.
- No `RedisTemplate` outside `shared.cache`, `shared.redis` and session config.

## 7. Logging & observability
- SLF4J, structured JSON in non-local profiles; MDC `correlationId`, `companyId`, `userId` set by a filter.
- Never log PII, salary, tokens, passwords, file contents; INFO for business events, WARN for handled anomalies, ERROR with exception once.
- Actuator health/readiness; Micrometer timers on payroll run, import jobs, stream lag.

## 8. Tests & quality gates
- Naming: `XxxServiceTest` (JUnit 5 + Mockito + AssertJ), `XxxControllerTest` (`@WebMvcTest`), `XxxRepositoryIT` (`@DataJpaTest` +
  Testcontainers PostgreSQL), `@ApplicationModuleTest` per module, `ModularityTest`, `ArchitectureTest`.
- Every AC has a test; every bug fix starts with a failing test. Test names say the rule: `rejects_leave_when_balance_insufficient`.
- Coverage ≥ `coverage_min` (70%) overall (JaCoCo); `service/<topic>/` calculators (payroll, timesheet) ≥ 90% branches; payroll
  must match the reference dataset 100% (NFR-08).
- Tools: Spotless (palantir-java-format), Checkstyle, PMD, JaCoCo, OWASP dependency-check — via `kit-run format_check|lint|coverage|audit`.
