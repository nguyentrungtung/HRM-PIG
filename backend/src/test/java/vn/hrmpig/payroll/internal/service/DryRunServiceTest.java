package vn.hrmpig.payroll.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.payroll.internal.dto.DryRunRequest;
import vn.hrmpig.payroll.internal.dto.DryRunResponse;
import vn.hrmpig.payroll.internal.dto.FormulaItemKind;
import vn.hrmpig.payroll.internal.dto.FormulaItemRequest;
import vn.hrmpig.payroll.internal.dto.InsurancePayload;
import vn.hrmpig.payroll.internal.dto.InsurancePayload.InsuranceItemPayload;
import vn.hrmpig.payroll.internal.dto.TaxTableType;
import vn.hrmpig.payroll.internal.entity.EmployeeSalary;
import vn.hrmpig.payroll.internal.entity.SalaryValues;
import vn.hrmpig.payroll.internal.entity.TaxTable;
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
  private EmployeeSalaryService employeeSalaries;
  private AuditFacade audit;
  private FormulaSetRepository formulaSets;
  private CurrentAccess currentAccess;
  private DryRunService service;

  @BeforeEach
  void setUp() {
    employees = mock(EmployeeFacade.class);
    attendance = mock(AttendanceFacade.class);
    taxTables = mock(TaxTableService.class);
    overtimeRates = mock(OvertimeRateService.class);
    employeeSalaries = mock(EmployeeSalaryService.class);
    audit = mock(AuditFacade.class);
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
            employeeSalaries,
            audit,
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

  @Test
  void usesConfiguredBhytCapIndependentlyAndKeepsSharedCapBackwardCompatibility() {
    stubEmployeeInUnit();
    TaxTable insRow =
        new TaxTable(
            UUID.randomUUID(),
            COMPANY_ID,
            TaxTableType.INSURANCE,
            LocalDate.of(2026, 1, 1),
            null,
            "{}");
    when(taxTables.findEffectiveTables(COMPANY_ID, YearMonth.of(2026, 6)))
        .thenReturn(new TaxTableService.EffectiveTables(insRow, null, null));
    when(taxTables.readInsurance(insRow))
        .thenReturn(
            new InsurancePayload(
                List.of(
                    new InsuranceItemPayload(
                        "BHXH", new BigDecimal("8"), new BigDecimal("40000000")),
                    new InsuranceItemPayload(
                        "BHYT", new BigDecimal("1.5"), new BigDecimal("20000000")),
                    new InsuranceItemPayload(
                        "BHTN", new BigDecimal("1"), new BigDecimal("99200000")))));

    DryRunRequest request =
        new DryRunRequest(
            EMP_ID,
            "2026-06",
            null,
            List.of(
                new FormulaItemRequest(
                    "bhyt_rieng",
                    "BHYT riêng",
                    FormulaItemKind.DEDUCTION,
                    1,
                    "min(luong_dong_bh, tran_bhyt) * ty_le_bhyt_nld"),
                new FormulaItemRequest(
                    "bhyt_cu",
                    "BHYT cũ",
                    FormulaItemKind.DEDUCTION,
                    2,
                    "min(luong_dong_bh, tran_bhxh_bhyt) * ty_le_bhyt_nld")),
            Map.of("luong_dong_bh", new BigDecimal("30000000")));

    DryRunResponse response = service.dryRun(COMPANY_ID, request);

    // 20,000,000 * 1.5% = 300,000 vs shared cap (BHXH 40M) => 30,000,000 * 1.5% = 450,000
    assertThat(response.items().get(0).amount()).isEqualByComparingTo("300000");
    assertThat(response.items().get(1).amount()).isEqualByComparingTo("450000");
  }

  @Test
  void rejectsMissingInsuranceOrDeductionTableWhenReferencedWithoutOverride() {
    stubEmployeeInUnit();

    DryRunRequest insReq =
        new DryRunRequest(
            EMP_ID,
            "2026-06",
            null,
            List.of(
                new FormulaItemRequest(
                    "bhxh",
                    "BHXH",
                    FormulaItemKind.DEDUCTION,
                    1,
                    "luong_dong_bh * ty_le_bhxh_nld")),
            Map.of("luong_dong_bh", new BigDecimal("10000000")));

    assertThatThrownBy(() -> service.dryRun(COMPANY_ID, insReq))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex -> {
          BusinessException be = (BusinessException) ex;
          assertThat(be.getErrorCode()).isEqualTo(PayrollErrorCode.TAX_TABLE_MISSING);
          assertThat(be.getProperties()).containsEntry("tableType", "INSURANCE");
        });

    DryRunRequest dedReq =
        new DryRunRequest(
            EMP_ID,
            "2026-06",
            null,
            List.of(
                new FormulaItemRequest(
                    "gt", "Giảm trừ", FormulaItemKind.NON_TAXABLE_INCOME, 1, "giam_tru_ban_than")),
            Map.of());

    assertThatThrownBy(() -> service.dryRun(COMPANY_ID, dedReq))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex -> {
          BusinessException be = (BusinessException) ex;
          assertThat(be.getErrorCode()).isEqualTo(PayrollErrorCode.TAX_TABLE_MISSING);
          assertThat(be.getProperties()).containsEntry("tableType", "FAMILY_DEDUCTION");
        });

    // When manually overridden, dry-run succeeds even without an effective table.
    DryRunRequest overridden =
        new DryRunRequest(
            EMP_ID,
            "2026-06",
            null,
            List.of(
                new FormulaItemRequest(
                    "bhxh",
                    "BHXH",
                    FormulaItemKind.DEDUCTION,
                    1,
                    "luong_dong_bh * ty_le_bhxh_nld")),
            Map.of(
                "luong_dong_bh", new BigDecimal("10000000"),
                "ty_le_bhxh_nld", new BigDecimal("0.08")));
    assertThat(service.dryRun(COMPANY_ID, overridden).items().getFirst().amount())
        .isEqualByComparingTo("800000");
  }

  @Test
  void resolvesEffectiveSalaryOnlyWhenCallerCanViewSensitive() {
    stubEmployeeInUnit();
    EmployeeSalary salary =
        new EmployeeSalary(
            UUID.randomUUID(),
            COMPANY_ID,
            EMP_ID,
            new SalaryValues(
                LocalDate.of(2026, 4, 1),
                12_000_000L,
                11_000_000L,
                1_500_000L,
                730_000L,
                null,
                2,
                null,
                null,
                null,
                null));
    when(employeeSalaries.findEffective(COMPANY_ID, EMP_ID, LocalDate.of(2026, 6, 30)))
        .thenReturn(Optional.of(salary));

    DryRunRequest request =
        new DryRunRequest(
            EMP_ID,
            "2026-06",
            null,
            List.of(
                new FormulaItemRequest(
                    "tong",
                    "Tổng",
                    FormulaItemKind.TAXABLE_INCOME,
                    1,
                    "luong_co_ban + phu_cap + phu_cap_khong_chiu_thue")),
            Map.of());

    // Default unitScoped caller lacks SENSITIVE:VIEW -> never touches employeeSalaries or audit
    DryRunResponse withoutSensitive = service.dryRun(COMPANY_ID, request);
    assertThat(withoutSensitive.items().getFirst().amount()).isEqualByComparingTo("0");
    verifyNoInteractions(employeeSalaries, audit);

    // Caller with SENSITIVE:VIEW receives SALARY values and triggers audit log
    CallerAccess withSensitive =
        new CallerAccess(
            UUID.randomUUID(),
            "hr@example.com",
            false,
            Map.of(COMPANY_ID, Set.of("PAYROLL:VIEW", "SENSITIVE:VIEW")),
            new DataScope(
                false, Map.of(COMPANY_ID, new DataScope.CompanyReach(true, Set.of(), false))));
    when(currentAccess.get()).thenReturn(Optional.of(withSensitive));

    DryRunResponse response = service.dryRun(COMPANY_ID, request);
    assertThat(response.items().getFirst().amount()).isEqualByComparingTo("14230000");
    verify(audit).record(any(AuditEntry.class));
  }

  private void stubEmployeeInUnit() {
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
  }
}
