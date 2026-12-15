package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.attendance.ShiftSpec;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** A work shift of a company (CA_LAM, US-19, BR-14). */
@Entity
@Table(name = "att_shift")
public class Shift extends CompanyScopedEntity {

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  @Column(name = "start_time", nullable = false)
  private LocalTime startTime;

  @Column(name = "end_time", nullable = false)
  private LocalTime endTime;

  @Column(name = "break_minutes", nullable = false)
  private int breakMinutes;

  @Column(name = "late_grace_minutes", nullable = false)
  private int lateGraceMinutes;

  @Column(name = "early_leave_grace_minutes", nullable = false)
  private int earlyLeaveGraceMinutes;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "att_shift_session", joinColumns = @JoinColumn(name = "shift_id"))
  private List<ShiftSessionRow> sessions = new ArrayList<>();

  /** For JPA only. */
  protected Shift() {}

  /** Creates a shift for a company. */
  public Shift(UUID groupId, UUID companyId, ShiftSettings settings) {
    super(groupId, companyId);
    apply(settings);
  }

  /** Replaces the shift's editable fields. */
  public final void apply(ShiftSettings settings) {
    this.name = settings.name();
    this.startTime = settings.startTime();
    this.endTime = settings.endTime();
    this.breakMinutes = settings.breakMinutes();
    this.lateGraceMinutes = settings.lateGraceMinutes();
    this.earlyLeaveGraceMinutes = settings.earlyLeaveGraceMinutes();
    this.sessions.clear();
    settings.sessions().forEach(session -> this.sessions.add(new ShiftSessionRow(session)));
  }

  /** Immutable snapshot for calculators. */
  public ShiftSpec toSpec() {
    return new ShiftSpec(
        getId(),
        name,
        startTime,
        endTime,
        breakMinutes,
        lateGraceMinutes,
        earlyLeaveGraceMinutes,
        sessions.stream().map(ShiftSessionRow::toSession).toList());
  }

  public String getName() {
    return name;
  }

  public LocalTime getStartTime() {
    return startTime;
  }

  public LocalTime getEndTime() {
    return endTime;
  }

  public int getBreakMinutes() {
    return breakMinutes;
  }

  public int getLateGraceMinutes() {
    return lateGraceMinutes;
  }

  public int getEarlyLeaveGraceMinutes() {
    return earlyLeaveGraceMinutes;
  }
}
