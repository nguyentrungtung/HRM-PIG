package vn.hrmpig.workflow.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * Approval delegation created by an approver for a colleague in the same company (US-15, BR-12).
 */
@Entity
@Table(name = "wf_delegation")
public class Delegation extends CompanyScopedEntity {

  @Column(name = "delegator_account_id", nullable = false, updatable = false)
  private UUID delegatorAccountId;

  @Column(name = "delegator_employee_id", nullable = false, updatable = false)
  private UUID delegatorEmployeeId;

  @Column(name = "delegator_name", nullable = false, updatable = false)
  private String delegatorName;

  @Column(name = "delegate_account_id", nullable = false, updatable = false)
  private UUID delegateAccountId;

  @Column(name = "delegate_employee_id", nullable = false, updatable = false)
  private UUID delegateEmployeeId;

  @Column(name = "delegate_name", nullable = false, updatable = false)
  private String delegateName;

  @Column(name = "from_date", nullable = false, updatable = false)
  private LocalDate fromDate;

  @Column(name = "to_date", nullable = false, updatable = false)
  private LocalDate toDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false)
  private DelegationStatus status;

  @Column(name = "revoked_at")
  private Instant revokedAt;

  /** For JPA only. */
  protected Delegation() {}

  /** Creates an active delegation from {@code delegator} to {@code delegate}. */
  public Delegation(
      UUID groupId,
      UUID companyId,
      Party delegator,
      Party delegate,
      LocalDate fromDate,
      LocalDate toDate) {
    super(groupId, companyId);
    this.delegatorAccountId = delegator.accountId();
    this.delegatorEmployeeId = delegator.employeeId();
    this.delegatorName = delegator.name();
    this.delegateAccountId = delegate.accountId();
    this.delegateEmployeeId = delegate.employeeId();
    this.delegateName = delegate.name();
    this.fromDate = fromDate;
    this.toDate = toDate;
    this.status = DelegationStatus.ACTIVE;
  }

  /** One side of a delegation. */
  public record Party(UUID accountId, UUID employeeId, String name) {}

  /** Marks this delegation revoked at {@code at}. */
  public void revoke(Instant at) {
    this.status = DelegationStatus.REVOKED;
    this.revokedAt = at;
  }

  public UUID getDelegatorAccountId() {
    return delegatorAccountId;
  }

  public UUID getDelegatorEmployeeId() {
    return delegatorEmployeeId;
  }

  public String getDelegatorName() {
    return delegatorName;
  }

  public UUID getDelegateAccountId() {
    return delegateAccountId;
  }

  public UUID getDelegateEmployeeId() {
    return delegateEmployeeId;
  }

  public String getDelegateName() {
    return delegateName;
  }

  public LocalDate getFromDate() {
    return fromDate;
  }

  public LocalDate getToDate() {
    return toDate;
  }

  public DelegationStatus getStatus() {
    return status;
  }

  public Instant getRevokedAt() {
    return revokedAt;
  }
}
