package vn.hrmpig.correspondence.internal.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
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
import vn.hrmpig.correspondence.internal.dto.OutgoingLetterDetailResponse;
import vn.hrmpig.correspondence.internal.dto.OutgoingLetterQuery;
import vn.hrmpig.correspondence.internal.dto.OutgoingLetterSummaryResponse;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceLetter;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceRegister;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceLetterRepository;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceRegisterRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.workflow.WorkflowFacade;

/** Read queries for outgoing correspondence with data-scope filtering. */
@Service
public class OutgoingQueryService {

  private final CorrespondenceLetterRepository letters;
  private final CorrespondenceRegisterRepository registers;
  private final CorrespondenceGuard guard;
  private final OrganizationFacade orgs;
  private final WorkflowFacade workflow;

  OutgoingQueryService(
      CorrespondenceLetterRepository letters,
      CorrespondenceRegisterRepository registers,
      CorrespondenceGuard guard,
      OrganizationFacade orgs,
      WorkflowFacade workflow) {
    this.letters = letters;
    this.registers = registers;
    this.guard = guard;
    this.orgs = orgs;
    this.workflow = workflow;
  }

  /** Lists outgoing letters visible to the caller with optional filters and pagination. */
  @Transactional(readOnly = true)
  public PageResponse<OutgoingLetterSummaryResponse> list(
      UUID companyId, OutgoingLetterQuery query) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    CallerAccess caller = guard.require(companyId, Action.VIEW);
    IncomingQueryService.validatePagination(query.page(), query.size());
    Pageable pageable =
        PageRequest.of(
            query.pageOrDefault(),
            query.sizeOrDefault(),
            Sort.by(
                Sort.Order.desc("year"),
                Sort.Order.desc("number").nullsFirst(),
                Sort.Order.desc("createdAt")));
    Page<CorrespondenceLetter> page =
        letters.findAll(buildSpec(companyId, query, caller), pageable);
    List<UUID> registerIds =
        page.getContent().stream().map(CorrespondenceLetter::getRegisterId).distinct().toList();
    Map<UUID, String> regNames =
        registerIds.isEmpty()
            ? Map.of()
            : registers.findByIdIn(registerIds).stream()
                .collect(
                    Collectors.toMap(
                        CorrespondenceRegister::getId, CorrespondenceRegister::getName));
    return PageResponse.from(
        page.map(letter ->
            CorrespondenceMapper.toOutgoingSummary(
                letter, regNames.getOrDefault(letter.getRegisterId(), ""))));
  }

  /** Reads one outgoing letter and its workflow approval steps when visible to the caller. */
  @Transactional(readOnly = true)
  public OutgoingLetterDetailResponse get(UUID id) {
    CallerAccess caller = guard.caller();
    CorrespondenceLetter letter =
        letters
            .findById(id)
            .filter(l -> l.getDirection() == LetterDirection.OUTGOING)
            .orElseThrow(() ->
                new BusinessException(
                    CorrespondenceErrorCode.COR_LETTER_NOT_FOUND, "Letter not found"));
    guard.checkViewOutgoing(caller, letter);
    List<WorkflowFacade.StepInfo> steps =
        letter.getWorkflowRequestId() == null
            ? List.of()
            : workflow
                .requestInfo(letter.getWorkflowRequestId())
                .map(WorkflowFacade.SystemRequestInfo::steps)
                .orElse(List.of());
    String regName =
        registers.findById(letter.getRegisterId()).map(CorrespondenceRegister::getName).orElse("");
    return CorrespondenceMapper.toOutgoingDetail(letter, regName, steps);
  }

  private Specification<CorrespondenceLetter> buildSpec(
      UUID companyId, OutgoingLetterQuery query, CallerAccess caller) {
    return (root, cq, cb) -> {
      List<Predicate> predicates = new ArrayList<>();
      predicates.add(cb.equal(root.get("companyId"), companyId));
      predicates.add(cb.equal(root.get("direction"), LetterDirection.OUTGOING));
      if (query.registerId() != null) {
        predicates.add(cb.equal(root.get("registerId"), query.registerId()));
      }
      if (query.year() != null) {
        predicates.add(cb.equal(root.get("year"), query.year()));
      }
      if (query.status() != null) {
        predicates.add(cb.equal(root.get("status"), query.status()));
      }
      addSearchPredicate(predicates, root, cb, query.q());
      addScopePredicate(predicates, root, cb, companyId, query, caller);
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
            cb.like(cb.lower(root.get("recipient")), pattern),
            cb.like(cb.lower(root.get("subject")), pattern),
            cb.like(cb.lower(root.get("authorName")), pattern)));
  }

  private void addScopePredicate(
      List<Predicate> predicates,
      Root<CorrespondenceLetter> root,
      CriteriaBuilder cb,
      UUID companyId,
      OutgoingLetterQuery query,
      CallerAccess caller) {
    if (Boolean.TRUE.equals(query.mineOnly())) {
      predicates.add(cb.equal(root.get("authorAccountId"), caller.accountId()));
      return;
    }
    if (guard.isCompanyWide(caller, companyId)) {
      return;
    }
    Set<UUID> unitIds = guard.reachableUnitIds(caller, companyId);
    if (unitIds.isEmpty()) {
      predicates.add(cb.equal(root.get("authorAccountId"), caller.accountId()));
      return;
    }
    predicates.add(
        cb.or(
            cb.equal(root.get("authorAccountId"), caller.accountId()),
            root.get("authorUnitId").in(unitIds)));
  }
}
