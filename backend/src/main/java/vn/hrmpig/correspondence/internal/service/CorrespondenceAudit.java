package vn.hrmpig.correspondence.internal.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.CallerAccess;

/**
 * Records audit trail entries for correspondence mutations without logging field values (BR-20).
 */
@Component
class CorrespondenceAudit {

  private static final String ENTITY_REGISTER = "CORRESPONDENCE_REGISTER";
  private static final String ENTITY_LETTER = "CORRESPONDENCE_LETTER";

  private final AuditFacade audit;

  CorrespondenceAudit(AuditFacade audit) {
    this.audit = audit;
  }

  void register(
      UUID companyId, CallerAccess caller, AuditAction action, UUID registerId, String... fields) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            ENTITY_REGISTER,
            registerId,
            List.of(fields)));
  }

  void letter(
      UUID companyId, CallerAccess caller, AuditAction action, UUID letterId, String... fields) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            ENTITY_LETTER,
            letterId,
            List.of(fields)));
  }

  void letterSystem(UUID companyId, AuditAction action, UUID letterId, String... fields) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(null, "system"),
            action,
            ENTITY_LETTER,
            letterId,
            List.of(fields)));
  }
}
