package vn.hrmpig.payroll;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Public API of the payroll module for downstream salary profile and payroll run tasks. */
public interface PayrollFacade {

  /** Effective-dated insurance, PIT, and family deduction tables for {@code month}. */
  EffectiveTaxTablesDto effectiveTaxTables(UUID companyId, YearMonth month);

  /** Effective overtime multipliers for {@code companyId} (defaults 150/200/300). */
  OvertimeRatesDto overtimeRates(UUID companyId);

  /** Active formula set id and version number of {@code companyId}, if configured. */
  Optional<ActiveFormulaVersion> activeFormulaVersion(UUID companyId);

  /** Evaluates a formula set version for one employee/month using supplied input variables. */
  List<EvaluatedLine> evaluateFormulaSet(
      UUID companyId, UUID formulaSetId, YearMonth month, Map<String, BigDecimal> variables);

  /** Effective salary milestone of {@code employeeId} on or before {@code asOf}, if any. */
  Optional<EffectiveEmployeeSalary> effectiveSalary(
      UUID companyId, UUID employeeId, LocalDate asOf);

  /** Linked login account ids of employees with a payslip in {@code runId} (AC10, BR-30). */
  List<UUID> payslipRecipientAccountIds(UUID companyId, UUID runId);

  /** Active formula set identity and version number. */
  record ActiveFormulaVersion(UUID formulaSetId, int versionNumber) {}

  /** One evaluated formula line for payslip generation. */
  record EvaluatedLine(
      String code, String name, String kind, int displayOrder, BigDecimal amount) {}
}
