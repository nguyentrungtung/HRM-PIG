package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** One row of an employee's work history: a post held from a start day (TASK-018, FR-05). */
@Entity
@Table(name = "emp_assignment")
public class Assignment extends CompanyScopedEntity {

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false, updatable = false)
  private AssignmentKind kind;

  @Column(name = "unit_id", nullable = false, updatable = false)
  private UUID unitId;

  @Column(name = "job_title", nullable = false, updatable = false)
  private String jobTitle;

  @Column(name = "manager_id", updatable = false)
  private UUID managerId;

  @Column(name = "start_date", nullable = false)
  private LocalDate startDate;

  @Column(name = "end_date")
  private LocalDate endDate;

  /** For JPA only. */
  protected Assignment() {}

  /** A post of {@code employeeId} from {@code startDate} to {@code endDate} (open when null). */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public Assignment(
      Employee employee, AssignmentKind kind, Post post, LocalDate startDate, LocalDate endDate) {
    super(employee.getGroupId(), employee.getCompanyId());
    this.employeeId = employee.getId();
    this.kind = kind;
    this.unitId = post.unitId();
    this.jobTitle = post.jobTitle().strip();
    this.managerId = post.managerId();
    this.startDate = startDate;
    this.endDate = endDate;
  }

  /**
   * Unit, title and direct manager of a post.
   *
   * @param unitId the unit
   * @param jobTitle the title
   * @param managerId the direct manager, may be null
   */
  public record Post(UUID unitId, String jobTitle, UUID managerId) {}

  /** Sets the last day (null = open). */
  public void endOn(LocalDate day) {
    this.endDate = day;
  }

  /** Moves the first day (the first PRIMARY row follows the hire date). */
  public void startOn(LocalDate day) {
    this.startDate = day;
  }

  /** Status on {@code today}. */
  public AssignmentStatus status(LocalDate today) {
    return AssignmentStatus.of(startDate, endDate, today);
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public AssignmentKind getKind() {
    return kind;
  }

  public UUID getUnitId() {
    return unitId;
  }

  public String getJobTitle() {
    return jobTitle;
  }

  public UUID getManagerId() {
    return managerId;
  }

  public LocalDate getStartDate() {
    return startDate;
  }

  public LocalDate getEndDate() {
    return endDate;
  }

  /** The post of this row. */
  public Post post() {
    return new Post(unitId, jobTitle, managerId);
  }
}
