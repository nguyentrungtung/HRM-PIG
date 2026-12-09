package vn.hrmpig.organization.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.hrmpig.shared.tenant.GroupScopedEntity;
import vn.hrmpig.shared.tenant.TenantFilters;

/** A company (CONG_TY) — the tenant of ADR-0003: its own id is its company id. */
@Entity
@Table(name = "org_company")
@Filter(
    name = TenantFilters.COMPANY,
    condition = "(:allCompanies or id = any(app_uuid_list(:companyIds)))")
public class Company extends GroupScopedEntity {

  @Column(name = "code", nullable = false, length = 20)
  private String code;

  @Column(name = "name", nullable = false, length = 200)
  private String name;

  @Column(name = "employee_code_prefix", nullable = false, length = 10)
  private String employeeCodePrefix;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(name = "weekly_days_off", nullable = false)
  private short[] weeklyDaysOff;

  @Column(name = "approval_reminder_hours", nullable = false)
  private int approvalReminderHours;

  @Column(name = "status", nullable = false, length = 20)
  private String status;

  /** For JPA only. */
  protected Company() {}

  /** Creates an active company of {@code groupId}. */
  public Company(UUID groupId, CompanySettings settings) {
    super(groupId);
    this.status = "ACTIVE";
    apply(settings);
  }

  /** Replaces the editable fields. */
  public final void apply(CompanySettings settings) {
    this.code = settings.code();
    this.name = settings.name();
    this.employeeCodePrefix = settings.employeeCodePrefix();
    this.weeklyDaysOff = settings.weeklyDaysOff().clone();
    this.approvalReminderHours = settings.approvalReminderHours();
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public String getEmployeeCodePrefix() {
    return employeeCodePrefix;
  }

  public short[] getWeeklyDaysOff() {
    return weeklyDaysOff.clone();
  }

  public int getApprovalReminderHours() {
    return approvalReminderHours;
  }

  public String getStatus() {
    return status;
  }
}
