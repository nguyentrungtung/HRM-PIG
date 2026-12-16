package vn.hrmpig.workflow.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.workflow.internal.entity.Delegation;
import vn.hrmpig.workflow.internal.repository.DelegationRepository;

/** Unit tests for {@link DelegationResolver} (US-15, AC15.1). */
class DelegationResolverTest {

  private static final UUID GROUP_ID = UUID.randomUUID();
  private static final UUID COMPANY_ID = UUID.randomUUID();
  private static final UUID UNIT_ID = UUID.randomUUID();
  private static final UUID SUBMITTER_ACCOUNT = UUID.randomUUID();
  private static final UUID X_ACCOUNT = UUID.randomUUID();
  private static final UUID X_EMPLOYEE = UUID.randomUUID();
  private static final UUID Y_ACCOUNT = UUID.randomUUID();
  private static final UUID Y_EMPLOYEE = UUID.randomUUID();

  @Test
  void resolvesActiveDelegationWithinRangeOnVietnamDate() {
    DelegationRepository repo = mock(DelegationRepository.class);
    EmployeeFacade employees = mock(EmployeeFacade.class);
    // 2026-03-11 01:00 Vietnam time = 2026-03-10 18:00 UTC -> must resolve as 2026-03-11
    Clock clock = Clock.fixed(Instant.parse("2026-03-10T18:00:00Z"), ZoneOffset.UTC);
    DelegationResolver resolver = new DelegationResolver(repo, employees, clock);

    Delegation d =
        new Delegation(
            GROUP_ID,
            COMPANY_ID,
            new Delegation.Party(X_ACCOUNT, X_EMPLOYEE, "Trần X"),
            new Delegation.Party(Y_ACCOUNT, Y_EMPLOYEE, "Lê Y"),
            LocalDate.of(2026, 3, 10),
            LocalDate.of(2026, 3, 14));
    when(repo.findActiveOnDate(eq(COMPANY_ID), any(), eq(LocalDate.of(2026, 3, 11))))
        .thenReturn(List.of(d));
    when(employees.profile(Y_EMPLOYEE))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    Y_EMPLOYEE, COMPANY_ID, UNIT_ID, "Lê Y", Y_ACCOUNT, null, true)));

    List<DelegationResolver.ResolvedApprover> resolved =
        resolver.apply(
            COMPANY_ID,
            SUBMITTER_ACCOUNT,
            false,
            List.of(new ApproverResolver.Approver(X_ACCOUNT, X_EMPLOYEE, "Trần X")));

    assertThat(resolved).hasSize(1);
    assertThat(resolved.get(0).accountId()).isEqualTo(Y_ACCOUNT);
    assertThat(resolved.get(0).employeeId()).isEqualTo(Y_EMPLOYEE);
    assertThat(resolved.get(0).name()).isEqualTo("Lê Y");
    assertThat(resolved.get(0).delegatedFromAccountId()).isEqualTo(X_ACCOUNT);
    assertThat(resolved.get(0).delegatedFromName()).isEqualTo("Trần X");
  }

  @Test
  void skipsCompanyHrStepsAndSubmitterDelegateAndInactiveDelegate() {
    DelegationRepository repo = mock(DelegationRepository.class);
    EmployeeFacade employees = mock(EmployeeFacade.class);
    Clock clock = Clock.fixed(Instant.parse("2026-03-11T05:00:00Z"), ZoneOffset.UTC);
    DelegationResolver resolver = new DelegationResolver(repo, employees, clock);

    // 1) companyHr = true -> no delegation applied
    List<DelegationResolver.ResolvedApprover> hrResolved =
        resolver.apply(
            COMPANY_ID,
            SUBMITTER_ACCOUNT,
            true,
            List.of(new ApproverResolver.Approver(X_ACCOUNT, X_EMPLOYEE, "Trần X")));
    assertThat(hrResolved.get(0).accountId()).isEqualTo(X_ACCOUNT);
    assertThat(hrResolved.get(0).delegatedFromAccountId()).isNull();

    // 2) delegate == submitter -> keeps original approver X so submitter cannot self-approve
    Delegation d =
        new Delegation(
            GROUP_ID,
            COMPANY_ID,
            new Delegation.Party(X_ACCOUNT, X_EMPLOYEE, "Trần X"),
            new Delegation.Party(Y_ACCOUNT, Y_EMPLOYEE, "Lê Y"),
            LocalDate.of(2026, 3, 10),
            LocalDate.of(2026, 3, 14));
    when(repo.findActiveOnDate(eq(COMPANY_ID), any(), eq(LocalDate.of(2026, 3, 11))))
        .thenReturn(List.of(d));
    when(employees.profile(Y_EMPLOYEE))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    Y_EMPLOYEE, COMPANY_ID, UNIT_ID, "Lê Y", Y_ACCOUNT, null, true)));

    List<DelegationResolver.ResolvedApprover> selfSubmitResolved =
        resolver.apply(
            COMPANY_ID,
            Y_ACCOUNT,
            false,
            List.of(new ApproverResolver.Approver(X_ACCOUNT, X_EMPLOYEE, "Trần X")));
    assertThat(selfSubmitResolved.get(0).accountId()).isEqualTo(X_ACCOUNT);
    assertThat(selfSubmitResolved.get(0).delegatedFromAccountId()).isNull();

    // 3) inactive delegate -> falls back to X
    when(employees.profile(Y_EMPLOYEE))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    Y_EMPLOYEE, COMPANY_ID, UNIT_ID, "Lê Y", Y_ACCOUNT, null, false)));
    List<DelegationResolver.ResolvedApprover> inactiveResolved =
        resolver.apply(
            COMPANY_ID,
            SUBMITTER_ACCOUNT,
            false,
            List.of(new ApproverResolver.Approver(X_ACCOUNT, X_EMPLOYEE, "Trần X")));
    assertThat(inactiveResolved.get(0).accountId()).isEqualTo(X_ACCOUNT);
    assertThat(inactiveResolved.get(0).delegatedFromAccountId()).isNull();
  }
}
