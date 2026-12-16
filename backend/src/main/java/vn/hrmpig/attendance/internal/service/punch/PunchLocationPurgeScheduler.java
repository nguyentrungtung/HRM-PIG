package vn.hrmpig.attendance.internal.service.punch;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.attendance.internal.repository.AttendancePunchRepository;
import vn.hrmpig.attendance.internal.repository.TimesheetRepository;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;

/**
 * Monthly job (US-52 AC4, ADR-0015): removes client IP and GPS coordinates from {@code att_punch}
 * rows belonging to timesheets closed more than 12 months ago while keeping punch timestamps.
 */
@Component
public class PunchLocationPurgeScheduler {

  private static final Logger LOG = LoggerFactory.getLogger(PunchLocationPurgeScheduler.class);
  private static final String ZONE = "Asia/Ho_Chi_Minh";
  private static final String LOCK_KEY = "attendance:punch-location-purge";
  private static final int RETENTION_MONTHS = 12;
  private static final AuditEntry.Actor SYSTEM = new AuditEntry.Actor(null, "system");

  private final AttendancePunchRepository punches;
  private final TimesheetRepository timesheets;
  private final AuditFacade audit;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final TransactionTemplate ownTransaction;
  private final EntityManager entityManager;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  PunchLocationPurgeScheduler(
      AttendancePunchRepository punches,
      TimesheetRepository timesheets,
      AuditFacade audit,
      OrganizationFacade organization,
      CurrentTenant tenant,
      PlatformTransactionManager transactionManager,
      EntityManager entityManager,
      Clock clock) {
    this.punches = punches;
    this.timesheets = timesheets;
    this.audit = audit;
    this.organization = organization;
    this.tenant = tenant;
    this.ownTransaction = new TransactionTemplate(transactionManager);
    this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.entityManager = entityManager;
    this.clock = clock;
  }

  /** Monthly run (default 03:30 on day 1 of each month, Vietnam time) under ShedLock. */
  @Scheduled(cron = "${app.attendance.punch-location-purge-cron:0 30 3 1 * *}", zone = ZONE)
  @SchedulerLock(name = LOCK_KEY, lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
  public void scheduledRun() {
    purgeExpiredLocations(clock.instant());
  }

  /**
   * Clears {@code client_ip}, {@code latitude}, and {@code longitude} for punches in timesheets
   * closed strictly before {@code now - 12 months} in Vietnam time.
   *
   * @param now current instant
   * @return total number of updated punch rows
   */
  public int purgeExpiredLocations(Instant now) {
    UUID groupId = organization.groupId();
    TenantContext wholeGroup = TenantContext.wholeGroup(groupId);
    Instant cutoff =
        ZonedDateTime.ofInstant(now, ZoneId.of(ZONE)).minusMonths(RETENTION_MONTHS).toInstant();
    Integer total =
        tenant.callAs(
            wholeGroup,
            () ->
                ownTransaction.execute(status -> {
                  TenantSessions.apply(entityManager, wholeGroup);
                  timesheets.acquireMonthLock(LOCK_KEY);
                  return runInTransaction(cutoff);
                }));
    int count = total == null ? 0 : total;
    if (count > 0) {
      LOG.info("Purged IP/GPS locations from {} punch row(s) closed before {}", count, cutoff);
    }
    return count;
  }

  private int runInTransaction(Instant cutoff) {
    int total = 0;
    for (UUID companyId : organization.companyIds()) {
      int updated = punches.purgeExpiredLocationsForCompany(companyId, cutoff);
      if (updated > 0) {
        audit.record(
            new AuditEntry(
                companyId,
                SYSTEM,
                AuditAction.UPDATE,
                "ATTENDANCE_PUNCH",
                companyId,
                List.of("client_ip", "latitude", "longitude", "purged=" + updated)));
        total += updated;
      }
    }
    return total;
  }
}
