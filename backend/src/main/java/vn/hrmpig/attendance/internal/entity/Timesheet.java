package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** The timesheet of one company-month (TASK-036 §3 E): a draft until HR closes it. */
@Entity
@Table(name = "att_timesheet")
public class Timesheet extends CompanyScopedEntity {

  /** Where the month stands. */
  public enum Status {
    /** Computed and still changing ("Tạm tính"). */
    DRAFT,
    /** Closed by HR: official, read only. */
    CLOSED
  }

  @Column(name = "month", nullable = false, updatable = false)
  private LocalDate month;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 10)
  private Status status = Status.DRAFT;

  @Column(name = "computed_at")
  private Instant computedAt;

  @Column(name = "computed_by_name", length = 200)
  private String computedByName;

  @Column(name = "closed_at")
  private Instant closedAt;

  @Column(name = "closed_by_name", length = 200)
  private String closedByName;

  /** How many times the month was closed (AC32). */
  @Column(name = "versions", nullable = false)
  private int versions;

  /** For JPA only. */
  protected Timesheet() {}

  /**
   * A new draft.
   *
   * @param groupId group of the company
   * @param companyId the company
   * @param month the month
   */
  public Timesheet(UUID groupId, UUID companyId, YearMonth month) {
    super(groupId, companyId);
    this.month = month.atDay(1);
  }

  /** Records who computed the draft and when. */
  public void computed(Instant at, String byName) {
    this.computedAt = at;
    this.computedByName = byName;
  }

  /** Closes the month: official and read only; returns the number of this version (AC32). */
  public int close(Instant at, String byName) {
    status = Status.CLOSED;
    closedAt = at;
    closedByName = byName;
    versions++;
    return versions;
  }

  /** Opens the closed month again for changes (AC3). */
  public void reopen() {
    status = Status.DRAFT;
    closedAt = null;
    closedByName = null;
  }

  public Instant getClosedAt() {
    return closedAt;
  }

  public String getClosedByName() {
    return closedByName;
  }

  public int getVersions() {
    return versions;
  }

  public YearMonth getMonth() {
    return YearMonth.from(month);
  }

  public Status getStatus() {
    return status;
  }

  public Instant getComputedAt() {
    return computedAt;
  }

  public String getComputedByName() {
    return computedByName;
  }
}
