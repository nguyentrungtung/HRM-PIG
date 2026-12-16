package vn.hrmpig.organization.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.hrmpig.organization.UnitHeadDirectory;
import vn.hrmpig.organization.UnitMembershipCounter;
import vn.hrmpig.organization.internal.dto.OrgChartResponse;
import vn.hrmpig.organization.internal.entity.Company;
import vn.hrmpig.organization.internal.entity.CompanySettings;
import vn.hrmpig.organization.internal.entity.Unit;
import vn.hrmpig.organization.internal.entity.UnitType;
import vn.hrmpig.organization.internal.repository.CompanyRepository;
import vn.hrmpig.organization.internal.repository.UnitRepository;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

class OrgChartServiceTest {

  private static final UUID GROUP_ID = UUID.randomUUID();
  // 2026-12-16 18:00 UTC = 2026-12-17 01:00 Asia/Ho_Chi_Minh (verifies VN timezone boundary)
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-16T18:00:00Z"), ZoneOffset.UTC);
  private static final LocalDate VN_TODAY = LocalDate.of(2026, 12, 17);

  private final GroupService groups = mock(GroupService.class);
  private final CompanyRepository companies = mock(CompanyRepository.class);
  private final UnitRepository units = mock(UnitRepository.class);
  private final UnitHeadDirectory heads = mock(UnitHeadDirectory.class);
  private final UnitMembershipCounter counter = mock(UnitMembershipCounter.class);
  private final CurrentTenant tenant = new CurrentTenant(List.of());
  private final PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);

  private OrgChartService newService() {
    when(groups.groupId()).thenReturn(GROUP_ID);
    when(txManager.getTransaction(any(TransactionDefinition.class)))
        .thenAnswer(inv -> new SimpleTransactionStatus());
    return new OrgChartService(
        groups, companies, units, List.of(heads), List.of(counter), tenant, txManager, CLOCK);
  }

  @Test
  void rollsUpSubtreeEmployeeCounts() {
    final OrgChartService service = newService();
    Company company =
        withId(
            new Company(
                GROUP_ID,
                new CompanySettings("PIG", "Công ty PIG", "PIG", new short[] {6, 7}, 24)));
    Unit branch =
        withId(new Unit(GROUP_ID, company.getId(), null, "HN", "Chi nhánh HN", UnitType.BRANCH));
    UUID activeHeadId = UUID.randomUUID();
    branch.appointHead(activeHeadId);

    Unit dept =
        withId(
            new Unit(
                GROUP_ID, company.getId(), branch.getId(), "KD", "Phòng KD", UnitType.DEPARTMENT));
    UUID terminatedHeadId = UUID.randomUUID();
    dept.appointHead(terminatedHeadId);

    Unit team =
        withId(
            new Unit(
                GROUP_ID,
                company.getId(),
                dept.getId(),
                "KD-MB",
                "Tổ Miền Bắc",
                UnitType.DEPARTMENT));

    Unit standalone =
        withId(
            new Unit(GROUP_ID, company.getId(), null, "KT", "Phòng Kế toán", UnitType.DEPARTMENT));

    when(companies.findAllByOrderByNameAsc()).thenReturn(List.of(company));
    when(units.findAllByOrderByNameAsc()).thenReturn(List.of(branch, dept, team, standalone));
    when(heads.activeNames(any(), eq(VN_TODAY)))
        .thenAnswer(inv -> {
          assertThat(tenant.get()).isEqualTo(TenantContext.wholeGroup(GROUP_ID));
          return Map.of(activeHeadId, "Nguyễn Văn Giám Đốc");
        });
    when(counter.countActiveByUnits(any(), eq(VN_TODAY)))
        .thenReturn(
            Map.of(
                branch.getId(), 2L,
                dept.getId(), 3L,
                team.getId(), 4L,
                standalone.getId(), 1L));

    OrgChartResponse chart = service.get(null);

    assertThat(chart.companies())
        .containsExactly(
            new OrgChartResponse.CompanyNode(company.getId(), "PIG", "Công ty PIG", 10L));
    Map<UUID, OrgChartResponse.UnitNode> byId =
        chart.units().stream()
            .collect(java.util.stream.Collectors.toMap(OrgChartResponse.UnitNode::id, u -> u));
    assertThat(byId.get(branch.getId()).directEmployeeCount()).isEqualTo(2L);
    assertThat(byId.get(branch.getId()).totalEmployeeCount()).isEqualTo(9L);
    assertThat(byId.get(branch.getId()).headName()).isEqualTo("Nguyễn Văn Giám Đốc");
    assertThat(byId.get(branch.getId()).headEmployeeId()).isEqualTo(activeHeadId);

    assertThat(byId.get(dept.getId()).directEmployeeCount()).isEqualTo(3L);
    assertThat(byId.get(dept.getId()).totalEmployeeCount()).isEqualTo(7L);
    assertThat(byId.get(dept.getId()).headName()).isNull();
    assertThat(byId.get(dept.getId()).headEmployeeId()).isNull();

    assertThat(byId.get(team.getId()).directEmployeeCount()).isEqualTo(4L);
    assertThat(byId.get(team.getId()).totalEmployeeCount()).isEqualTo(4L);

    assertThat(byId.get(standalone.getId()).directEmployeeCount()).isEqualTo(1L);
    assertThat(byId.get(standalone.getId()).totalEmployeeCount()).isEqualTo(1L);
    assertThat(byId.get(standalone.getId()).headName()).isNull();

    // Batch queries only (no N+1)
    verify(counter, times(1)).countActiveByUnits(any(), eq(VN_TODAY));
    verify(heads, times(1)).activeNames(any(), eq(VN_TODAY));
    verify(txManager).commit(any(TransactionStatus.class));
  }

  @Test
  void filtersByCompanyIdAndReturnsEmptyWhenUnknown() {
    OrgChartService service = newService();
    UUID missingCompanyId = UUID.randomUUID();
    when(companies.findById(missingCompanyId)).thenReturn(Optional.empty());

    OrgChartResponse empty = service.get(missingCompanyId);

    assertThat(empty.companies()).isEmpty();
    assertThat(empty.units()).isEmpty();
  }

  private static <T> T withId(T entity) {
    ReflectionTestUtils.setField(entity, "id", UUID.randomUUID());
    return entity;
  }
}
