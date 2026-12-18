package vn.hrmpig.payroll.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import vn.hrmpig.shared.crypto.EncryptedStringConverter;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * Employee payslip belonging to one {@link PayrollRun} (US-34, US-36, BR-03, BR-30, ADR-0013). All
 * monetary fields, bank account number, and item breakdown JSON are encrypted at rest via
 * AES-256-GCM.
 */
@Entity
@Table(name = "pay_payslip")
public class Payslip extends CompanyScopedEntity {

  /** Employee identity and bank metadata captured when calculating a payroll run. */
  public record EmployeeRef(
      UUID employeeId,
      UUID accountId,
      UUID unitId,
      String employeeCode,
      String employeeName,
      String unitName,
      boolean missingSalaryProfile,
      String bankAccount,
      String bankName,
      String bankBranch) {}

  /** Attendance summary units displayed on the payroll review table. */
  public record AttendanceUnits(
      BigDecimal standardUnits, BigDecimal workUnits, BigDecimal paidUnits) {}

  /** Evaluated monetary totals and encrypted JSON breakdown payload. */
  public record MonetarySnapshot(
      long grossAmount,
      long insuranceAmount,
      long taxableIncomeAmount,
      long pitAmount,
      long netAmount,
      String detailPayloadJson) {}

  @Column(name = "pay_run_id", nullable = false, updatable = false)
  private UUID payRunId;

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  @Column(name = "account_id")
  private UUID accountId;

  @Column(name = "unit_id", nullable = false)
  private UUID unitId;

  @Column(name = "employee_code", nullable = false, length = 50)
  private String employeeCode;

  @Column(name = "employee_name", nullable = false, length = 200)
  private String employeeName;

  @Column(name = "unit_name", length = 200)
  private String unitName;

  @Column(name = "missing_salary_profile", nullable = false)
  private boolean missingSalaryProfile;

  @Column(name = "work_units", nullable = false, precision = 6, scale = 2)
  private BigDecimal workUnits = BigDecimal.ZERO;

  @Column(name = "paid_units", nullable = false, precision = 6, scale = 2)
  private BigDecimal paidUnits = BigDecimal.ZERO;

  @Column(name = "standard_units", nullable = false, precision = 6, scale = 2)
  private BigDecimal standardUnits = BigDecimal.ZERO;

  @Column(name = "bank_name", length = 120)
  private String bankName;

  @Column(name = "bank_branch", length = 120)
  private String bankBranch;

  @Column(name = "adjustment_note", length = 500)
  private String adjustmentNote;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "bonus_amount", nullable = false)
  private String bonusAmount = "0";

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "other_deduction_amount", nullable = false)
  private String otherDeductionAmount = "0";

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "gross_amount", nullable = false)
  private String grossAmount = "0";

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "insurance_amount", nullable = false)
  private String insuranceAmount = "0";

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "taxable_income_amount", nullable = false)
  private String taxableIncomeAmount = "0";

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "pit_amount", nullable = false)
  private String pitAmount = "0";

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "net_amount", nullable = false)
  private String netAmount = "0";

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "bank_account")
  private String bankAccount;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "detail_payload", nullable = false)
  private String detailPayloadJson = "{}";

  /** Required by JPA. */
  protected Payslip() {}

  /** Creates a new payslip row for one employee inside {@code payRunId}. */
  public Payslip(UUID groupId, UUID companyId, UUID payRunId, EmployeeRef employee) {
    super(groupId, companyId);
    this.payRunId = payRunId;
    this.employeeId = employee.employeeId();
    applyEmployee(employee);
  }

  /** Refreshes employee snapshot attributes during recalculation while preserving adjustments. */
  public void applyEmployee(EmployeeRef employee) {
    this.accountId = employee.accountId();
    this.unitId = employee.unitId();
    this.employeeCode = employee.employeeCode();
    this.employeeName = employee.employeeName();
    this.unitName = employee.unitName();
    this.missingSalaryProfile = employee.missingSalaryProfile();
    this.bankAccount = employee.bankAccount();
    this.bankName = employee.bankName();
    this.bankBranch = employee.bankBranch();
  }

  /** Applies evaluated attendance units and monetary figures. */
  public void applyCalculation(AttendanceUnits units, MonetarySnapshot money) {
    this.standardUnits = units.standardUnits();
    this.workUnits = units.workUnits();
    this.paidUnits = units.paidUnits();
    this.grossAmount = Long.toString(money.grossAmount());
    this.insuranceAmount = Long.toString(money.insuranceAmount());
    this.taxableIncomeAmount = Long.toString(money.taxableIncomeAmount());
    this.pitAmount = Long.toString(money.pitAmount());
    this.netAmount = Long.toString(money.netAmount());
    this.detailPayloadJson = money.detailPayloadJson();
  }

  /** Updates HR-entered bonus, other deduction, and adjustment note (AC3, US-34). */
  public void applyAdjustments(long bonus, long otherDeduction, String note) {
    this.bonusAmount = Long.toString(bonus);
    this.otherDeductionAmount = Long.toString(otherDeduction);
    this.adjustmentNote = note;
  }

  private static long parseVnd(String raw) {
    return raw == null || raw.isBlank() ? 0L : Long.parseLong(raw);
  }

  public UUID getPayRunId() {
    return payRunId;
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getUnitId() {
    return unitId;
  }

  public String getEmployeeCode() {
    return employeeCode;
  }

  public String getEmployeeName() {
    return employeeName;
  }

  public String getUnitName() {
    return unitName;
  }

  public boolean isMissingSalaryProfile() {
    return missingSalaryProfile;
  }

  public BigDecimal getWorkUnits() {
    return workUnits;
  }

  public BigDecimal getPaidUnits() {
    return paidUnits;
  }

  public BigDecimal getStandardUnits() {
    return standardUnits;
  }

  public String getBankAccount() {
    return bankAccount;
  }

  public String getBankName() {
    return bankName;
  }

  public String getBankBranch() {
    return bankBranch;
  }

  public String getAdjustmentNote() {
    return adjustmentNote;
  }

  public long getBonusAmount() {
    return parseVnd(bonusAmount);
  }

  public long getOtherDeductionAmount() {
    return parseVnd(otherDeductionAmount);
  }

  public long getGrossAmount() {
    return parseVnd(grossAmount);
  }

  public long getInsuranceAmount() {
    return parseVnd(insuranceAmount);
  }

  public long getTaxableIncomeAmount() {
    return parseVnd(taxableIncomeAmount);
  }

  public long getPitAmount() {
    return parseVnd(pitAmount);
  }

  public long getNetAmount() {
    return parseVnd(netAmount);
  }

  public String getDetailPayloadJson() {
    return detailPayloadJson;
  }
}
