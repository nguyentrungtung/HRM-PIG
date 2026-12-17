package vn.hrmpig.workflow.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.entity.Delegation;
import vn.hrmpig.workflow.internal.entity.DelegationStatus;
import vn.hrmpig.workflow.internal.entity.RequestStatus;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.repository.DelegationRepository;
import vn.hrmpig.workflow.internal.repository.RequestTypeRepository;

/** Unit tests for {@link RequestDevSeed} (TASK-082 AC4, AC5). */
class RequestDevSeedTest {

  // 2026-12-16T18:00:00Z is 2026-12-17 01:00 Asia/Ho_Chi_Minh (different calendar date from UTC)
  private static final Clock VN_NEXT_DAY_CLOCK =
      Clock.fixed(Instant.parse("2026-12-16T18:00:00Z"), ZoneOffset.UTC);
  private static final LocalDate EXPECTED_VN_TODAY = LocalDate.of(2026, 12, 17);

  private final RequestTypeRepository types = mock(RequestTypeRepository.class);
  private final DelegationRepository delegations = mock(DelegationRepository.class);
  private final OrganizationFacade organization = mock(OrganizationFacade.class);
  private final EmployeeFacade employees = mock(EmployeeFacade.class);
  private final RequestService requests = mock(RequestService.class);
  private final RequestDecisionService decisions = mock(RequestDecisionService.class);

  private final UUID groupId = UUID.randomUUID();
  private final UUID companyId = UUID.randomUUID();
  private final UUID unitId = UUID.randomUUID();
  private final UUID hrEmpId = UUID.randomUUID();
  private final UUID managerEmpId = UUID.randomUUID();
  private final UUID staffEmpId = UUID.randomUUID();
  private final UUID hrAccountId = UUID.randomUUID();
  private final UUID managerAccountId = UUID.randomUUID();
  private final UUID staffAccountId = UUID.randomUUID();

  private RequestDevSeed seeder;

  @BeforeEach
  void setUp() {
    seeder =
        new RequestDevSeed(
            types, delegations, organization, employees, requests, decisions, VN_NEXT_DAY_CLOCK);
    when(organization.groupId()).thenReturn(groupId);
    RequestType annual =
        new RequestType(
            groupId, companyId, RequestTypeTemplate.ANNUAL_LEAVE, RequestTypeStatus.ACTIVE);
    ReflectionTestUtils.setField(annual, "id", UUID.randomUUID());
    when(types.findByCompanyId(companyId)).thenReturn(List.of(annual));
    when(requests.submitFor(any(), eq(companyId), any()))
        .thenAnswer(inv ->
            new RequestResponse(
                UUID.randomUUID(),
                companyId,
                annual.getId(),
                "Nghỉ phép năm",
                RequestTypeTemplate.ANNUAL_LEAVE,
                staffEmpId,
                staffAccountId,
                "Nhân viên",
                RequestStatus.PENDING,
                1,
                EXPECTED_VN_TODAY.plusDays(2),
                EXPECTED_VN_TODAY.plusDays(3),
                BigDecimal.TWO,
                VN_NEXT_DAY_CLOCK.instant(),
                null,
                0L,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of()));
  }

  @Test
  void usesVietnamClockAndSeedsUpcomingDelegationIdempotently() {
    when(employees.profile(staffEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    staffEmpId,
                    companyId,
                    unitId,
                    "Nhân viên",
                    staffAccountId,
                    managerEmpId,
                    true)));
    when(employees.profile(managerEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    managerEmpId, companyId, unitId, "Quản lý", managerAccountId, null, true)));
    when(employees.profile(hrEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    hrEmpId, companyId, unitId, "Chuyên viên HR", hrAccountId, null, true)));

    LocalDate expectedFrom = EXPECTED_VN_TODAY.plusDays(14);
    LocalDate expectedTo = EXPECTED_VN_TODAY.plusDays(17);
    when(delegations.existsOverlap(companyId, managerAccountId, expectedFrom, expectedTo))
        .thenReturn(false, true);

    seeder.seed(demoContext());

    ArgumentCaptor<Delegation> captor = ArgumentCaptor.forClass(Delegation.class);
    verify(delegations, times(1)).save(captor.capture());
    Delegation saved = captor.getValue();
    assertThat(saved.getDelegatorAccountId()).isEqualTo(managerAccountId);
    assertThat(saved.getDelegateAccountId()).isEqualTo(hrAccountId);
    assertThat(saved.getFromDate()).isEqualTo(expectedFrom);
    assertThat(saved.getToDate()).isEqualTo(expectedTo);
    assertThat(saved.getStatus()).isEqualTo(DelegationStatus.ACTIVE);

    // Second run with overlapping delegation already present skips inserting a duplicate
    seeder.seed(demoContext());
    verify(delegations, times(1)).save(any(Delegation.class));
  }

  @Test
  void skipsSafelyWhenDemoAccountsAreMissing() {
    when(employees.profile(staffEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    staffEmpId, companyId, unitId, "Nhân viên", null, managerEmpId, true)));
    when(employees.profile(managerEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(managerEmpId, companyId, unitId, "Quản lý", null, null, true)));

    seeder.seed(demoContext());

    verifyNoInteractions(requests, decisions, delegations);
    verify(delegations, never()).save(any());

    // When staff and manager have accounts but HR lacks an account, requests succeed and
    // delegation is skipped safely
    when(employees.profile(staffEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    staffEmpId,
                    companyId,
                    unitId,
                    "Nhân viên",
                    staffAccountId,
                    managerEmpId,
                    true)));
    when(employees.profile(managerEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    managerEmpId, companyId, unitId, "Quản lý", managerAccountId, null, true)));
    when(employees.profile(hrEmpId))
        .thenReturn(
            Optional.of(new EmployeeProfile(hrEmpId, companyId, unitId, "HR", null, null, true)));

    seeder.seed(demoContext());

    verify(requests, times(4)).submitFor(any(), eq(companyId), any());
    verify(delegations, never()).save(any());
  }

  private DevSeedContext demoContext() {
    DevSeedContext context = new DevSeedContext();
    context.putCompany("PIG", companyId);
    context.putUnit("PIG", "HN-KD", unitId);
    context.putManagedUnit("PIG", "HN-KD");
    context.putAccountHolder("PIG", "hr", hrEmpId);
    context.putAccountHolder("PIG", DevSeedContext.MANAGER_PREFIX, managerEmpId);
    context.putAccountHolder("PIG", DevSeedContext.STAFF_PREFIX, staffEmpId);
    return context;
  }
}
