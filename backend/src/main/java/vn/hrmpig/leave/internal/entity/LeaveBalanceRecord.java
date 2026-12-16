package vn.hrmpig.leave.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Stored yearly leave ledger of an employee (QUY_PHEP, US-18, BR-13). */
@Entity
@Table(name = "lv_balance")
public class LeaveBalanceRecord extends CompanyScopedEntity {

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  @Column(name = "year", nullable = false, updatable = false)
  private int year;

  @Column(name = "carried_over", nullable = false)
  private BigDecimal carriedOver;

  @Column(name = "carried_over_used", nullable = false)
  private BigDecimal carriedOverUsed;

  @Column(name = "adjusted", nullable = false)
  private BigDecimal adjusted;

  @Column(name = "used", nullable = false)
  private BigDecimal used;

  /** For JPA only. */
  protected LeaveBalanceRecord() {}

  /** Starts an empty ledger for an employee and year. */
  public LeaveBalanceRecord(UUID groupId, UUID companyId, UUID employeeId, int year) {
    super(groupId, companyId);
    this.employeeId = employeeId;
    this.year = year;
    this.carriedOver = BigDecimal.ZERO;
    this.carriedOverUsed = BigDecimal.ZERO;
    this.adjusted = BigDecimal.ZERO;
    this.used = BigDecimal.ZERO;
  }

  /** Records leave taken from carry-over and current year respectively. */
  public void recordDeduction(BigDecimal fromCarryOver, BigDecimal fromCurrentYear) {
    this.carriedOverUsed = this.carriedOverUsed.add(fromCarryOver);
    this.used = this.used.add(fromCurrentYear);
  }

  /**
   * Gives back leave of a revoked request or a reopened month (TASK-036 AC18, AC36), never below
   * zero. With {@code fromCarryOver} known it reverses the deduction exactly; without it (a request
   * approved before the split was stored) current-year days come back first.
   */
  public void recordRefund(BigDecimal days, BigDecimal fromCarryOver) {
    if (fromCarryOver != null) {
      BigDecimal carry = fromCarryOver.min(days);
      this.carriedOverUsed = carriedOverUsed.subtract(carry).max(BigDecimal.ZERO);
      this.used = used.subtract(days.subtract(carry)).max(BigDecimal.ZERO);
      return;
    }
    BigDecimal fromCurrentYear = days.min(used);
    this.used = used.subtract(fromCurrentYear);
    this.carriedOverUsed =
        carriedOverUsed.subtract(days.subtract(fromCurrentYear)).max(BigDecimal.ZERO);
  }

  /** Applies a manual adjustment delta. */
  public void addAdjustment(BigDecimal deltaDays) {
    this.adjusted = this.adjusted.add(deltaDays);
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public int getYear() {
    return year;
  }

  public BigDecimal getCarriedOver() {
    return carriedOver;
  }

  public BigDecimal getCarriedOverUsed() {
    return carriedOverUsed;
  }

  public BigDecimal getAdjusted() {
    return adjusted;
  }

  public BigDecimal getUsed() {
    return used;
  }
}
