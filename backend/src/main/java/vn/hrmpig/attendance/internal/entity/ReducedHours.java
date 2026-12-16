package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * Legal reduced working hours of a female employee over a date range (TASK-036 Q16): minutes a day
 * that come off lateness first, then early leave.
 */
@Entity
@Table(name = "att_reduced_hours")
public class ReducedHours extends CompanyScopedEntity {

  /** Why the hours are reduced. */
  public enum Kind {
    /** Nursing a child under 12 months: 60 minutes a day (Labour Code art. 137). */
    NURSING,
    /** Menstruation: 30 minutes a day, at most 3 days a month (Decree 145). */
    MENSTRUATION
  }

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false, length = 15)
  private Kind kind;

  @Column(name = "from_date", nullable = false)
  private LocalDate fromDate;

  @Column(name = "to_date", nullable = false)
  private LocalDate toDate;

  @Column(name = "minutes", nullable = false)
  private int minutes;

  @Column(name = "note", length = 500)
  private String note;

  /** For JPA only. */
  protected ReducedHours() {}

  /**
   * A new entry.
   *
   * @param groupId group of the company
   * @param companyId company of the employee
   * @param employeeId the employee
   * @param kind why the hours are reduced
   */
  public ReducedHours(UUID groupId, UUID companyId, UUID employeeId, Kind kind) {
    super(groupId, companyId);
    this.employeeId = employeeId;
    this.kind = kind;
  }

  /** Sets the days, the minutes a day and the note. */
  public void apply(LocalDate fromDate, LocalDate toDate, int minutes, String note) {
    this.fromDate = fromDate;
    this.toDate = toDate;
    this.minutes = minutes;
    this.note = note;
  }

  /** Whether {@code date} lies inside the entry. */
  public boolean covers(LocalDate date) {
    return !date.isBefore(fromDate) && !date.isAfter(toDate);
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public Kind getKind() {
    return kind;
  }

  public LocalDate getFromDate() {
    return fromDate;
  }

  public LocalDate getToDate() {
    return toDate;
  }

  public int getMinutes() {
    return minutes;
  }

  public String getNote() {
    return note;
  }
}
