package vn.hrmpig.audit.internal.service;

import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.audit.internal.entity.AuditLogEntry;
import vn.hrmpig.audit.internal.repository.AuditLogRepository;
import vn.hrmpig.shared.tenant.CurrentTenant;

/** Writes audit entries through JPA in the caller's transaction. */
@Service
class AuditFacadeImpl implements AuditFacade {

  private final AuditLogRepository entries;
  private final CurrentTenant currentTenant;
  private final Clock clock;

  AuditFacadeImpl(AuditLogRepository entries, CurrentTenant currentTenant) {
    this.entries = entries;
    this.currentTenant = currentTenant;
    this.clock = Clock.systemUTC();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void record(AuditEntry entry) {
    UUID groupId = currentTenant.get().groupId();
    if (groupId == null) {
      throw new IllegalStateException("Audit entry outside a tenant context");
    }
    entries.save(new AuditLogEntry(groupId, entry, clock.instant()));
  }
}
