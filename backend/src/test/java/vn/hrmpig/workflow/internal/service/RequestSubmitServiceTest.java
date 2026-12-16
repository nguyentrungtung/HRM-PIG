package vn.hrmpig.workflow.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.workflow.LeaveBalancePort;
import vn.hrmpig.workflow.PeriodLockPort;
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.dto.SubmitRequestRequest;
import vn.hrmpig.workflow.internal.entity.ApproverKind;
import vn.hrmpig.workflow.internal.entity.ConditionOperator;
import vn.hrmpig.workflow.internal.entity.FieldType;
import vn.hrmpig.workflow.internal.entity.Request;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RequestStatus;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.entity.RouteStep;
import vn.hrmpig.workflow.internal.entity.StepState;
import vn.hrmpig.workflow.internal.repository.RequestRepository;

/** Unit tests for {@link RequestService} (AC3, conditional step skipping). */
class RequestSubmitServiceTest {

  private static final UUID GROUP_ID = UUID.randomUUID();
  private static final UUID COMPANY_ID = UUID.randomUUID();
  private static final UUID UNIT_ID = UUID.randomUUID();
  private static final UUID ACCOUNT_ID = UUID.randomUUID();
  private static final UUID EMPLOYEE_ID = UUID.randomUUID();

  private RequestTypeService types;
  private RequestRepository requests;
  private EmployeeFacade employees;
  private ApproverResolver resolver;
  private LeaveBalancePort leaveBalance;
  private PeriodLockPort periodLock;
  private ApplicationEventPublisher events;
  private RequestService service;

  @BeforeEach
  void setUp() {
    types = mock(RequestTypeService.class);
    requests = mock(RequestRepository.class);
    employees = mock(EmployeeFacade.class);
    resolver = mock(ApproverResolver.class);
    leaveBalance = mock(LeaveBalancePort.class);
    periodLock = mock(PeriodLockPort.class);
    events = mock(ApplicationEventPublisher.class);

    CallerAccess caller =
        new CallerAccess(
            ACCOUNT_ID,
            "nv@example.com",
            false,
            Map.of(COMPANY_ID, Set.of(Feature.REQUESTS + ":" + Action.CREATE)),
            DataScope.none());
    CurrentAccess currentAccess = () -> Optional.of(caller);
    WorkflowGuard guard = new WorkflowGuard(currentAccess);
    service =
        new RequestService(
            types,
            requests,
            new RequestRouteFreezer(resolver),
            new RequestPolicies(employees, leaveBalance, periodLock, new CalendarDayCount()),
            guard,
            events,
            Clock.systemUTC());

    when(employees.profileByAccount(ACCOUNT_ID))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    EMPLOYEE_ID, COMPANY_ID, UNIT_ID, "Nguyễn A", ACCOUNT_ID, null, true)));
    when(requests.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0, Request.class));
  }

  @Test
  void refusesLockedPeriod() {
    UUID periodId = UUID.randomUUID();
    UUID daysId = UUID.randomUUID();
    RequestType type = annualType(periodId, daysId);
    when(types.load(any())).thenReturn(type);
    when(periodLock.locked(COMPANY_ID, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 3)))
        .thenReturn(true);

    SubmitRequestRequest body =
        new SubmitRequestRequest(
            UUID.randomUUID(), Map.of(periodId, "2026-03-02/2026-03-03", daysId, "2"));

    assertThatThrownBy(() -> service.submit(COMPANY_ID, body))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex -> {
          BusinessException be = (BusinessException) ex;
          assertThat(be.getErrorCode()).isEqualTo(WorkflowErrorCode.PERIOD_LOCKED);
          assertThat(be.getMessage()).contains("HR");
        });
    verify(requests, never()).saveAndFlush(any());
  }

  @Test
  void skipsConditionalSteps() {
    UUID periodId = UUID.randomUUID();
    UUID daysId = UUID.randomUUID();
    RequestType type = annualType(periodId, daysId);
    when(types.load(any())).thenReturn(type);
    when(leaveBalance.remaining(COMPANY_ID, EMPLOYEE_ID, 2026)).thenReturn(new BigDecimal("10"));

    // Case 1: step 1 assigned, step 2 skipped
    ApproverResolver.Approver approver =
        new ApproverResolver.Approver(UUID.randomUUID(), UUID.randomUUID(), "Quản lý");
    when(resolver.resolve(any(), any(), any()))
        .thenReturn(
            List.of(
                new ApproverResolver.ResolvedStep(
                    1,
                    ApproverKind.DIRECT_MANAGER,
                    ApproverResolver.Outcome.ASSIGNED,
                    ApproverResolver.Note.NONE,
                    false,
                    List.of(approver)),
                new ApproverResolver.ResolvedStep(
                    2,
                    ApproverKind.PARENT_UNIT_HEAD,
                    ApproverResolver.Outcome.SKIPPED,
                    ApproverResolver.Note.CONDITION_NOT_MET,
                    false,
                    List.of())));

    SubmitRequestRequest body =
        new SubmitRequestRequest(
            UUID.randomUUID(), Map.of(periodId, "2026-03-02/2026-03-03", daysId, "2"));
    RequestResponse pending = service.submit(COMPANY_ID, body);
    assertThat(pending.status()).isEqualTo(RequestStatus.PENDING);
    assertThat(pending.steps().get(1).state()).isEqualTo(StepState.SKIPPED);
    verify(leaveBalance, never()).deduct(any(), any(), any(), any(int.class), any());

    // Case 2: all steps skipped → approved immediately and deducts leave
    when(resolver.resolve(any(), any(), any()))
        .thenReturn(
            List.of(
                new ApproverResolver.ResolvedStep(
                    1,
                    ApproverKind.PARENT_UNIT_HEAD,
                    ApproverResolver.Outcome.SKIPPED,
                    ApproverResolver.Note.CONDITION_NOT_MET,
                    false,
                    List.of())));
    RequestResponse approved = service.submit(COMPANY_ID, body);
    assertThat(approved.status()).isEqualTo(RequestStatus.APPROVED);
    verify(leaveBalance).deduct(GROUP_ID, COMPANY_ID, EMPLOYEE_ID, 2026, new BigDecimal("2"));
  }

  private static RequestType annualType(UUID periodId, UUID daysId) {
    RequestType type =
        new RequestType(
            GROUP_ID, COMPANY_ID, RequestTypeTemplate.ANNUAL_LEAVE, RequestTypeStatus.ACTIVE);
    type.define(
        "Nghỉ phép năm",
        null,
        List.of(
            new RequestField(
                periodId, "Từ ngày – đến ngày", FieldType.DATE_RANGE, true, List.of(), "period"),
            new RequestField(daysId, "Số ngày nghỉ", FieldType.NUMBER, true, List.of(), "days")),
        List.of(
            RouteStep.always(ApproverKind.DIRECT_MANAGER),
            new RouteStep(ApproverKind.PARENT_UNIT_HEAD, null, daysId, ConditionOperator.GT, "3")));
    return type;
  }
}
