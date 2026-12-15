package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** A public/company holiday (NGAY_LE, US-19, BR-15). */
@Entity
@Table(name = "att_holiday")
public class Holiday extends CompanyScopedEntity {

  /** A public holiday, or a day off given back for one that fell on a weekly day off (AC31). */
  public enum Kind {
    /** Public holiday. */
    HOLIDAY,
    /** Compensatory day off ("nghỉ bù lễ"). */
    COMPENSATORY
  }

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false, length = 15)
  private Kind kind = Kind.HOLIDAY;

  @Column(name = "holiday_date", nullable = false)
  private LocalDate holidayDate;

  @Column(name = "name", nullable = false, length = 200)
  private String name;

  /** For JPA only. */
  protected Holiday() {}

  /** Creates a holiday for a company. */
  public Holiday(UUID groupId, UUID companyId, LocalDate holidayDate, String name) {
    super(groupId, companyId);
    apply(holidayDate, name);
  }

  /** Updates the holiday date and name. */
  public final void apply(LocalDate holidayDate, String name) {
    this.holidayDate = holidayDate;
    this.name = name;
  }

  public LocalDate getHolidayDate() {
    return holidayDate;
  }

  public String getName() {
    return name;
  }

  public Kind getKind() {
    return kind;
  }

  /** Sets whether this is a public holiday or a compensatory day off. */
  public void setKind(Kind kind) {
    this.kind = kind == null ? Kind.HOLIDAY : kind;
  }
}
