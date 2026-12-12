package vn.hrmpig.leave.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Append-only manual adjustment of an employee's annual leave balance (US-18 AC6). */
@Entity
@Table(name = "lv_adjustment")
public class LeaveAdjustment extends CompanyScopedEntity {

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  @Column(name = "year", nullable = false, updatable = false)
  private int year;

  @Column(name = "delta_days", nullable = false, updatable = false)
  private BigDecimal deltaDays;

  @Column(name = "reason", nullable = false, updatable = false, length = 500)
  private String reason;

  /** For JPA only. */
  protected LeaveAdjustment() {}

  /** Records a manual adjustment with mandatory reason. */
  public LeaveAdjustment(
      UUID groupId,
      UUID companyId,
      UUID employeeId,
      int year,
      BigDecimal deltaDays,
      String reason) {
    super(groupId, companyId);
    this.employeeId = employeeId;
    this.year = year;
    this.deltaDays = deltaDays;
    this.reason = reason;
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public int getYear() {
    return year;
  }

  public BigDecimal getDeltaDays() {
    return deltaDays;
  }

  public String getReason() {
    return reason;
  }
}
