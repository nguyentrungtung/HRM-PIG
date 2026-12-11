package vn.hrmpig.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.organization.internal.dto.CompanyRequest;
import vn.hrmpig.organization.internal.dto.UnitRequest;
import vn.hrmpig.organization.internal.dto.UnitResponse;
import vn.hrmpig.organization.internal.entity.Unit;
import vn.hrmpig.organization.internal.entity.UnitType;
import vn.hrmpig.organization.internal.repository.GroupRepository;
import vn.hrmpig.organization.internal.repository.UnitRepository;
import vn.hrmpig.organization.internal.service.CompanyService;
import vn.hrmpig.organization.internal.service.UnitService;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.support.IntegrationTestSupport;

/** AC1, AC2 (SEC-08): company A never sees company B — in the application and in PostgreSQL. */
@SpringBootTest
class TenantIsolationIntegrationTest extends IntegrationTestSupport {

  @Autowired private CurrentTenant currentTenant;
  @Autowired private OrganizationFacade organization;
  @Autowired private CompanyService companies;
  @Autowired private UnitService units;
  @Autowired private UnitRepository unitRepository;
  @Autowired private TransactionTemplate transaction;
  @Autowired private GroupRepository groups;

  private UUID groupId;
  private UUID companyA;
  private UUID companyB;
  private UUID unitB;

  @BeforeEach
  void twoCompanies() {
    groupId = organization.groupId();
    currentTenant.runAs(
        TenantContext.wholeGroup(groupId),
        () -> {
          companyA = companies.create(company()).id();
          companyB = companies.create(company()).id();
          units.create(companyA, unit("HN"));
          unitB = units.create(companyB, unit("HCM")).id();
        });
  }

  @Test
  void firstCompanyContextSeesOnlyItsUnits() {
    TenantContext onlyA = TenantContext.companies(groupId, Set.of(companyA));

    List<Unit> visible =
        currentTenant.callAs(onlyA, () -> transaction.execute(s -> unitRepository.findAll()));
    List<UnitResponse> listA = currentTenant.callAs(onlyA, () -> units.list(companyA));

    assertThat(visible)
        .isNotEmpty()
        .allSatisfy(u -> assertThat(u.getCompanyId()).isEqualTo(companyA));
    assertThat(listA).hasSize(1);
    assertThat(currentTenant.callAs(onlyA, () -> unitRepository.findById(unitB))).isEmpty();
    assertThatThrownBy(() -> currentTenant.runAs(onlyA, () -> units.list(companyB)))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.NOT_FOUND));
    assertThatThrownBy(
            () -> currentTenant.runAs(onlyA, () -> units.create(companyB, unit("X" + code()))))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void rlsBlocksOtherCompanyEvenWithoutAppFilter() throws SQLException {
    try (Connection app = appConnection()) {
      setContext(app, groupId.toString(), companyA.toString(), "false");

      List<UUID> companiesOfRows = new ArrayList<>();
      try (Statement st = app.createStatement();
          ResultSet rs = st.executeQuery("select company_id from org_unit")) {
        while (rs.next()) {
          companiesOfRows.add(rs.getObject(1, UUID.class));
        }
      }
      assertThat(companiesOfRows).isNotEmpty().containsOnly(companyA);
      assertThat(count(app, "select count(*) from org_company")).isEqualTo(1);

      assertThatThrownBy(() -> insertUnit(app, companyB))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("row-level security");
    }
  }

  @Test
  void noTenantContextSeesNothing() throws SQLException {
    try (Connection app = appConnection()) {
      assertThat(count(app, "select count(*) from org_company")).isZero();
      assertThat(count(app, "select count(*) from org_unit")).isZero();

      setContext(app, UUID.randomUUID().toString(), "", "true"); // another group
      assertThat(count(app, "select count(*) from org_company")).isZero();
    }
    List<Unit> none = transaction.execute(s -> unitRepository.findAll());
    assertThat(none).isEmpty();
  }

  @Test
  void applicationIsNotTheTableOwner() throws SQLException {
    try (Connection app = appConnection();
        Statement st = app.createStatement();
        ResultSet rs =
            st.executeQuery(
                "select rolsuper, rolbypassrls from pg_roles where rolname = current_user")) {
      assertThat(rs.next()).isTrue();
      assertThat(rs.getBoolean(1)).isFalse();
      assertThat(rs.getBoolean(2)).isFalse();
    }
  }

  @Test
  void groupCreationIsIdempotentUnderConcurrency() throws Exception {
    final String code = "G" + code();
    final int instances = 4;
    ExecutorService pool = Executors.newFixedThreadPool(instances);
    CountDownLatch go = new CountDownLatch(1);
    List<Future<?>> starts = new ArrayList<>();
    try {
      for (int i = 0; i < instances; i++) {
        starts.add(
            pool.submit(() -> {
              go.await();
              transaction.executeWithoutResult(s -> groups.insertIfAbsent(code, "Tập đoàn"));
              return null;
            }));
      }
      go.countDown();
      for (Future<?> start : starts) {
        start.get(30, TimeUnit.SECONDS);
      }

      assertThat(groups.findAll()).filteredOn(g -> g.getCode().equals(code)).hasSize(1);
    } finally {
      pool.shutdownNow();
      try (Connection owner =
              DriverManager.getConnection(
                  POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
          PreparedStatement delete =
              owner.prepareStatement("delete from org_group where code = ?")) {
        delete.setString(1, code);
        delete.executeUpdate();
      }
    }
  }

  private static Connection appConnection() throws SQLException {
    return DriverManager.getConnection(POSTGRES.getJdbcUrl(), "hrm_app", APP_DB_PASSWORD);
  }

  private static void setContext(Connection c, String group, String companies, String all)
      throws SQLException {
    try (PreparedStatement st =
        c.prepareStatement(
            "select set_config('app.group_id', ?, false), set_config('app.company_ids', ?, false),"
                + " set_config('app.all_companies', ?, false)")) {
      st.setString(1, group);
      st.setString(2, companies);
      st.setString(3, all);
      st.execute();
    }
  }

  private static long count(Connection c, String sql) throws SQLException {
    try (Statement st = c.createStatement();
        ResultSet rs = st.executeQuery(sql)) {
      rs.next();
      return rs.getLong(1);
    }
  }

  private void insertUnit(Connection c, UUID companyId) throws SQLException {
    try (PreparedStatement st =
        c.prepareStatement(
            "insert into org_unit (id, group_id, company_id, code, name, type, created_at,"
                + " updated_at) values (?, ?, ?, 'LEAK', 'Leak', 'BRANCH', now(), now())")) {
      st.setObject(1, UUID.randomUUID());
      st.setObject(2, groupId);
      st.setObject(3, companyId);
      st.executeUpdate();
    }
  }

  private static CompanyRequest company() {
    String code = code();
    return new CompanyRequest(code, "Công ty " + code, code, null, null, null);
  }

  private static UnitRequest unit(String code) {
    return new UnitRequest(code, "Đơn vị " + code, UnitType.BRANCH, null, null, null);
  }

  static String code() {
    return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
  }
}
