package vn.hrmpig.calendar;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.calendar.internal.entity.AttendeeTargetType;
import vn.hrmpig.calendar.internal.entity.CalendarAttendee;
import vn.hrmpig.calendar.internal.entity.CalendarAudienceType;
import vn.hrmpig.calendar.internal.entity.CalendarEvent;
import vn.hrmpig.calendar.internal.entity.CalendarEventScope;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;
import vn.hrmpig.calendar.internal.repository.CalendarAttendeeRepository;
import vn.hrmpig.calendar.internal.repository.CalendarEventRepository;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.internal.entity.RolePermission;
import vn.hrmpig.identity.internal.entity.RoleTemplate;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;
import vn.hrmpig.support.IntegrationTestSupport;

/** Verifies calendar schema, RLS isolation across companies, and CALENDAR role templates. */
@SpringBootTest(
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "management.health.mail.enabled=false"
    })
class CalendarRepositoryIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(901_000_000_000L);

  @Autowired private CalendarEventRepository events;
  @Autowired private CalendarAttendeeRepository attendees;
  @Autowired private OrganizationFacade organization;
  @Autowired private CurrentTenant tenant;
  @Autowired private TransactionTemplate tx;
  @Autowired private EntityManager entityManager;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  @Test
  void enforcesRowLevelSecurityAcrossCompanies() {
    UUID groupId = organization.groupId();
    UUID companyA = insertCompany(groupId, "CREPA");
    UUID companyB = insertCompany(groupId, "CREPB");
    UUID ownerA = UUID.randomUUID();
    UUID unitA = UUID.randomUUID();

    TenantContext ctxA = TenantContext.companies(groupId, Set.of(companyA));
    UUID savedId =
        tenant.callAs(
            ctxA,
            () ->
                tx.execute(s -> {
                  TenantSessions.apply(entityManager, ctxA);
                  CalendarEvent event =
                      events.saveAndFlush(
                          new CalendarEvent(
                              groupId,
                              companyA,
                              CalendarEventScope.COMPANY,
                              ownerA,
                              new CalendarEvent.Details(
                                  "Đào tạo PCCC",
                                  "Nội dung",
                                  "Hội trường",
                                  Instant.parse("2026-03-15T07:00:00Z"),
                                  Instant.parse("2026-03-15T08:00:00Z"),
                                  false,
                                  RecurrenceRule.NONE,
                                  null,
                                  30,
                                  CalendarAudienceType.TARGETED)));
                  attendees.saveAndFlush(
                      new CalendarAttendee(
                          groupId, companyA, event.getId(), AttendeeTargetType.UNIT, unitA));
                  return event.getId();
                }));

    TenantContext ctxB = TenantContext.companies(groupId, Set.of(companyB));
    tenant.runAs(
        ctxB,
        () ->
            tx.executeWithoutResult(s -> {
              TenantSessions.apply(entityManager, ctxB);
              assertThat(events.findById(savedId)).isEmpty();
              assertThat(attendees.findByEventId(savedId)).isEmpty();
            }));

    tenant.runAs(
        ctxA,
        () ->
            tx.executeWithoutResult(s -> {
              TenantSessions.apply(entityManager, ctxA);
              assertThat(events.findById(savedId)).isPresent();
              assertThat(attendees.findByEventId(savedId)).hasSize(1);
            }));
  }

  @Test
  void roleTemplatesGrantCalendarPermissionsAsApproved() {
    assertThat(RoleTemplate.ADMIN.permissions())
        .contains(
            new RolePermission(Feature.CALENDAR, Action.VIEW),
            new RolePermission(Feature.CALENDAR, Action.CREATE),
            new RolePermission(Feature.CALENDAR, Action.UPDATE),
            new RolePermission(Feature.CALENDAR, Action.DELETE),
            new RolePermission(Feature.CALENDAR, Action.APPROVE));
    assertThat(RoleTemplate.HR.permissions())
        .contains(
            new RolePermission(Feature.CALENDAR, Action.VIEW),
            new RolePermission(Feature.CALENDAR, Action.CREATE),
            new RolePermission(Feature.CALENDAR, Action.UPDATE),
            new RolePermission(Feature.CALENDAR, Action.DELETE))
        .doesNotContain(new RolePermission(Feature.CALENDAR, Action.APPROVE));
    assertThat(RoleTemplate.MANAGER.permissions())
        .contains(new RolePermission(Feature.CALENDAR, Action.VIEW))
        .doesNotContain(new RolePermission(Feature.CALENDAR, Action.CREATE));
    assertThat(RoleTemplate.EMPLOYEE.permissions())
        .contains(new RolePermission(Feature.CALENDAR, Action.VIEW))
        .doesNotContain(new RolePermission(Feature.CALENDAR, Action.CREATE));
  }

  private UUID insertCompany(UUID groupId, String prefix) {
    long n = SEQ.incrementAndGet();
    String code = prefix + String.format("%05d", n % 100_000L);
    UUID id = UUID.randomUUID();
    JdbcTemplate owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    owner.update(
        "insert into org_company (id, group_id, code, name, employee_code_prefix,"
            + " weekly_days_off, approval_reminder_hours, status, created_at, updated_at, version)"
            + " values (?, ?, ?, ?, ?, '{6,7}'::smallint[], 24, 'ACTIVE', now(), now(), 0)",
        id,
        groupId,
        code,
        "Công ty " + code,
        code);
    return id;
  }
}
