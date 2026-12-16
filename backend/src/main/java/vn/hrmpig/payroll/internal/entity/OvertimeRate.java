package vn.hrmpig.payroll.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Company overtime multipliers in percent of normal hourly pay (BR-27). */
@Entity
@Table(name = "pay_overtime_rate")
public class OvertimeRate extends CompanyScopedEntity {

  public static final int DEFAULT_WEEKDAY = 150;
  public static final int DEFAULT_WEEKLY_OFF = 200;
  public static final int DEFAULT_HOLIDAY = 300;

  @Column(name = "weekday_rate", nullable = false)
  private int weekdayRate = DEFAULT_WEEKDAY;

  @Column(name = "weekly_off_rate", nullable = false)
  private int weeklyOffRate = DEFAULT_WEEKLY_OFF;

  @Column(name = "holiday_rate", nullable = false)
  private int holidayRate = DEFAULT_HOLIDAY;

  /** Required by JPA. */
  protected OvertimeRate() {}

  /** Creates overtime multipliers for a company. */
  public OvertimeRate(UUID groupId, UUID companyId) {
    super(groupId, companyId);
  }

  /** Updates the three overtime multipliers (percent). */
  public void update(int weekdayRate, int weeklyOffRate, int holidayRate) {
    this.weekdayRate = weekdayRate;
    this.weeklyOffRate = weeklyOffRate;
    this.holidayRate = holidayRate;
  }

  public int getWeekdayRate() {
    return weekdayRate;
  }

  public int getWeeklyOffRate() {
    return weeklyOffRate;
  }

  public int getHolidayRate() {
    return holidayRate;
  }
}
