package vn.hrmpig.employee.internal.service;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.hibernate.id.uuid.UuidVersion7Strategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.internal.dto.DependentDto;
import vn.hrmpig.employee.internal.dto.EmergencyContactDto;
import vn.hrmpig.employee.internal.dto.ReidentificationPayload;
import vn.hrmpig.employee.internal.entity.EmergencyContact;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmployeeField;
import vn.hrmpig.employee.internal.entity.PrivacySettings;
import vn.hrmpig.employee.internal.entity.ReidentificationEntry;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.repository.PrivacySettingsRepository;
import vn.hrmpig.employee.internal.repository.ReidentificationRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.crypto.ReidCipher;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;

/**
 * Weekly pseudonymization job (US-52 AC1, ADR-0015): replaces identifying fields of terminated
 * employees past each company's retention threshold with {@code PSN-<12 hex>} while storing the
 * AES-256-GCM encrypted original identity in {@code emp_reidentification}.
 */
@Component
public class PseudonymizationScheduler {

  private static final Logger LOG = LoggerFactory.getLogger(PseudonymizationScheduler.class);
  private static final String ZONE = "Asia/Ho_Chi_Minh";
  private static final String LOCK_KEY = "employee:pseudonymize";
  private static final AuditEntry.Actor SYSTEM = new AuditEntry.Actor(null, "system");

  private final EmployeeRepository employees;
  private final ReidentificationRepository reidentifications;
  private final PrivacySettingsRepository privacySettings;
  private final ReidCipher reidCipher;
  private final AuditFacade audit;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final TransactionTemplate ownTransaction;
  private final EntityManager entityManager;
  private final JsonMapper json;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  PseudonymizationScheduler(
      EmployeeRepository employees,
      ReidentificationRepository reidentifications,
      PrivacySettingsRepository privacySettings,
      ReidCipher reidCipher,
      AuditFacade audit,
      OrganizationFacade organization,
      CurrentTenant tenant,
      PlatformTransactionManager transactionManager,
      EntityManager entityManager,
      JsonMapper json,
      Clock clock) {
    this.employees = employees;
    this.reidentifications = reidentifications;
    this.privacySettings = privacySettings;
    this.reidCipher = reidCipher;
    this.audit = audit;
    this.organization = organization;
    this.tenant = tenant;
    this.ownTransaction = new TransactionTemplate(transactionManager);
    this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.entityManager = entityManager;
    this.json = json;
    this.clock = clock;
  }

  /** Weekly run (default Sunday 03:00 Vietnam time) under ShedLock. */
  @Scheduled(cron = "${app.employee.pseudonymize-cron:0 0 3 * * SUN}", zone = ZONE)
  @SchedulerLock(name = LOCK_KEY, lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
  public void scheduledRun() {
    pseudonymizeDue(LocalDate.now(clock.withZone(ZoneId.of(ZONE))));
  }

  /**
   * Pseudonymizes every terminated employee whose {@code leaving_on < today - N years},
   * idempotently under a PostgreSQL transaction advisory lock.
   *
   * @param today current business date (Vietnam time)
   * @return number of pseudonymized employee records
   */
  public int pseudonymizeDue(LocalDate today) {
    UUID groupId = organization.groupId();
    TenantContext wholeGroup = TenantContext.wholeGroup(groupId);
    Integer processed =
        tenant.callAs(
            wholeGroup,
            () ->
                ownTransaction.execute(status -> {
                  TenantSessions.apply(entityManager, wholeGroup);
                  reidentifications.acquireAdvisoryLock(LOCK_KEY);
                  return runInTransaction(groupId, today);
                }));
    int count = processed == null ? 0 : processed;
    if (count > 0) {
      LOG.info("Pseudonymized {} employee record(s) as of {}", count, today);
    }
    return count;
  }

  private int runInTransaction(UUID groupId, LocalDate today) {
    Instant now = clock.instant();
    int total = 0;
    for (UUID companyId : organization.companyIds()) {
      int years =
          privacySettings
              .findByCompanyId(companyId)
              .map(PrivacySettings::getPseudonymizeAfterYears)
              .orElse(PrivacySettings.DEFAULT_YEARS);
      LocalDate cutoff = today.minusYears(years);
      List<Employee> due = employees.findDueForPseudonymization(companyId, cutoff);
      for (Employee employee : due) {
        pseudonymizeOne(groupId, employee, now);
        total++;
      }
    }
    return total;
  }

  private void pseudonymizeOne(UUID groupId, Employee employee, Instant now) {
    String psn = nextPseudonym();
    ReidentificationPayload payload = toPayload(employee);
    byte[] encrypted = reidCipher.encrypt(json.writeValueAsString(payload));
    reidentifications.save(
        new ReidentificationEntry(
            groupId,
            employee.getCompanyId(),
            psn,
            employee.getId(),
            encrypted,
            reidCipher.activeKeyVersion()));
    employee.pseudonymize(psn, now);
    employees.saveAndFlush(employee);
    audit.record(
        new AuditEntry(
            employee.getCompanyId(),
            SYSTEM,
            AuditAction.UPDATE,
            EmployeeAuditor.ENTITY_TYPE,
            employee.getId(),
            List.of(EmployeeField.PSEUDONYM.name())));
  }

  private static String nextPseudonym() {
    UUID id = UuidVersion7Strategy.INSTANCE.generateUuid(null);
    String hex = id.toString().replace("-", "");
    return "PSN-" + hex.substring(hex.length() - 12).toUpperCase(Locale.ROOT);
  }

  private static ReidentificationPayload toPayload(Employee e) {
    EmergencyContact ec = e.getEmergencyContact();
    EmergencyContactDto ecDto =
        ec == null ? null : new EmergencyContactDto(ec.getName(), ec.getRelation(), ec.getPhone());
    List<DependentDto> deps =
        e.getDependents().stream()
            .map(d ->
                new DependentDto(
                    d.getFullName(), d.getRelation(), d.getDateOfBirth(), d.getTaxCode()))
            .toList();
    return new ReidentificationPayload(
        e.getFullName(),
        e.getDateOfBirth(),
        e.getNationalId(),
        e.getPhone(),
        e.getEmail(),
        e.getAddress(),
        e.getTaxCode(),
        e.getSocialInsuranceNo(),
        e.getBankAccount(),
        e.getBankName(),
        ecDto,
        deps,
        e.getAccountId());
  }
}
