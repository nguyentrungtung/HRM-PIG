package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Shift assignment for a unit or an employee over a date range (GAN_CA, US-19, BR-14). */
@Entity
@Table(name = "att_shift_assignment")
public class ShiftAssignment extends CompanyScopedEntity {

  @Column(name = "shift_id", nullable = false)
  private UUID shiftId;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_type", nullable = false, length = 20)
  private AssignmentTargetType targetType;

  @Column(name = "unit_id")
  private UUID unitId;

  @Column(name = "employee_id")
  private UUID employeeId;

  @Column(name = "from_date", nullable = false)
  private LocalDate fromDate;

  @Column(name = "to_date")
  private LocalDate toDate;

  /** For JPA only. */
  protected ShiftAssignment() {}

  /** Creates a shift assignment. */
  public ShiftAssignment(UUID groupId, UUID companyId, AssignmentSettings settings) {
    super(groupId, companyId);
    apply(settings);
  }

  /** Replaces the assignment fields. */
  public final void apply(AssignmentSettings settings) {
    this.shiftId = settings.shiftId();
    this.targetType = settings.targetType();
    this.unitId = settings.unitId();
    this.employeeId = settings.employeeId();
    this.fromDate = settings.fromDate();
    this.toDate = settings.toDate();
  }

  public UUID getShiftId() {
    return shiftId;
  }

  public AssignmentTargetType getTargetType() {
    return targetType;
  }

  public UUID getUnitId() {
    return unitId;
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public LocalDate getFromDate() {
    return fromDate;
  }

  public LocalDate getToDate() {
    return toDate;
  }
}
