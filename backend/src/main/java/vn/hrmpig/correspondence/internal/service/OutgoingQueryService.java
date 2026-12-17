package vn.hrmpig.correspondence.internal.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
    CorrespondenceSupport.checkCompany(orgs, companyId);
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
    Map<UUID, String> regNames = CorrespondenceSupport.registerNames(registers, page.getContent());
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
      List<Predicate> predicates =
          CorrespondenceSupport.basePredicates(
              root,
              cb,
              new CorrespondenceSupport.BaseFilter(
                  companyId,
                  LetterDirection.OUTGOING,
                  query.registerId(),
                  query.year(),
                  query.status()));
      CorrespondenceSupport.addSearchPredicate(
          predicates, root, cb, query.q(), "formattedNumber", "recipient", "subject", "authorName");
      addScopePredicate(predicates, root, cb, companyId, query, caller);
      return cb.and(predicates.toArray(Predicate[]::new));
    };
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
