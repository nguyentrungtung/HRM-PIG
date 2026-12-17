package vn.hrmpig.payroll.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import vn.hrmpig.shared.crypto.EncryptedStringConverter;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * Effective-dated salary profile of one employee (US-33, BR-03, ADR-0013). Monetary amounts,
 * allowance details, and bank account are stored AES-256-GCM encrypted in {@code bytea} columns.
 */
@Entity
@Table(name = "pay_employee_salary")
public class EmployeeSalary extends CompanyScopedEntity {

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  @Column(name = "effective_from", nullable = false)
  private LocalDate effectiveFrom;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "base_salary", nullable = false)
  private String baseSalary;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "insurance_salary", nullable = false)
  private String insuranceSalary;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "taxable_allowance", nullable = false)
  private String taxableAllowance;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "non_taxable_allowance", nullable = false)
  private String nonTaxableAllowance;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "allowance_detail")
  private String allowanceDetail;

  @Column(name = "dependents_count", nullable = false)
  private int dependentsCount;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "bank_account")
  private String bankAccount;

  @Column(name = "bank_name", length = 120)
  private String bankName;

  @Column(name = "bank_branch", length = 120)
  private String bankBranch;

  @Column(name = "note", length = 500)
  private String note;

  /** JPA constructor. */
  protected EmployeeSalary() {}

  /** Creates a new salary milestone for {@code employeeId}. */
  public EmployeeSalary(UUID groupId, UUID companyId, UUID employeeId, SalaryValues values) {
    super(groupId, companyId);
    this.employeeId = employeeId;
    apply(values);
  }

  /**
   * Applies updated salary fields and returns the list of field names whose value changed (names
   * only, never values — BR-20).
   */
  public List<String> apply(SalaryValues values) {
    List<String> changed = new ArrayList<>();
    effectiveFrom = set(changed, "effectiveFrom", effectiveFrom, values.effectiveFrom());
    baseSalary = set(changed, "baseSalary", baseSalary, Long.toString(values.baseSalary()));
    insuranceSalary =
        set(changed, "insuranceSalary", insuranceSalary, Long.toString(values.insuranceSalary()));
    taxableAllowance =
        set(
            changed,
            "taxableAllowance",
            taxableAllowance,
            Long.toString(values.taxableAllowance()));
    nonTaxableAllowance =
        set(
            changed,
            "nonTaxableAllowance",
            nonTaxableAllowance,
            Long.toString(values.nonTaxableAllowance()));
    allowanceDetail = set(changed, "allowanceDetail", allowanceDetail, values.allowanceDetail());
    if (dependentsCount != values.dependentsCount()) {
      changed.add("dependentsCount");
      dependentsCount = values.dependentsCount();
    }
    bankAccount = set(changed, "bankAccount", bankAccount, values.bankAccount());
    bankName = set(changed, "bankName", bankName, values.bankName());
    bankBranch = set(changed, "bankBranch", bankBranch, values.bankBranch());
    note = set(changed, "note", note, values.note());
    return List.copyOf(changed);
  }

  private static <T> T set(List<String> changed, String field, T current, T next) {
    if (!Objects.equals(current, next)) {
      changed.add(field);
    }
    return next;
  }

  private static long parseVnd(String raw) {
    return raw == null || raw.isBlank() ? 0L : Long.parseLong(raw);
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public LocalDate getEffectiveFrom() {
    return effectiveFrom;
  }

  public long getBaseSalary() {
    return parseVnd(baseSalary);
  }

  public long getInsuranceSalary() {
    return parseVnd(insuranceSalary);
  }

  public long getTaxableAllowance() {
    return parseVnd(taxableAllowance);
  }

  public long getNonTaxableAllowance() {
    return parseVnd(nonTaxableAllowance);
  }

  public String getAllowanceDetail() {
    return allowanceDetail;
  }

  public int getDependentsCount() {
    return dependentsCount;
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

  public String getNote() {
    return note;
  }
}
