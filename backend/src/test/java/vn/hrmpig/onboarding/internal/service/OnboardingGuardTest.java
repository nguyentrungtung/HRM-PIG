package vn.hrmpig.onboarding.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.internal.entity.Checklist;

/** TC-07 (TASK-079, SEC-07): fail-closed scope guard when subject employee profile is missing. */
class OnboardingGuardTest {

  @Test
  void failsClosedForUnitScopedCallerWhenSubjectProfileIsMissing() {
    UUID groupId = UUID.randomUUID();
    UUID companyId = UUID.randomUUID();
    UUID unitId = UUID.randomUUID();
    UUID employeeId = UUID.randomUUID();

    CurrentAccess access = mock(CurrentAccess.class);
    IdentityFacade identity = mock(IdentityFacade.class);
    EmployeeFacade employees = mock(EmployeeFacade.class);
    when(employees.profile(employeeId)).thenReturn(Optional.empty());

    Checklist checklist =
        new Checklist(
            groupId,
            companyId,
            employeeId,
            null,
            ChecklistKind.OFFBOARDING,
            LocalDate.of(2027, 4, 1));
    OnboardingGuard guard = new OnboardingGuard(access, identity, employees);

    CallerAccess unitManager =
        new CallerAccess(
            UUID.randomUUID(),
            "mgr@example.com",
            false,
            Map.of(companyId, Set.of("ONBOARDING:VIEW", "ONBOARDING:UPDATE")),
            new DataScope(
                false, Map.of(companyId, new CompanyReach(false, Set.of(unitId), false))));
    when(access.get()).thenReturn(Optional.of(unitManager));

    assertThat(guard.canManageChecklist(unitManager, checklist)).isFalse();
    assertThatThrownBy(() -> guard.requireManageChecklist(checklist))
        .isInstanceOf(AccessDeniedException.class);

    CallerAccess selfScoped =
        new CallerAccess(
            UUID.randomUUID(),
            "self@example.com",
            false,
            Map.of(companyId, Set.of("ONBOARDING:VIEW", "ONBOARDING:UPDATE")),
            new DataScope(false, Map.of(companyId, new CompanyReach(false, Set.of(), true))));
    when(access.get()).thenReturn(Optional.of(selfScoped));

    assertThat(guard.canManageChecklist(selfScoped, checklist)).isFalse();
    assertThatThrownBy(() -> guard.requireManageChecklist(checklist))
        .isInstanceOf(AccessDeniedException.class);

    CallerAccess companyHr =
        new CallerAccess(
            UUID.randomUUID(),
            "hr@example.com",
            false,
            Map.of(companyId, Set.of("ONBOARDING:VIEW", "ONBOARDING:UPDATE")),
            new DataScope(false, Map.of(companyId, new CompanyReach(true, Set.of(), false))));
    when(access.get()).thenReturn(Optional.of(companyHr));

    assertThat(guard.canManageChecklist(companyHr, checklist)).isTrue();
    assertThat(guard.requireManageChecklist(checklist)).isEqualTo(companyHr);

    CallerAccess groupHr =
        new CallerAccess(
            UUID.randomUUID(),
            "group-hr@example.com",
            false,
            Map.of(companyId, Set.of("ONBOARDING:VIEW", "ONBOARDING:UPDATE")),
            new DataScope(true, Map.of()));
    when(access.get()).thenReturn(Optional.of(groupHr));

    assertThat(guard.canManageChecklist(groupHr, checklist)).isTrue();
    assertThat(guard.requireManageChecklist(checklist)).isEqualTo(groupHr);
  }
}
