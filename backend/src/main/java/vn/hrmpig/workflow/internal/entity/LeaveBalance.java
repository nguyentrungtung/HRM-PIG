package vn.hrmpig.workflow.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Annual leave of one employee in one year: the allowance and the days already taken. */
@Entity
@Table(name = "wf_leave_balance")
public class LeaveBalance extends CompanyScopedEntity {

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  @Column(name = "year", nullable = false, updatable = false)
  private int year;

  @Column(name = "entitled", nullable = false)
  private BigDecimal entitled;

  @Column(name = "used", nullable = false)
  private BigDecimal used;

  /** For JPA only. */
  protected LeaveBalance() {}

  /** Starts a balance with nothing used. */
  public LeaveBalance(
      UUID groupId, UUID companyId, UUID employeeId, int year, BigDecimal entitled) {
    super(groupId, companyId);
    this.employeeId = employeeId;
    this.year = year;
    this.entitled = entitled;
    this.used = BigDecimal.ZERO;
  }

  /** Adds {@code days} to the days taken. */
  public void use(BigDecimal days) {
    this.used = used.add(days);
  }

  /** Gives {@code days} back, never below zero taken (TASK-036 AC36). */
  public void giveBack(BigDecimal days) {
    this.used = used.subtract(days).max(BigDecimal.ZERO);
  }

  /** Days not taken yet. */
  public BigDecimal remaining() {
    return entitled.subtract(used);
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public int getYear() {
    return year;
  }

  public BigDecimal getEntitled() {
    return entitled;
  }

  public BigDecimal getUsed() {
    return used;
  }
}
