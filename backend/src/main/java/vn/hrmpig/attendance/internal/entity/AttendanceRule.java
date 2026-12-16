package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** The timesheet rule a company saved (TASK-036 §3 B); one row per company. */
@Entity
@Table(name = "att_rule")
public class AttendanceRule extends CompanyScopedEntity {

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(name = "late_buckets", nullable = false, columnDefinition = "int[]")
  private List<Integer> lateBuckets = List.of();

  @Column(name = "late_stay_from_minutes", nullable = false)
  private int lateStayFromMinutes;

  @Column(name = "lose_session_after_minutes")
  private Integer loseSessionAfterMinutes;

  @Column(name = "explain_window_days", nullable = false)
  private int explainWindowDays;

  @Column(name = "ot_rate_weekday", nullable = false)
  private int otRateWeekday;

  @Column(name = "ot_rate_weekly_off", nullable = false)
  private int otRateWeeklyOff;

  @Column(name = "ot_rate_holiday", nullable = false)
  private int otRateHoliday;

  @Column(name = "standard_days_fixed")
  private BigDecimal standardDaysFixed;

  /** The company's own symbols as a JSON object (code → symbol). */
  @ColumnTransformer(write = "?::jsonb")
  @Column(name = "symbols", nullable = false, columnDefinition = "jsonb")
  private String symbolsJson = "{}";

  /** Required by JPA. */
  protected AttendanceRule() {}

  /** A new rule of {@code companyId}; fill it with {@link #apply}. */
  public AttendanceRule(UUID groupId, UUID companyId) {
    super(groupId, companyId);
  }

  /**
   * Replaces every parameter.
   *
   * @param thresholds late buckets, late-stay threshold, lose-session threshold, explain window
   * @param overtime weekday, weekly-off and holiday rates in percent
   * @param standardDaysFixed fixed standard units or {@code null}
   * @param symbolsJson the company's own symbols as a JSON object
   */
  public void apply(
      Thresholds thresholds, int[] overtime, BigDecimal standardDaysFixed, String symbolsJson) {
    this.lateBuckets = List.copyOf(thresholds.lateBuckets());
    this.lateStayFromMinutes = thresholds.lateStayFromMinutes();
    this.loseSessionAfterMinutes = thresholds.loseSessionAfterMinutes();
    this.explainWindowDays = thresholds.explainWindowDays();
    this.otRateWeekday = overtime[0];
    this.otRateWeeklyOff = overtime[1];
    this.otRateHoliday = overtime[2];
    this.standardDaysFixed = standardDaysFixed;
    this.symbolsJson = symbolsJson;
  }

  /**
   * Minute and day thresholds of the rule.
   *
   * @param lateBuckets ascending late thresholds
   * @param lateStayFromMinutes late stay counts from this many minutes
   * @param loseSessionAfterMinutes lose a session past this many minutes, or {@code null}
   * @param explainWindowDays days to explain after publishing
   */
  public record Thresholds(
      List<Integer> lateBuckets,
      int lateStayFromMinutes,
      Integer loseSessionAfterMinutes,
      int explainWindowDays) {}

  public List<Integer> getLateBuckets() {
    return lateBuckets == null ? List.of() : List.copyOf(lateBuckets);
  }

  public int getLateStayFromMinutes() {
    return lateStayFromMinutes;
  }

  public Integer getLoseSessionAfterMinutes() {
    return loseSessionAfterMinutes;
  }

  public int getExplainWindowDays() {
    return explainWindowDays;
  }

  public int getOtRateWeekday() {
    return otRateWeekday;
  }

  public int getOtRateWeeklyOff() {
    return otRateWeeklyOff;
  }

  public int getOtRateHoliday() {
    return otRateHoliday;
  }

  public BigDecimal getStandardDaysFixed() {
    return standardDaysFixed;
  }

  public String getSymbolsJson() {
    return symbolsJson;
  }
}
