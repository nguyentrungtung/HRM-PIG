package vn.hrmpig.audit.internal.service;

import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.audit.AuditLogFilter;
import vn.hrmpig.audit.AuditLogRecord;
import vn.hrmpig.audit.internal.entity.AuditLogEntry;
import vn.hrmpig.audit.internal.repository.AuditLogRepository;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.web.ClientIp;

/** Writes and queries audit entries through JPA in the caller's tenant context. */
@Service
class AuditFacadeImpl implements AuditFacade {

  private static final Sort DEFAULT_SORT =
      Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"));

  private final AuditLogRepository entries;
  private final CurrentTenant currentTenant;
  private final Clock clock;

  AuditFacadeImpl(AuditLogRepository entries, CurrentTenant currentTenant, Clock clock) {
    this.entries = entries;
    this.currentTenant = currentTenant;
    this.clock = clock;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void record(AuditEntry entry) {
    UUID groupId = currentTenant.get().groupId();
    if (groupId == null) {
      throw new IllegalStateException("Audit entry outside a tenant context");
    }
    entries.save(new AuditLogEntry(groupId, entry, clock.instant(), ClientIp.current()));
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<AuditLogRecord> search(AuditLogFilter filter, Pageable pageable) {
    Objects.requireNonNull(filter, "filter");
    Objects.requireNonNull(pageable, "pageable");
    int size = Math.clamp(pageable.getPageSize(), 1, PageResponse.MAX_SIZE);
    Sort sort = pageable.getSort().isSorted() ? pageable.getSort() : DEFAULT_SORT;
    Pageable bounded = PageRequest.of(Math.max(pageable.getPageNumber(), 0), size, sort);
    return PageResponse.from(entries.findAll(toSpec(filter), bounded).map(AuditLogEntry::toRecord));
  }

  @Override
  @Transactional(readOnly = true)
  public List<AuditLogRecord> listForExport(AuditLogFilter filter, int limit) {
    Objects.requireNonNull(filter, "filter");
    if (limit <= 0) {
      throw new IllegalArgumentException("limit must be positive");
    }
    Pageable page = PageRequest.of(0, limit, DEFAULT_SORT);
    return entries.findAll(toSpec(filter), page).map(AuditLogEntry::toRecord).getContent();
  }

  private static Specification<AuditLogEntry> toSpec(AuditLogFilter filter) {
    return (root, query, cb) -> {
      List<Predicate> predicates = new ArrayList<>();
      if (filter.companyId() != null) {
        predicates.add(cb.equal(root.get("companyId"), filter.companyId()));
      }
      addActorPredicate(filter, root, cb, predicates);
      addTargetPredicates(filter, root, cb, predicates);
      if (filter.action() != null) {
        predicates.add(cb.equal(root.get("action"), filter.action()));
      }
      if (filter.from() != null) {
        predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), filter.from()));
      }
      if (filter.to() != null) {
        predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), filter.to()));
      }
      return cb.and(predicates.toArray(Predicate[]::new));
    };
  }

  private static void addActorPredicate(
      AuditLogFilter filter,
      jakarta.persistence.criteria.Root<AuditLogEntry> root,
      jakarta.persistence.criteria.CriteriaBuilder cb,
      List<Predicate> predicates) {
    if (filter.systemActorOnly()) {
      predicates.add(cb.isNull(root.get("actorId")));
    } else if (filter.actorId() != null) {
      predicates.add(cb.equal(root.get("actorId"), filter.actorId()));
    }
  }

  private static void addTargetPredicates(
      AuditLogFilter filter,
      jakarta.persistence.criteria.Root<AuditLogEntry> root,
      jakarta.persistence.criteria.CriteriaBuilder cb,
      List<Predicate> predicates) {
    if (filter.entityType() != null && !filter.entityType().isBlank()) {
      predicates.add(cb.equal(root.get("entityType"), filter.entityType().trim()));
    }
    if (!filter.entityIds().isEmpty()) {
      predicates.add(root.get("entityId").in(filter.entityIds()));
    }
  }
}
