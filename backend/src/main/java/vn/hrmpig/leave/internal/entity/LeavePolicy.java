package vn.hrmpig.leave.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Company annual-leave policy (CHINH_SACH_PHEP, US-18, BR-13). */
@Entity
@Table(name = "lv_policy")
public class LeavePolicy extends CompanyScopedEntity {

  @Column(name = "base_days", nullable = false)
  private BigDecimal baseDays;

  @Column(name = "seniority_bonus_days", nullable = false)
  private BigDecimal seniorityBonusDays;

  @Column(name = "seniority_step_years", nullable = false)
  private int seniorityStepYears;

  @Column(name = "accrue_monthly", nullable = false)
  private boolean accrueMonthly;

  @Column(name = "carry_over_expiry_month", nullable = false)
  private int carryOverExpiryMonth;

  @Column(name = "carry_over_expiry_day", nullable = false)
  private int carryOverExpiryDay;

  /** For JPA only. */
  protected LeavePolicy() {}

  /** Creates a policy for a company. */
  public LeavePolicy(UUID groupId, UUID companyId, LeavePolicySettings settings) {
    super(groupId, companyId);
    apply(settings);
  }

  /** Updates the policy fields. */
  public final void apply(LeavePolicySettings settings) {
    this.baseDays = settings.baseDays();
    this.seniorityBonusDays = settings.seniorityBonusDays();
    this.seniorityStepYears = settings.seniorityStepYears();
    this.accrueMonthly = settings.accrueMonthly();
    this.carryOverExpiryMonth = settings.carryOverExpiryMonth();
    this.carryOverExpiryDay = settings.carryOverExpiryDay();
  }

  public BigDecimal getBaseDays() {
    return baseDays;
  }

  public BigDecimal getSeniorityBonusDays() {
    return seniorityBonusDays;
  }

  public int getSeniorityStepYears() {
    return seniorityStepYears;
  }

  public boolean isAccrueMonthly() {
    return accrueMonthly;
  }

  public int getCarryOverExpiryMonth() {
    return carryOverExpiryMonth;
  }

  public int getCarryOverExpiryDay() {
    return carryOverExpiryDay;
  }
}
