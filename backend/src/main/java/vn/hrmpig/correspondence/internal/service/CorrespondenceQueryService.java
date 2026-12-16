package vn.hrmpig.correspondence.internal.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.correspondence.LetterStatus;
import vn.hrmpig.correspondence.internal.dto.IncomingLetterDetailResponse;
import vn.hrmpig.correspondence.internal.dto.IncomingLetterQuery;
import vn.hrmpig.correspondence.internal.dto.IncomingLetterSummaryResponse;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceAssignment;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceLetter;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceRegister;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceAssignmentRepository;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceLetterRepository;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceRegisterRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.PageResponse;

/** Read queries for incoming and outgoing correspondence with scope filtering. */
@Service
public class CorrespondenceQueryService {

  private final CorrespondenceLetterRepository letters;
  private final CorrespondenceRegisterRepository registers;
  private final CorrespondenceAssignmentRepository assignments;
  private final CorrespondenceGuard guard;
  private final OrganizationFacade orgs;
  private final Clock clock;

  CorrespondenceQueryService(
      CorrespondenceLetterRepository letters,
      CorrespondenceRegisterRepository registers,
      CorrespondenceAssignmentRepository assignments,
      CorrespondenceGuard guard,
      OrganizationFacade orgs,
      Clock clock) {
    this.letters = letters;
    this.registers = registers;
    this.assignments = assignments;
    this.guard = guard;
    this.orgs = orgs;
    this.clock = clock;
  }

  /** Lists incoming letters visible to the caller with optional filters and pagination. */
  @Transactional(readOnly = true)
  public PageResponse<IncomingLetterSummaryResponse> listIncoming(
      UUID companyId, IncomingLetterQuery query) {
    checkCompany(companyId);
    CallerAccess caller = guard.require(companyId, Action.VIEW);
    validatePagination(query.page(), query.size());
    Pageable pageable =
        PageRequest.of(
            query.pageOrDefault(),
            query.sizeOrDefault(),
            Sort.by(
                Sort.Order.desc("year"), Sort.Order.desc("number"), Sort.Order.desc("createdAt")));
    ScopeFilter scopeFilter = resolveIncomingScope(caller, companyId);
    if (scopeFilter.emptyResult()) {
      return PageResponse.from(Page.empty(pageable));
    }
    LocalDate today = today();
    Set<UUID> overdueIds =
        Boolean.TRUE.equals(query.overdueOnly())
            ? assignments.findOverdueLetterIds(companyId, today)
            : null;
    if (overdueIds != null && overdueIds.isEmpty()) {
      return PageResponse.from(Page.empty(pageable));
    }
    Page<CorrespondenceLetter> page =
        letters.findAll(buildIncomingSpec(companyId, query, scopeFilter, overdueIds), pageable);
    return mapIncomingPage(page, today);
  }

  /** Reads one incoming letter and its assignment turns when visible to the caller. */
  @Transactional(readOnly = true)
  public IncomingLetterDetailResponse getIncoming(UUID id) {
    CallerAccess caller = guard.caller();
    CorrespondenceLetter letter =
        letters
            .findById(id)
            .filter(l -> l.getDirection() == LetterDirection.INCOMING)
            .orElseThrow(() ->
                new BusinessException(
                    CorrespondenceErrorCode.COR_LETTER_NOT_FOUND, "Letter not found"));
    List<CorrespondenceAssignment> letterAssignments =
        assignments.findByLetterIdOrderByPositionAsc(letter.getId());
    guard.checkViewIncoming(caller, letter, letterAssignments);
    return CorrespondenceMapper.toIncomingDetail(
        letter, registerName(letter.getRegisterId()), letterAssignments, today());
  }

  private PageResponse<IncomingLetterSummaryResponse> mapIncomingPage(
      Page<CorrespondenceLetter> page, LocalDate today) {
    List<UUID> letterIds = page.getContent().stream().map(CorrespondenceLetter::getId).toList();
    Map<UUID, String> regNames =
        registers
            .findByIdIn(
                page.getContent().stream()
                    .map(CorrespondenceLetter::getRegisterId)
                    .distinct()
                    .toList())
            .stream()
            .collect(
                Collectors.toMap(CorrespondenceRegister::getId, CorrespondenceRegister::getName));
    Map<UUID, List<CorrespondenceAssignment>> byLetter =
        letterIds.isEmpty()
            ? Map.of()
            : assignments.findByLetterIdInOrderByPositionAsc(letterIds).stream()
                .collect(Collectors.groupingBy(CorrespondenceAssignment::getLetterId));
    return PageResponse.from(
        page.map(letter ->
            CorrespondenceMapper.toIncomingSummary(
                letter,
                regNames.getOrDefault(letter.getRegisterId(), ""),
                byLetter.getOrDefault(letter.getId(), List.of()),
                today)));
  }

  private ScopeFilter resolveIncomingScope(CallerAccess caller, UUID companyId) {
    if (guard.isCompanyWide(caller, companyId)) {
      return ScopeFilter.allCompany();
    }
    Set<UUID> unitIds = guard.reachableUnitIds(caller, companyId);
    boolean canAssign = caller.can(companyId, Feature.CORRESPONDENCE, Action.UPDATE);
    Set<UUID> visibleIds =
        new HashSet<>(
            assignments.findLetterIdsByCompanyIdAndAssigneeAccountId(
                companyId, caller.accountId()));
    if (!unitIds.isEmpty()) {
      visibleIds.addAll(
          assignments.findLetterIdsByCompanyIdAndAssigneeUnitIdIn(companyId, unitIds));
    }
    boolean includeNew = canAssign || !unitIds.isEmpty();
    if (!includeNew && visibleIds.isEmpty()) {
      return ScopeFilter.empty();
    }
    return new ScopeFilter(false, includeNew, visibleIds, false);
  }

  private static Specification<CorrespondenceLetter> buildIncomingSpec(
      UUID companyId, IncomingLetterQuery query, ScopeFilter scope, Set<UUID> overdueIds) {
    return (root, cq, cb) -> {
      List<Predicate> predicates = new ArrayList<>();
      predicates.add(cb.equal(root.get("companyId"), companyId));
      predicates.add(cb.equal(root.get("direction"), LetterDirection.INCOMING));
      if (query.registerId() != null) {
        predicates.add(cb.equal(root.get("registerId"), query.registerId()));
      }
      if (query.year() != null) {
        predicates.add(cb.equal(root.get("year"), query.year()));
      }
      if (query.status() != null) {
        predicates.add(cb.equal(root.get("status"), query.status()));
      }
      if (overdueIds != null) {
        predicates.add(root.get("id").in(overdueIds));
      }
      addSearchPredicate(predicates, root, cb, query.q());
      addScopePredicate(predicates, root, cb, scope);
      return cb.and(predicates.toArray(Predicate[]::new));
    };
  }

  private static void addSearchPredicate(
      List<Predicate> predicates,
      Root<CorrespondenceLetter> root,
      CriteriaBuilder cb,
      String rawQuery) {
    String q = CorrespondenceRules.trimToNull(rawQuery);
    if (q == null) {
      return;
    }
    String pattern = "%" + q.toLowerCase(Locale.ROOT) + "%";
    predicates.add(
        cb.or(
            cb.like(cb.lower(root.get("formattedNumber")), pattern),
            cb.like(cb.lower(root.get("originalNumber")), pattern),
            cb.like(cb.lower(root.get("sender")), pattern),
            cb.like(cb.lower(root.get("subject")), pattern)));
  }

  private static void addScopePredicate(
      List<Predicate> predicates,
      Root<CorrespondenceLetter> root,
      CriteriaBuilder cb,
      ScopeFilter scope) {
    if (scope.wholeCompany()) {
      return;
    }
    if (!scope.includeNew()) {
      predicates.add(root.get("id").in(scope.visibleLetterIds()));
      return;
    }
    if (scope.visibleLetterIds().isEmpty()) {
      predicates.add(cb.equal(root.get("status"), LetterStatus.NEW));
      return;
    }
    predicates.add(
        cb.or(
            cb.equal(root.get("status"), LetterStatus.NEW),
            root.get("id").in(scope.visibleLetterIds())));
  }

  private String registerName(UUID registerId) {
    return registers.findById(registerId).map(CorrespondenceRegister::getName).orElse("");
  }

  private void checkCompany(UUID companyId) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }

  static void validatePagination(Integer page, Integer size) {
    if (page != null && page < 0) {
      throw new BusinessException(CorrespondenceErrorCode.COR_INVALID_PAGE, "Invalid page index");
    }
    if (size != null && (size < 1 || size > PageResponse.MAX_SIZE)) {
      throw new BusinessException(CorrespondenceErrorCode.COR_INVALID_PAGE, "Invalid page size");
    }
  }

  private LocalDate today() {
    return clock.instant().atZone(CorrespondenceRules.VN_ZONE).toLocalDate();
  }

  private record ScopeFilter(
      boolean wholeCompany, boolean includeNew, Set<UUID> visibleLetterIds, boolean emptyResult) {
    static ScopeFilter allCompany() {
      return new ScopeFilter(true, true, Set.of(), false);
    }

    static ScopeFilter empty() {
      return new ScopeFilter(false, false, Set.of(), true);
    }
  }
}
