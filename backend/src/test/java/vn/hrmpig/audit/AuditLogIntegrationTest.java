package vn.hrmpig.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.internal.dto.CompanyRequest;
import vn.hrmpig.organization.internal.service.CompanyService;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.web.ClientIp;
import vn.hrmpig.support.IntegrationTestSupport;

/** TC-13 (TASK-017, BR-20): entries are written in the caller's transaction and never changed. */
@SpringBootTest
class AuditLogIntegrationTest extends IntegrationTestSupport {

  @Autowired private AuditFacade audit;
  @Autowired private CurrentTenant currentTenant;
  @Autowired private OrganizationFacade organization;
  @Autowired private CompanyService companies;
  @Autowired private TransactionTemplate transaction;

  private UUID groupId;
  private UUID companyA;
  private UUID companyB;

  @BeforeEach
  void twoCompanies() {
    groupId = organization.groupId();
    currentTenant.runAs(
        TenantContext.wholeGroup(groupId),
        () -> {
          companyA = companies.create(company()).id();
          companyB = companies.create(company()).id();
        });
  }

  @Test
  void auditLogIsAppendOnly() throws SQLException {
    UUID entityId = UUID.randomUUID();
    UUID actorId = UUID.randomUUID();
    currentTenant.runAs(
        TenantContext.companies(groupId, Set.of(companyA)),
        () ->
            transaction.executeWithoutResult(s ->
                audit.record(
                    new AuditEntry(
                        companyA,
                        new AuditEntry.Actor(actorId, "hr@example.test"),
                        AuditAction.VIEW_SENSITIVE,
                        "EMPLOYEE",
                        entityId,
                        List.of("nationalId", "taxCode")))));

    Map<String, Object> row =
        owner()
            .queryForMap(
                "select group_id, company_id, actor_id, actor_email, action, entity_type,"
                    + " array_to_string(fields, ',') as fields, occurred_at"
                    + " from audit_log where entity_id = ?",
                entityId);
    assertThat(row)
        .containsEntry("group_id", groupId)
        .containsEntry("company_id", companyA)
        .containsEntry("actor_id", actorId)
        .containsEntry("actor_email", "hr@example.test")
        .containsEntry("action", "VIEW_SENSITIVE")
        .containsEntry("entity_type", "EMPLOYEE")
        .containsEntry("fields", "nationalId,taxCode");
    assertThat(row.get("occurred_at")).isNotNull();

    try (Connection app = appConnection(companyA)) {
      assertThat(count(app, entityId)).isEqualTo(1);
      assertThatThrownBy(() -> execute(app, "update audit_log set action = 'CREATE'", entityId))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("permission denied");
      assertThatThrownBy(() -> execute(app, "delete from audit_log", entityId))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("permission denied");
    }
    try (Connection other = appConnection(companyB)) {
      assertThat(count(other, entityId)).isZero(); // RLS: another company does not see it
    }
  }

  @Test
  void entryRollsBackWithTheCallersTransaction() {
    UUID entityId = UUID.randomUUID();
    assertThatThrownBy(() ->
            currentTenant.runAs(
                TenantContext.companies(groupId, Set.of(companyA)),
                () ->
                    transaction.executeWithoutResult(s -> {
                      audit.record(
                          new AuditEntry(
                              companyA,
                              new AuditEntry.Actor(UUID.randomUUID(), "a@example.test"),
                              AuditAction.UPDATE,
                              "EMPLOYEE",
                              entityId,
                              List.of("phone")));
                      throw new IllegalStateException("caller failed");
                    })))
        .hasMessage("caller failed");

    assertThat(
            owner()
                .queryForObject(
                    "select count(*) from audit_log where entity_id = ?", Long.class, entityId))
        .isZero();
  }

  @Test
  void recordsClientIpAndRemainsAppendOnly() throws SQLException {
    UUID entityId = UUID.randomUUID();
    UUID actorId = UUID.randomUUID();
    try (var ignored = ClientIp.bind("198.51.100.77")) {
      currentTenant.runAs(
          TenantContext.companies(groupId, Set.of(companyA)),
          () ->
              transaction.executeWithoutResult(s ->
                  audit.record(
                      new AuditEntry(
                          companyA,
                          new AuditEntry.Actor(actorId, "sec@example.test"),
                          AuditAction.DELETE,
                          "ROLE",
                          entityId,
                          List.of("name")))));
    }

    Map<String, Object> row =
        owner()
            .queryForMap("select ip_address, action from audit_log where entity_id = ?", entityId);
    assertThat(row).containsEntry("ip_address", "198.51.100.77").containsEntry("action", "DELETE");

    try (Connection app = appConnection(companyA)) {
      assertThat(count(app, entityId)).isEqualTo(1);
      assertThatThrownBy(() -> execute(app, "update audit_log set action = 'VIEW'", entityId))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("permission denied");
      assertThatThrownBy(() -> execute(app, "delete from audit_log", entityId))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("permission denied");
    }
  }

  @Test
  void allowsNullableCompanyIdVisibleOnlyToWholeGroupAndSupportsSearch() throws SQLException {
    UUID groupAuditEntity = UUID.randomUUID();
    UUID companyAuditEntity = UUID.randomUUID();
    UUID actorId = UUID.randomUUID();
    final Instant before = Instant.now().minusSeconds(5);

    try (var ignored = ClientIp.bind("203.0.113.10")) {
      currentTenant.runAs(
          TenantContext.wholeGroup(groupId),
          () ->
              transaction.executeWithoutResult(s -> {
                audit.record(
                    new AuditEntry(
                        null,
                        new AuditEntry.Actor(actorId, "auditor@example.test"),
                        AuditAction.VIEW,
                        "AUDIT_LOG",
                        groupAuditEntity,
                        List.of("from", "to")));
                audit.record(
                    new AuditEntry(
                        companyA,
                        new AuditEntry.Actor(null, "system"),
                        AuditAction.EXPORT,
                        "HEADCOUNT_REPORT",
                        companyAuditEntity,
                        List.of("month")));
              }));
    }

    // Company-scoped RLS cannot read company_id IS NULL rows
    try (Connection companyScoped = appConnection(companyA)) {
      assertThat(count(companyScoped, groupAuditEntity)).isZero();
      assertThat(count(companyScoped, companyAuditEntity)).isEqualTo(1);
    }

    // Whole-group RLS reads both
    try (Connection wholeGroup = wholeGroupConnection()) {
      assertThat(count(wholeGroup, groupAuditEntity)).isEqualTo(1);
    }

    // Search by entityIds, system actor, and time window
    PageResponse<AuditLogRecord> companyResult =
        currentTenant.callAs(
            TenantContext.companies(groupId, Set.of(companyA)),
            () ->
                transaction.execute(s ->
                    audit.search(
                        new AuditLogFilter(
                            null,
                            null,
                            true,
                            null,
                            Set.of(groupAuditEntity, companyAuditEntity),
                            AuditAction.EXPORT,
                            before,
                            Instant.now().plusSeconds(5)),
                        PageRequest.of(0, 20))));
    assertThat(companyResult.content())
        .hasSize(1)
        .first()
        .satisfies(rec -> {
          assertThat(rec.entityId()).isEqualTo(companyAuditEntity);
          assertThat(rec.actorId()).isNull();
          assertThat(rec.ipAddress()).isEqualTo("203.0.113.10");
        });

    List<AuditLogRecord> groupExport =
        currentTenant.callAs(
            TenantContext.wholeGroup(groupId),
            () ->
                transaction.execute(s ->
                    audit.listForExport(
                        new AuditLogFilter(
                            null,
                            actorId,
                            false,
                            "AUDIT_LOG",
                            Set.of(groupAuditEntity),
                            AuditAction.VIEW,
                            before,
                            Instant.now().plusSeconds(5)),
                        10)));
    assertThat(groupExport).hasSize(1);
    assertThat(groupExport.getFirst().companyId()).isNull();
  }

  private Connection wholeGroupConnection() throws SQLException {
    Connection app = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "hrm_app", APP_DB_PASSWORD);
    try (PreparedStatement set =
        app.prepareStatement(
            "select set_config('app.group_id', ?, false), set_config('app.company_ids', '', false),"
                + " set_config('app.all_companies', 'true', false)")) {
      set.setString(1, groupId.toString());
      set.execute();
    }
    return app;
  }

  private static long count(Connection app, UUID entityId) throws SQLException {
    try (PreparedStatement select =
        app.prepareStatement("select count(*) from audit_log where entity_id = ?")) {
      select.setObject(1, entityId);
      try (ResultSet rs = select.executeQuery()) {
        rs.next();
        return rs.getLong(1);
      }
    }
  }

  private static void execute(Connection app, String sql, UUID entityId) throws SQLException {
    try (PreparedStatement statement = app.prepareStatement(sql + " where entity_id = ?")) {
      statement.setObject(1, entityId);
      statement.executeUpdate();
    }
  }

  private Connection appConnection(UUID companyId) throws SQLException {
    Connection app = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "hrm_app", APP_DB_PASSWORD);
    try (PreparedStatement set =
        app.prepareStatement(
            "select set_config('app.group_id', ?, false), set_config('app.company_ids', ?, false),"
                + " set_config('app.all_companies', 'false', false)")) {
      set.setString(1, groupId.toString());
      set.setString(2, companyId.toString());
      set.execute();
    }
    return app;
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }

  private static CompanyRequest company() {
    String code = "A" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    return new CompanyRequest(code, "Audit " + code, code, null, null, null);
  }
}
