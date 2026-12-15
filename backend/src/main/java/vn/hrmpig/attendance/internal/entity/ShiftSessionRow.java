package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.LocalTime;
import vn.hrmpig.attendance.ShiftSession;

/** One weekly session row of a {@link Shift} (table {@code att_shift_session}, TASK-036 Q11). */
@Embeddable
public class ShiftSessionRow {

  @Column(name = "iso_dow", nullable = false)
  private short isoDow;

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false, length = 10)
  private ShiftSession.Kind kind;

  @Column(name = "start_time", nullable = false)
  private LocalTime startTime;

  @Column(name = "end_time", nullable = false)
  private LocalTime endTime;

  /** For JPA only. */
  protected ShiftSessionRow() {}

  /** Copies a session value. */
  public ShiftSessionRow(ShiftSession session) {
    this.isoDow = (short) session.isoDow();
    this.kind = session.kind();
    this.startTime = session.start();
    this.endTime = session.end();
  }

  /** The session as a value. */
  public ShiftSession toSession() {
    return new ShiftSession(isoDow, kind, startTime, endTime);
  }
}
