package vn.hrmpig.reporting.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.hrmpig.document.DocumentFacade;
import vn.hrmpig.document.ExpiringDocumentItem;
import vn.hrmpig.document.ExpiringDocumentsSummary;
import vn.hrmpig.employee.EmployeeDashboardStats;
import vn.hrmpig.employee.EmployeeDashboardStats.BirthdayEntry;
import vn.hrmpig.employee.EmployeeDashboardStats.DashboardQuery;
import vn.hrmpig.employee.EmployeeDashboardStats.MonthlyTrendPoint;
import vn.hrmpig.employee.EmployeeDashboardStats.UnitCount;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.ExpiringContractItem;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.IdentityPermissions;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitSummary;
import vn.hrmpig.reporting.internal.dto.HeadcountReportResponse.Scope;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.workflow.WorkflowFacade;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequestSummaryItem;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequestsQuery;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequestsSummary;

/** Unit tests for HR dashboard period resolution, unit subtree filter, item capping and errors. */
class HrDashboardServiceTest {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  @Test
  void computesBoundaryDatesUnitSubtreeAndCapsItemLists() {
    UUID groupId = UUID.randomUUID();
    UUID companyId = UUID.randomUUID();
    UUID parentUnit = UUID.randomUUID();
    UUID childUnit = UUID.randomUUID();

    final OrganizationFacade org = mock(OrganizationFacade.class);
    final EmployeeFacade emp = mock(EmployeeFacade.class);
    final DocumentFacade doc = mock(DocumentFacade.class);
    final WorkflowFacade wf = mock(WorkflowFacade.class);
    final CurrentAccess access = mock(CurrentAccess.class);
    final CurrentTenant tenant = new CurrentTenant(List.of());
    final PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
    when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

    CallerAccess hrCaller =
        new CallerAccess(
            UUID.randomUUID(),
            "hr@example.com",
            false,
            Map.of(
                companyId,
                Set.of(
                    IdentityPermissions.authority(Feature.REPORTS, Action.VIEW),
                    IdentityPermissions.authority(Feature.DOCUMENTS, Action.VIEW),
                    IdentityPermissions.authority(Feature.REQUESTS, Action.VIEW))),
            Set.of(),
            new DataScope(false, Map.of(companyId, new CompanyReach(true, Set.of(), false))));

    when(access.get()).thenReturn(Optional.of(hrCaller));
    when(org.groupId()).thenReturn(groupId);
    when(org.unitCompanyId(parentUnit)).thenReturn(Optional.of(companyId));
    when(org.unitSubtree(parentUnit)).thenReturn(Set.of(parentUnit, childUnit));
    when(org.units(companyId))
        .thenReturn(
            List.of(
                new UnitSummary(parentUnit, companyId, null, "KD", "Phòng Kinh doanh"),
                new UnitSummary(childUnit, companyId, parentUnit, "KD-1", "Tổ Bán hàng 1")));

    final LocalDate today = LocalDate.of(2027, 3, 15);
    final Clock fixedClock = Clock.fixed(today.atStartOfDay(VN_ZONE).toInstant(), VN_ZONE);

    List<ExpiringContractItem> contracts = new ArrayList<>();
    List<ExpiringDocumentsSummary.Item> docs = new ArrayList<>();
    List<BirthdayEntry> birthdays = new ArrayList<>();
    List<PendingRequestSummaryItem> pending = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      UUID empId = UUID.randomUUID();
      contracts.add(
          new ExpiringContractItem(
              UUID.randomUUID(),
              empId,
              "NV" + i,
              "Nhân viên " + i,
              childUnit,
              null,
              "HD-" + i,
              today.plusDays(i)));
      docs.add(
          new ExpiringDocumentsSummary.Item(
              new ExpiringDocumentItem(
                  UUID.randomUUID(),
                  empId,
                  "Nhân viên " + i,
                  childUnit,
                  null,
                  "Chứng chỉ",
                  "cert-" + i + ".pdf",
                  false,
                  today.plusDays(i)),
              true));
      birthdays.add(
          new BirthdayEntry(empId, "NV" + i, "Nhân viên " + i, childUnit, 3, (i % 28) + 1));
      pending.add(
          new PendingRequestSummaryItem(
              UUID.randomUUID(),
              empId,
              "Nhân viên " + i,
              "Nghỉ phép năm",
              "PENDING",
              today,
              today.plusDays(1),
              Instant.parse("2027-03-10T02:00:00Z")));
    }

    when(emp.hrDashboardStats(any()))
        .thenReturn(
            new EmployeeDashboardStats(
                10,
                2,
                1,
                11,
                1,
                5,
                4,
                1,
                6,
                5,
                0,
                List.of(new UnitCount(parentUnit, 4), new UnitCount(childUnit, 7)),
                12,
                contracts,
                14,
                birthdays,
                List.of(
                    new MonthlyTrendPoint("2026-10", 8, 1, 0, 9),
                    new MonthlyTrendPoint("2026-11", 9, 1, 0, 10),
                    new MonthlyTrendPoint("2026-12", 10, 0, 0, 10),
                    new MonthlyTrendPoint("2027-01", 10, 1, 1, 10),
                    new MonthlyTrendPoint("2027-02", 10, 0, 0, 10),
                    new MonthlyTrendPoint("2027-03", 10, 2, 1, 11))));
    when(doc.expiringSummary(any())).thenReturn(new ExpiringDocumentsSummary(true, 13, docs));
    when(wf.pendingSummary(any())).thenReturn(new PendingRequestsSummary(true, 15, pending));

    ReportingGuard guard = new ReportingGuard(access, org);
    HrDashboardService service =
        new HrDashboardService(org, emp, doc, wf, guard, tenant, tx, fixedClock);

    // 1. Invalid month -> 400 REPORTING_INVALID_MONTH
    assertThatThrownBy(() -> service.dashboard("2027-13", companyId, null))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ReportingErrorCode.INVALID_MONTH);

    // 2. Valid current-month query with parentUnit -> expands subtree and passes boundary dates
    HrDashboardResponse res = service.dashboard("2027-03", companyId, parentUnit);

    ArgumentCaptor<DashboardQuery> empQueryCaptor = ArgumentCaptor.forClass(DashboardQuery.class);
    verify(emp).hrDashboardStats(empQueryCaptor.capture());
    DashboardQuery empQuery = empQueryCaptor.getValue();
    assertThat(empQuery.unitFilter()).containsExactlyInAnyOrder(parentUnit, childUnit);
    assertThat(empQuery.start()).isEqualTo(LocalDate.of(2027, 3, 1));
    assertThat(empQuery.end()).isEqualTo(LocalDate.of(2027, 3, 31));
    assertThat(empQuery.asOf()).isEqualTo(LocalDate.of(2027, 3, 15));
    assertThat(empQuery.today()).isEqualTo(LocalDate.of(2027, 3, 15));
    assertThat(empQuery.expiringWithinDays()).isEqualTo(30);
    assertThat(empQuery.limit()).isEqualTo(10);

    ArgumentCaptor<ExpiringDocumentsSummary.Query> docQueryCaptor =
        ArgumentCaptor.forClass(ExpiringDocumentsSummary.Query.class);
    verify(doc).expiringSummary(docQueryCaptor.capture());
    assertThat(docQueryCaptor.getValue().from()).isEqualTo(LocalDate.of(2027, 3, 15));
    assertThat(docQueryCaptor.getValue().to()).isEqualTo(LocalDate.of(2027, 4, 14));
    assertThat(docQueryCaptor.getValue().unitFilter())
        .containsExactlyInAnyOrder(parentUnit, childUnit);

    ArgumentCaptor<PendingRequestsQuery> wfQueryCaptor =
        ArgumentCaptor.forClass(PendingRequestsQuery.class);
    verify(wf).pendingSummary(wfQueryCaptor.capture());
    assertThat(wfQueryCaptor.getValue().unitFilter())
        .containsExactlyInAnyOrder(parentUnit, childUnit);

    assertThat(res.scope()).isEqualTo(Scope.UNIT);
    assertThat(res.kpis().opening()).isEqualTo(10);
    assertThat(res.kpis().joined()).isEqualTo(2);
    assertThat(res.kpis().left()).isEqualTo(1);
    assertThat(res.kpis().closing()).isEqualTo(11);
    assertThat(res.kpis().turnoverRatePct()).isEqualTo(9.52);
    assertThat(res.unitBreakdown()).hasSize(2);
    assertThat(res.unitBreakdown().get(0).unitCode()).isEqualTo("KD");
    assertThat(res.expiringContracts().totalCount()).isEqualTo(12);
    assertThat(res.expiringContracts().items()).hasSize(10);
    assertThat(res.expiringDocuments().totalCount()).isEqualTo(13);
    assertThat(res.expiringDocuments().items()).hasSize(10);
    assertThat(res.birthdays().totalCount()).isEqualTo(14);
    assertThat(res.birthdays().items()).hasSize(10);
    assertThat(res.pendingRequests().totalCount()).isEqualTo(15);
    assertThat(res.pendingRequests().items()).hasSize(10);
    assertThat(res.monthlyTrend()).hasSize(6);
    assertThat(res.monthlyTrend().get(0).month()).isEqualTo("2026-10");
    assertThat(res.monthlyTrend().get(0).closing()).isEqualTo(9);
    assertThat(res.monthlyTrend().get(0).turnoverRatePct()).isEqualTo(0.0);
    assertThat(res.monthlyTrend().get(5).month()).isEqualTo("2027-03");
    assertThat(res.monthlyTrend().get(5).joined()).isEqualTo(2);
    assertThat(res.monthlyTrend().get(5).left()).isEqualTo(1);
    assertThat(res.monthlyTrend().get(5).turnoverRatePct()).isEqualTo(9.52);
  }

  @Test
  void rejectsUnitFilterWithoutResolvedCompanyAndUnknownUnit() {
    UUID groupId = UUID.randomUUID();
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    UUID unitId = UUID.randomUUID();

    final OrganizationFacade org = mock(OrganizationFacade.class);
    final EmployeeFacade emp = mock(EmployeeFacade.class);
    final DocumentFacade doc = mock(DocumentFacade.class);
    final WorkflowFacade wf = mock(WorkflowFacade.class);
    final CurrentAccess access = mock(CurrentAccess.class);
    final CurrentTenant tenant = new CurrentTenant(List.of());
    final PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
    when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

    CallerAccess groupCaller =
        new CallerAccess(
            UUID.randomUUID(),
            "group@example.com",
            false,
            Map.of(),
            Set.of(IdentityPermissions.authority(Feature.REPORTS, Action.VIEW)),
            new DataScope(true, Map.of()));
    when(access.get()).thenReturn(Optional.of(groupCaller));
    when(org.groupId()).thenReturn(groupId);
    when(org.companyIds()).thenReturn(List.of(companyA, companyB));
    when(org.unitCompanyId(unitId)).thenReturn(Optional.of(companyB));

    Clock fixedClock =
        Clock.fixed(LocalDate.of(2027, 3, 15).atStartOfDay(VN_ZONE).toInstant(), VN_ZONE);
    ReportingGuard guard = new ReportingGuard(access, org);
    HrDashboardService service =
        new HrDashboardService(org, emp, doc, wf, guard, tenant, tx, fixedClock);

    // unitId without companyId when viewing whole group -> 400 REPORTING_UNIT_REQUIRES_COMPANY
    assertThatThrownBy(() -> service.dashboard("2027-03", null, unitId))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ReportingErrorCode.UNIT_REQUIRES_COMPANY);

    // unitId belonging to companyB when filtering companyA -> 404 NOT_FOUND
    assertThatThrownBy(() -> service.dashboard("2027-03", companyA, unitId))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(CommonErrorCode.NOT_FOUND);
  }
}
