package vn.hrmpig.onboarding.internal.service;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.asset.AssetFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.onboarding.ChecklistStatus;
import vn.hrmpig.onboarding.internal.dto.AddChecklistItemRequest;
import vn.hrmpig.onboarding.internal.dto.AssignedItemResponse;
import vn.hrmpig.onboarding.internal.dto.ChecklistDetailResponse;
import vn.hrmpig.onboarding.internal.dto.ChecklistFilter;
import vn.hrmpig.onboarding.internal.dto.ChecklistSummaryResponse;
import vn.hrmpig.onboarding.internal.dto.CompleteChecklistItemRequest;
import vn.hrmpig.onboarding.internal.dto.SkipChecklistItemRequest;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;
import vn.hrmpig.onboarding.internal.entity.Checklist;
import vn.hrmpig.onboarding.internal.entity.ChecklistItem;
import vn.hrmpig.onboarding.internal.entity.ChecklistItemStatus;
import vn.hrmpig.onboarding.internal.entity.ItemSourceKind;
import vn.hrmpig.onboarding.internal.repository.ChecklistItemRepository;
import vn.hrmpig.onboarding.internal.repository.ChecklistRepository;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.PageResponse;

/** Querying, executing, skipping and closing employee onboarding/offboarding checklists. */
@Service
@SuppressWarnings("PMD.ExcessiveImports")
public class OnboardingChecklistService {

  static final int MAX_PAGE_SIZE = 100;

  private final ChecklistRepository checklists;
  private final ChecklistItemRepository items;
  private final OnboardingGuard guard;
  private final EmployeeFacade employees;
  private final IdentityFacade identity;
  private final AssetFacade assets;
  private final ChecklistResponseMapper mapper;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  OnboardingChecklistService(
      ChecklistRepository checklists,
      ChecklistItemRepository items,
      OnboardingGuard guard,
      EmployeeFacade employees,
      IdentityFacade identity,
      AssetFacade assets,
      ChecklistResponseMapper mapper,
      Clock clock) {
    this.checklists = checklists;
    this.items = items;
    this.guard = guard;
    this.employees = employees;
    this.identity = identity;
    this.assets = assets;
    this.mapper = mapper;
    this.clock = clock;
  }

  /** Paged checklists of a company, restricted to caller scope/assignments unless HR. */
  @Transactional(readOnly = true)
  public PageResponse<ChecklistSummaryResponse> list(
      UUID companyId, ChecklistFilter filter, int page, int size) {
    CallerAccess caller = guard.require(companyId, Action.VIEW);
    if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_INVALID_PAGE,
          "page >= 0 and 1 <= size <= " + MAX_PAGE_SIZE);
    }
    ChecklistFilter f =
        filter == null ? new ChecklistFilter(null, null, null, false, null) : filter;
    Page<Checklist> found =
        checklists.findAll(
            matching(companyId, f),
            PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"))));
    List<Checklist> visible = filterVisible(caller, found.getContent());
    List<UUID> ids = visible.stream().map(Checklist::getId).toList();
    List<ChecklistItem> loadedItems =
        ids.isEmpty() ? List.of() : items.findByChecklistIdInOrderByPositionAscIdAsc(ids);
    List<ChecklistSummaryResponse> content = mapper.toSummaries(visible, loadedItems);
    return new PageResponse<>(
        content,
        found.getNumber(),
        found.getSize(),
        found.getTotalElements(),
        found.getTotalPages());
  }

  /** Pending checklist items assigned to the caller (directly or via role) in {@code companyId}. */
  @Transactional(readOnly = true)
  public List<AssignedItemResponse> myPendingItems(UUID companyId) {
    CallerAccess caller = guard.require(companyId, Action.VIEW);
    OnboardingGuard.CallerAssignee assignee = guard.callerAssignee(caller, companyId);
    boolean hasRoles = !assignee.roleIds().isEmpty();
    if (assignee.employeeId() == null && !hasRoles) {
      return List.of();
    }
    List<ChecklistItem> pending =
        items.findMyPendingItems(
            companyId,
            ChecklistStatus.OPEN,
            ChecklistItemStatus.PENDING,
            assignee.employeeId() == null ? new UUID(0L, 0L) : assignee.employeeId(),
            hasRoles,
            hasRoles ? assignee.roleIds() : List.of(new UUID(0L, 0L)));
    if (pending.isEmpty()) {
      return List.of();
    }
    List<UUID> checklistIds =
        pending.stream().map(ChecklistItem::getChecklistId).distinct().toList();
    List<Checklist> parents = checklists.findAllById(checklistIds);
    return mapper.toAssignedItems(pending, parents);
  }

  /** Non-cancelled checklists for a specific employee, newest first. */
  @Transactional(readOnly = true)
  public List<ChecklistDetailResponse> forEmployee(UUID employeeId) {
    CallerAccess caller = guard.caller();
    EmployeeProfile subject = employees.profile(employeeId).orElse(null);
    List<Checklist> found =
        checklists.findByEmployeeIdAndStatusNotOrderByCreatedAtDesc(
            employeeId, ChecklistStatus.CANCELLED);
    if (found.isEmpty()) {
      return List.of();
    }
    List<ChecklistDetailResponse> out = new ArrayList<>();
    for (Checklist checklist : found) {
      List<ChecklistItem> checklistItems =
          items.findByChecklistIdOrderByPositionAscIdAsc(checklist.getId());
      if (guard.canViewChecklist(caller, checklist, checklistItems, subject)) {
        out.add(mapper.toDetail(caller, checklist, checklistItems));
      }
    }
    return out;
  }

  /** One checklist by id (404 across companies via RLS; 403 when unauthorized). */
  @Transactional(readOnly = true)
  public ChecklistDetailResponse get(UUID checklistId) {
    CallerAccess caller = guard.caller();
    Checklist checklist = findUnlocked(checklistId);
    List<ChecklistItem> checklistItems =
        items.findByChecklistIdOrderByPositionAscIdAsc(checklistId);
    EmployeeProfile subject = employees.profile(checklist.getEmployeeId()).orElse(null);
    if (!guard.canViewChecklist(caller, checklist, checklistItems, subject)) {
      throw new AccessDeniedException("Not allowed to view this checklist");
    }
    return mapper.toDetail(caller, checklist, checklistItems);
  }

  /** Adds an ad-hoc manual item to an open checklist (HR only). */
  @Transactional
  public ChecklistDetailResponse addItem(UUID checklistId, AddChecklistItemRequest request) {
    Checklist checklist = findLocked(checklistId);
    final CallerAccess caller = guard.require(checklist.getCompanyId(), Action.UPDATE);
    ensureOpen(checklist);
    OnboardingRules.validateAssignee(
        request.assigneeKind(), request.assigneeRoleId(), request.assigneeEmployeeId());
    verifyManualAssignee(checklist.getCompanyId(), request);
    List<ChecklistItem> current = items.findByChecklistIdOrderByPositionAscIdAsc(checklistId);
    if (current.size() >= OnboardingRules.MAX_ITEMS) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_TEMPLATE_INVALID,
          "Checklist exceeds " + OnboardingRules.MAX_ITEMS + " items");
    }
    int nextPos = current.stream().mapToInt(ChecklistItem::getPosition).max().orElse(-1) + 1;
    ChecklistItem created =
        request.assigneeKind() == AssigneeKind.ROLE
            ? ChecklistItem.forRole(
                checklist.getGroupId(),
                checklist.getCompanyId(),
                checklist.getId(),
                nextPos,
                ItemSourceKind.MANUAL,
                request.title().strip(),
                blankToNull(request.description()),
                request.assigneeRoleId(),
                null,
                null,
                request.dueDate())
            : ChecklistItem.forEmployee(
                checklist.getGroupId(),
                checklist.getCompanyId(),
                checklist.getId(),
                nextPos,
                ItemSourceKind.MANUAL,
                request.title().strip(),
                blankToNull(request.description()),
                request.assigneeEmployeeId(),
                null,
                null,
                request.dueDate());
    items.save(created);
    return mapper.toDetail(
        caller, checklist, items.findByChecklistIdOrderByPositionAscIdAsc(checklistId));
  }

  /** Marks an item done; for ASSET_RETURN items, reclaims the asset through {@link AssetFacade}. */
  @Transactional
  public ChecklistDetailResponse completeItem(
      UUID checklistId, UUID itemId, CompleteChecklistItemRequest request) {
    Checklist checklist = findLocked(checklistId);
    ChecklistItem item = findItem(checklistId, itemId);
    CallerAccess caller = guard.requireCanCompleteItem(checklist, item);
    ensureOpen(checklist);
    ensurePending(item);
    CompleteChecklistItemRequest body =
        request == null ? new CompleteChecklistItemRequest(null, null, null) : request;
    if (item.getSourceKind() == ItemSourceKind.ASSET_RETURN) {
      if (body.returnCondition() == null) {
        throw new BusinessException(
            OnboardingErrorCode.ONBOARDING_RETURN_CONDITION_REQUIRED,
            "Return condition is required to complete an asset return item");
      }
      LocalDate returnDate = body.date() == null ? LocalDate.now(clock) : body.date();
      assets.returnFromChecklist(
          new AssetFacade.ChecklistReturn(
              checklist.getCompanyId(),
              checklist.getEmployeeId(),
              item.getAssetId(),
              body.returnCondition(),
              returnDate,
              body.note(),
              caller.accountId(),
              caller.email()));
    }
    item.markDone(caller.accountId(), caller.email(), Instant.now(clock), blankToNull(body.note()));
    items.save(item);
    return mapper.toDetail(
        caller, checklist, items.findByChecklistIdOrderByPositionAscIdAsc(checklistId));
  }

  /** Skips a pending item with a mandatory reason (HR only, BR-37, AC5). */
  @Transactional
  public ChecklistDetailResponse skipItem(
      UUID checklistId, UUID itemId, SkipChecklistItemRequest request) {
    Checklist checklist = findLocked(checklistId);
    final CallerAccess caller = guard.require(checklist.getCompanyId(), Action.UPDATE);
    ensureOpen(checklist);
    ChecklistItem item = findItem(checklistId, itemId);
    ensurePending(item);
    String reason = OnboardingRules.requireSkipReason(request == null ? null : request.reason());
    item.markSkipped(caller.accountId(), caller.email(), Instant.now(clock), reason);
    items.save(item);
    return mapper.toDetail(
        caller, checklist, items.findByChecklistIdOrderByPositionAscIdAsc(checklistId));
  }

  /** Closes a checklist once every item is completed or skipped with a reason (AC4, AC5). */
  @Transactional
  public ChecklistDetailResponse close(UUID checklistId) {
    Checklist checklist = findLocked(checklistId);
    final CallerAccess caller = guard.require(checklist.getCompanyId(), Action.UPDATE);
    List<ChecklistItem> current = items.findByChecklistIdOrderByPositionAscIdAsc(checklistId);
    OnboardingRules.ensureClosable(checklist.getStatus(), current);
    checklist.close(caller.accountId(), caller.email(), Instant.now(clock));
    checklists.save(checklist);
    return mapper.toDetail(caller, checklist, current);
  }

  private List<Checklist> filterVisible(CallerAccess caller, List<Checklist> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    UUID companyId = rows.getFirst().getCompanyId();
    if (guard.canUpdate(caller, companyId)) {
      return rows;
    }
    List<Checklist> out = new ArrayList<>();
    for (Checklist row : rows) {
      EmployeeProfile subject = employees.profile(row.getEmployeeId()).orElse(null);
      List<ChecklistItem> rowItems = items.findByChecklistIdOrderByPositionAscIdAsc(row.getId());
      if (guard.canViewChecklist(caller, row, rowItems, subject)) {
        out.add(row);
      }
    }
    return out;
  }

  private void verifyManualAssignee(UUID companyId, AddChecklistItemRequest request) {
    if (request.assigneeKind() == AssigneeKind.ROLE) {
      if (!identity.roleExistsInCompany(companyId, request.assigneeRoleId())) {
        throw new BusinessException(
            OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED,
            "Assignee role does not belong to this company");
      }
      return;
    }
    EmployeeSummary emp =
        employees
            .summary(request.assigneeEmployeeId())
            .filter(s -> companyId.equals(s.companyId()) && s.working())
            .orElseThrow(() ->
                new BusinessException(
                    OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED,
                    "Assignee employee must be an active employee of this company"));
    if (emp.id() == null) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED, "Invalid assignee employee");
    }
  }

  private Checklist findUnlocked(UUID id) {
    return checklists
        .findById(id)
        .orElseThrow(() ->
            new BusinessException(
                OnboardingErrorCode.ONBOARDING_CHECKLIST_NOT_FOUND, "Checklist not found"));
  }

  private Checklist findLocked(UUID id) {
    return checklists
        .findLockedById(id)
        .orElseThrow(() ->
            new BusinessException(
                OnboardingErrorCode.ONBOARDING_CHECKLIST_NOT_FOUND, "Checklist not found"));
  }

  private ChecklistItem findItem(UUID checklistId, UUID itemId) {
    return items
        .findById(itemId)
        .filter(i -> checklistId.equals(i.getChecklistId()))
        .orElseThrow(() ->
            new BusinessException(
                OnboardingErrorCode.ONBOARDING_ITEM_NOT_FOUND, "Checklist item not found"));
  }

  private static void ensureOpen(Checklist checklist) {
    if (checklist.getStatus() != ChecklistStatus.OPEN) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_CHECKLIST_NOT_OPEN,
          "Checklist is already " + checklist.getStatus());
    }
  }

  private static void ensurePending(ChecklistItem item) {
    if (item.getStatus() != ChecklistItemStatus.PENDING) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_ITEM_ALREADY_RESOLVED,
          "Checklist item is already " + item.getStatus());
    }
  }

  private Specification<Checklist> matching(UUID companyId, ChecklistFilter f) {
    return (root, query, cb) -> {
      List<Predicate> where = new ArrayList<>();
      where.add(cb.equal(root.get("companyId"), companyId));
      if (f.kind() != null) {
        where.add(cb.equal(root.get("kind"), f.kind()));
      }
      if (f.status() != null) {
        where.add(cb.equal(root.get("status"), f.status()));
      }
      if (f.employeeId() != null) {
        where.add(cb.equal(root.get("employeeId"), f.employeeId()));
      }
      if (f.mine() && query != null) {
        addMinePredicate(companyId, root, query, cb, where);
      }
      return cb.and(where.toArray(Predicate[]::new));
    };
  }

  private void addMinePredicate(
      UUID companyId,
      Root<Checklist> root,
      jakarta.persistence.criteria.CriteriaQuery<?> query,
      jakarta.persistence.criteria.CriteriaBuilder cb,
      List<Predicate> where) {
    OnboardingGuard.CallerAssignee assignee = guard.callerAssignee(guard.caller(), companyId);
    if (assignee.employeeId() == null && assignee.roleIds().isEmpty()) {
      where.add(cb.disjunction());
      return;
    }
    Subquery<UUID> sub = query.subquery(UUID.class);
    Root<ChecklistItem> itemRoot = sub.from(ChecklistItem.class);
    List<Predicate> matchAssignee = new ArrayList<>();
    if (assignee.employeeId() != null) {
      matchAssignee.add(cb.equal(itemRoot.get("assigneeEmployeeId"), assignee.employeeId()));
    }
    if (!assignee.roleIds().isEmpty()) {
      matchAssignee.add(itemRoot.get("assigneeRoleId").in(assignee.roleIds()));
    }
    sub.select(itemRoot.get("checklistId"))
        .where(
            cb.equal(itemRoot.get("checklistId"), root.get("id")),
            cb.or(matchAssignee.toArray(Predicate[]::new)));
    where.add(cb.exists(sub));
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
