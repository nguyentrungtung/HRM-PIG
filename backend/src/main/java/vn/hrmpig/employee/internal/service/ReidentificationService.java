package vn.hrmpig.employee.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.internal.dto.ReidentificationPayload;
import vn.hrmpig.employee.internal.dto.ReidentifyRequest;
import vn.hrmpig.employee.internal.dto.ReidentifyResponse;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.ReidentificationEntry;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.repository.ReidentificationRepository;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.crypto.ReidCipher;

/**
 * Decrypts original identifying fields for a pseudonymized employee when requested by a Data Admin
 * ({@code PRIVACY:VIEW}, non-{@code SYSTEM_ADMIN}) with a valid reason, and records an audit entry
 * (US-52 AC2, AC3, BR-43, SEC-18).
 */
@Service
public class ReidentificationService {

  private static final int MIN_REASON_LENGTH = 10;
  private static final int MAX_REASON_LENGTH = 500;
  private static final int TTL_SECONDS = 300;

  private final ReidentificationRepository reidentifications;
  private final EmployeeRepository employees;
  private final ReidCipher reidCipher;
  private final EmployeeGuard guard;
  private final AuditFacade audit;
  private final JsonMapper json;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  ReidentificationService(
      ReidentificationRepository reidentifications,
      EmployeeRepository employees,
      ReidCipher reidCipher,
      EmployeeGuard guard,
      AuditFacade audit,
      JsonMapper json,
      Clock clock) {
    this.reidentifications = reidentifications;
    this.employees = employees;
    this.reidCipher = reidCipher;
    this.guard = guard;
    this.audit = audit;
    this.json = json;
    this.clock = clock;
  }

  /** Looks up and decrypts the original identity for {@code request}, logging the reason. */
  @Transactional
  public ReidentifyResponse reidentify(ReidentifyRequest request) {
    String psn = request.pseudonym().strip().toUpperCase(Locale.ROOT);
    String reason = request.reason().strip();
    if (reason.length() < MIN_REASON_LENGTH || reason.length() > MAX_REASON_LENGTH) {
      throw new BusinessException(
          CommonErrorCode.VALIDATION_FAILED, "Reason must be 10 to 500 characters");
    }
    CallerAccess caller = guard.caller();
    if (caller.systemAdmin()) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "System administrator cannot re-identify employees");
    }
    ReidentificationEntry entry =
        reidentifications
            .findByPseudonym(psn)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Pseudonym not found"));
    if (!caller.canReidentify(entry.getCompanyId())) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "Missing privacy re-identification permission");
    }
    Employee employee =
        employees
            .findById(entry.getEmployeeId())
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Employee not found"));
    ReidentificationPayload payload =
        json.readValue(reidCipher.decrypt(entry.getPayloadEnc()), ReidentificationPayload.class);
    audit.record(
        new AuditEntry(
            entry.getCompanyId(),
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.VIEW_SENSITIVE,
            EmployeeAuditor.ENTITY_TYPE,
            entry.getEmployeeId(),
            List.of("REIDENTIFY", "pseudonym=" + entry.getPseudonym(), "reason=" + reason)));
    Instant now = clock.instant();
    return new ReidentifyResponse(
        employee.getId(),
        employee.getCode(),
        entry.getPseudonym(),
        entry.getCompanyId(),
        payload.fullName(),
        payload.dateOfBirth(),
        payload.nationalId(),
        payload.phone(),
        payload.email(),
        payload.address(),
        payload.taxCode(),
        payload.socialInsuranceNo(),
        payload.bankAccount(),
        payload.bankName(),
        payload.emergencyContact(),
        payload.dependents(),
        employee.getPseudonymizedAt(),
        now.plusSeconds(TTL_SECONDS),
        TTL_SECONDS);
  }
}
