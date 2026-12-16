package vn.hrmpig.payroll.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.EmployeeTimesheetSummary;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.payroll.internal.dto.DryRunRequest;
import vn.hrmpig.payroll.internal.dto.DryRunResponse;
import vn.hrmpig.payroll.internal.dto.FormulaItemRequest;
import vn.hrmpig.payroll.internal.entity.FormulaItemKind;
import vn.hrmpig.payroll.internal.repository.FormulaSetRepository;
import vn.hrmpig.payroll.internal.service.formula.FormulaEvaluator;
import vn.hrmpig.payroll.internal.service.formula.FormulaParser;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator;
import vn.hrmpig.shared.BusinessException;

/** Unit tests for {@link DryRunService} (AC4, AC5, TC-04, TC-05, TC-12, TC-15). */
class DryRunServiceTest {

  private static final UUID COMPANY_ID = UUID.randomUUID();
  private static final UUID UNIT_ID = UUID.randomUUID();
  private static final UUID OTHER_UNIT_ID = UUID.randomUUID();
  private static final UUID EMP_ID = UUID.randomUUID();

  private EmployeeFacade employees;
  private AttendanceFacade attendance;
  private TaxTableService taxTables;
  private OvertimeRateService overtimeRates;
  private FormulaSetRepository formulaSets;
  private CurrentAccess currentAccess;
  private DryRunService service;

  @BeforeEach
  void setUp() {
    employees = mock(EmployeeFacade.class);
    attendance = mock(AttendanceFacade.class);
    taxTables = mock(TaxTableService.class);
    overtimeRates = mock(OvertimeRateService.class);
    formulaSets = mock(FormulaSetRepository.class);
    currentAccess = mock(CurrentAccess.class);

    PayrollGuard guard = new PayrollGuard(currentAccess);
    service =
        new DryRunService(
            guard,
            employees,
            attendance,
            formulaSets,
            taxTables,
            overtimeRates,
            new FormulaSetValidator(new FormulaParser()),
            new FormulaEvaluator(),
            JsonMapper.builder().build());

    CallerAccess unitScoped =
        new CallerAccess(
            UUID.randomUUID(),
            "payroll@example.com",
            false,
            Map.of(COMPANY_ID, Set.of("PAYROLL:VIEW")),
            new DataScope(
                false,
                Map.of(COMPANY_ID, new DataScope.CompanyReach(false, Set.of(UNIT_ID), false))));
    when(currentAccess.get()).thenReturn(Optional.of(unitScoped));
    when(overtimeRates.ratesForCompany(COMPANY_ID))
        .thenReturn(new vn.hrmpig.payroll.OvertimeRatesDto(150, 200, 300));
    when(taxTables.findEffectiveTables(COMPANY_ID, YearMonth.of(2026, 6)))
        .thenReturn(new TaxTableService.EffectiveTables(null, null, null));
  }

  @Test
  void evaluatesDraftFormulaWithManualOverridesWithoutPersisting() {
    when(employees.summary(EMP_ID))
        .thenReturn(
            Optional.of(
                new EmployeeSummary(
                    EMP_ID,
                    COMPANY_ID,
                    UNIT_ID,
                    "PIG00001",
                    "Nguyễn Văn X",
                    LocalDate.of(2025, 1, 1),
                    null,
                    true,
                    null)));
    when(attendance.employeeMonthSummary(COMPANY_ID, EMP_ID, YearMonth.of(2026, 6)))
        .thenReturn(Optional.empty());
    when(attendance.standardWorkdays(COMPANY_ID, YearMonth.of(2026, 6))).thenReturn(23);

    DryRunRequest request =
        new DryRunRequest(
            EMP_ID,
            "2026-06",
            null,
            List.of(
                new FormulaItemRequest(
                    "luong_theo_cong",
                    "Lương theo công",
                    FormulaItemKind.TAXABLE_INCOME,
                    1,
                    "luong_co_ban / cong_chuan * cong_thuc_te")),
            Map.of(
                "luong_co_ban", new BigDecimal("10000000"),
                "cong_chuan", new BigDecimal("23"),
                "cong_thuc_te", new BigDecimal("20")));

    DryRunResponse response = service.dryRun(COMPANY_ID, request);

    assertThat(response.timesheetStatus()).isEqualTo("NONE");
    assertThat(response.items()).hasSize(1);
    assertThat(response.items().getFirst().amount()).isEqualByComparingTo("8695652");
    assertThat(response.items().getFirst().inputsUsed())
        .containsEntry("luong_co_ban", new BigDecimal("10000000"))
        .containsEntry("cong_chuan", new BigDecimal("23"))
        .containsEntry("cong_thuc_te", new BigDecimal("20"));
    verifyNoInteractions(formulaSets);
  }

  @Test
  void loadsAttendanceVariablesWhenTimesheetExists() {
    when(employees.summary(EMP_ID))
        .thenReturn(
            Optional.of(
                new EmployeeSummary(
                    EMP_ID,
                    COMPANY_ID,
                    UNIT_ID,
                    "PIG00001",
                    "Nguyễn Văn X",
                    LocalDate.of(2025, 1, 1),
                    null,
                    true,
                    null)));
    when(attendance.employeeMonthSummary(COMPANY_ID, EMP_ID, YearMonth.of(2026, 6)))
        .thenReturn(
            Optional.of(
                new EmployeeTimesheetSummary(
                    "CLOSED",
                    new BigDecimal("22"),
                    new BigDecimal("21"),
                    new BigDecimal("22"),
                    new BigDecimal("1"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    10,
                    0,
                    new BigDecimal("2"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO)));

    DryRunRequest request =
        new DryRunRequest(
            EMP_ID,
            "2026-06",
            null,
            List.of(
                new FormulaItemRequest(
                    "ot_tien",
                    "Tiền làm thêm",
                    FormulaItemKind.TAXABLE_INCOME,
                    1,
                    "luong_co_ban / cong_chuan / 8 * gio_lam_them_ngay_thuong *"
                        + " he_so_ot_ngay_thuong")),
            Map.of("luong_co_ban", new BigDecimal("17600000")));

    DryRunResponse response = service.dryRun(COMPANY_ID, request);

    assertThat(response.timesheetStatus()).isEqualTo("CLOSED");
    // 17,600,000 / 22 / 8 * 2 * 1.5 = 300,000
    assertThat(response.items().getFirst().amount()).isEqualByComparingTo("300000");
  }

  @Test
  void forbidsDryRunForEmployeeOutsideCallerUnitScope() {
    when(employees.summary(EMP_ID))
        .thenReturn(
            Optional.of(
                new EmployeeSummary(
                    EMP_ID,
                    COMPANY_ID,
                    OTHER_UNIT_ID,
                    "PIG00002",
                    "Nhân viên B",
                    LocalDate.of(2025, 1, 1),
                    null,
                    true,
                    null)));

    DryRunRequest request =
        new DryRunRequest(
            EMP_ID,
            "2026-06",
            null,
            List.of(
                new FormulaItemRequest(
                    "luong", "Lương", FormulaItemKind.TAXABLE_INCOME, 1, "luong_co_ban")),
            Map.of());

    assertThatThrownBy(() -> service.dryRun(COMPANY_ID, request))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(PayrollErrorCode.EMPLOYEE_OUT_OF_SCOPE));
  }
}
