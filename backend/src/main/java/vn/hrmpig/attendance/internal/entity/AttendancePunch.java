package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/** Recorded attendance punch from web check-in or timekeeper file import (US-20, US-21). */
@Entity
@Table(name = "att_punch")
public class AttendancePunch {

  @Id
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @Column(name = "group_id", nullable = false)
  private UUID groupId;

  @Column(name = "company_id", nullable = false)
  private UUID companyId;

  @Column(name = "employee_id", nullable = false)
  private UUID employeeId;

  @Column(name = "punched_at", nullable = false)
  private Instant punchedAt;

  @Column(name = "work_date", nullable = false)
  private LocalDate workDate;

  @Column(name = "source", nullable = false)
  private String source;

  @Column(name = "client_ip")
  private String clientIp;

  @Column(name = "latitude")
  private Double latitude;

  @Column(name = "longitude")
  private Double longitude;

  @Column(name = "import_batch_id")
  private UUID importBatchId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "created_by")
  private UUID createdBy;

  /** Required by JPA. */
  protected AttendancePunch() {}

  /** Creates a web punch entry. */
  public static AttendancePunch web(
      UUID groupId,
      vn.hrmpig.employee.EmployeeProfile profile,
      Instant punchedAt,
      LocalDate workDate,
      String clientIp,
      vn.hrmpig.attendance.internal.dto.WebPunchRequest gps) {
    AttendancePunch p = new AttendancePunch();
    p.groupId = groupId;
    p.companyId = profile.companyId();
    p.employeeId = profile.id();
    p.punchedAt = punchedAt;
    p.workDate = workDate;
    p.source = "WEB";
    p.clientIp = clientIp;
    p.latitude = gps == null ? null : gps.latitude();
    p.longitude = gps == null ? null : gps.longitude();
    p.createdAt = Instant.now();
    p.createdBy = profile.accountId();
    return p;
  }

  /** Creates a seeded attendance punch for dev demo data (TASK-062). */
  public static AttendancePunch seed(
      UUID groupId,
      UUID companyId,
      UUID employeeId,
      Instant punchedAt,
      LocalDate workDate,
      UUID createdBy) {
    AttendancePunch p = new AttendancePunch();
    p.groupId = groupId;
    p.companyId = companyId;
    p.employeeId = employeeId;
    p.punchedAt = punchedAt;
    p.workDate = workDate;
    p.source = "WEB";
    p.clientIp = "127.0.0.1";
    p.createdAt = punchedAt;
    p.createdBy = createdBy;
    return p;
  }

  public UUID getId() {
    return id;
  }

  public UUID getGroupId() {
    return groupId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public Instant getPunchedAt() {
    return punchedAt;
  }

  public LocalDate getWorkDate() {
    return workDate;
  }

  public String getSource() {
    return source;
  }

  public String getClientIp() {
    return clientIp;
  }

  public Double getLatitude() {
    return latitude;
  }

  public Double getLongitude() {
    return longitude;
  }

  public UUID getImportBatchId() {
    return importBatchId;
  }
}
