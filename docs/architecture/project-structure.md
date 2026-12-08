---
title: Project structure — backend + frontend + contracts
category: reference
status: draft
owner: kit-sa (TASK-004)
updated: 2026-12-08
---
# Project structure — backend + frontend + contracts
<!-- Owned by kit-sa (§5). The Full-stack Developer places every file by THIS document; a new top-level folder needs an update here.
     Fill it from the architecture style ADR and the stack skeletons (.agent/stack/<stack>/skeletons/[<framework>/]<style>.txt);
     `kit-new module <name> --component <path>` creates a module's folders from the same skeleton. -->

## 1. Repository layout
**Monorepo (separate backend + frontend apps)**
```
/
├── backend/                  # API — Java 21, Spring Boot 3, Maven; style: modular monolith (Spring Modulith, ADR-0002)
├── frontend/                 # Web UI — React + TypeScript + Vite + Ant Design (ADR-0009)
├── docs/
│   ├── api/openapi.yaml      # THE contract between backend and frontend (contract-first, kit-api)
│   ├── architecture/         # SOLUTION.md, this file, ui-design-system.md, data-model.md
│   └── ba/                   # requirements
├── openspec/                 # living specs + changes
├── deploy/ · infra/          # owned by DevOps
└── .agent/                   # kit: rules, tasks, scripts
```
## 2. Backend module layout
Skeleton: `.agent/stack/java-maven/skeletons/spring/modular.txt`; package gốc `vn.hrmpig` (CONFIRMED (người dùng, 2026-12-08): tên package).
```
backend/
  pom.xml
  src/main/java/vn/hrmpig/
    HrmApplication.java
    shared/                      # open module: tenancy context, RFC 9457 errors, time/money types
    shared/                      # open module: BaseEntity, PageResponse, BusinessException/ErrorCode + GlobalExceptionHandler (RFC 9457),
      cache/                     #   CacheNames, CacheProperties, CacheConfig, TenantCacheKeyGenerator, CacheService (ADR-0011)
      redis/                     #   RedisKeys, JobPublisher (Redis Streams, ADR-0005)
      tenancy/ · time/ · money/  #   CurrentTenant, tiện ích thời gian/tiền
    <module>/                    # PUBLIC (ADR-0010): XxxFacade (interface), dto/ và event/ (@NamedInterface) — module khác chỉ dùng phần này
      package-info.java          # @ApplicationModule(allowedDependencies = …) — khớp .agent/rules/project/modules.md
      XxxFacade.java
      dto/                       # record trao đổi giữa module
      event/                     # sự kiện công bố
      internal/
        controller/              # @RestController; XxxRequest (@Valid) → XxxResponse; khớp docs/api/openapi.yaml
        service/                 # @Service, @Transactional; XxxFacadeImpl chỉ uỷ quyền sang service
        service/<chủ đề>/        # class tính toán thuần cho luật khó (công thức lương, tính công, định tuyến duyệt)
        repository/              # Spring Data JPA
        entity/                  # @Entity kế thừa BaseEntity
        dto/                     # XxxRequest / XxxResponse
        mapper/                  # MapStruct entity ↔ dto
  src/main/resources/
    application.yml
    db/migration/                # Flyway: V<yyyyMMddHHmm>__<module>_<verb>_<detail>.sql; tables prefixed by module (emp_, wf_, …)
  src/test/java/vn/hrmpig/
    ModularityTest.java          # ApplicationModules.verify()
    ArchitectureTest.java        # ArchUnit (from .agent/stack/java-maven/snippets)
    <module>/                    # XxxServiceTest (JUnit 5 + Mockito), XxxControllerTest (@WebMvcTest), XxxRepositoryIT (@DataJpaTest +
                                 #   Testcontainers), @ApplicationModuleTest; Testcontainers PostgreSQL/Redis/MinIO cho tích hợp
```

## 3. Frontend feature layout (1 feature ↔ 1 backend module)
```
frontend/src/
  app/                       # bootstrap, router, providers, layout
  features/<module>/         # index.ts = public API of the feature
    api/                     # hooks calling the backend through the GENERATED client (shared/api) — no hand-written types
    components/              # every data view implements empty / loading / error / success (BA wireframes)
    pages/                   # route-level screens
    __tests__/
  shared/
    api/                     # generated from docs/api/openapi.yaml by `kit-run apigen` — never edited by hand
    ui/                      # design-system components (tokens from ui-design-system.md)
    lib/                     # framework-free helpers
```

## 4. Module ↔ feature map
| Backend module | Frontend feature | Main screens (US) | API tag in openapi.yaml |
|---|---|---|---|
| organization | organization | Cây tổ chức, danh bạ, sơ đồ (US-01, US-28, US-29) | organization |
| identity | identity | Đăng nhập, vai trò, người dùng (US-08…US-10) | identity |
| document | document | Giấy tờ, kho tài liệu (US-24…US-27) | document |
| employee | employee | Danh sách/hồ sơ, hợp đồng, nhập Excel, hồ sơ của tôi (US-02…US-07) | employee |
| workflow | workflow | Loại đơn, luồng duyệt, đơn của tôi, chờ tôi duyệt, uỷ quyền (US-11…US-16) | workflow |
| leave | leave | Chính sách phép, quỹ phép (US-18) | leave |
| attendance | attendance | Ca/lịch, chấm công, nhập file, bảng công (US-19…US-22) | attendance |
| payroll | payroll | Công thức, BH/thuế, kỳ lương, phiếu lương (US-30…US-36) | payroll |
| asset | asset | Tài sản, cấp phát, kiểm kê (US-37…US-39) | asset |
| onboarding | onboarding | Mẫu và checklist vào/nghỉ (US-46, US-47) | onboarding |
| calendar | calendar | Lịch, phòng họp (US-40, US-41, US-44, US-45) | calendar |
| correspondence | correspondence | Công văn đến/đi (US-42, US-43) | correspondence |
| notification | notification | Chuông thông báo, thông báo nội bộ (US-17) | notification |
| reporting | reporting | Báo cáo hợp nhất, tổng quan HR (US-23, US-48) | reporting |
| audit, shared | — | — (không có màn hình riêng ở bản đầu) | — |

## 5. Rules
- Dependency direction: `features/*` → `shared/*`; never `shared` → `features`; features talk only via `index.ts`.
- One vertical slice (task) touches: migration → entity/repository → service (+ Facade) → controller → `docs/api/openapi.yaml` → `kit-run apigen` →
  feature `api/` hook → component/page → tests at each level.
- Enforced by: backend `ModularityTest` (Spring Modulith) + `ArchitectureTest` (ArchUnit); frontend `frontend/.dependency-cruiser.cjs` (features chỉ import nhau qua `index.ts`, không import `shared` → `features`). Cả hai chạy trong `kit-run arch`.
