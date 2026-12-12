package vn.hrmpig.workflow.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;

/** Who may decide one step of a request (row of {@code wf_request_approver}). */
@Embeddable
public class RequestApprover {

  @Column(name = "position", nullable = false)
  private int position;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "employee_id")
  private UUID employeeId;

  @Column(name = "name")
  private String name;

  /** For JPA only. */
  protected RequestApprover() {}

  /** Names {@code accountId} as an approver of the step at {@code position} (from 1). */
  public RequestApprover(int position, UUID accountId, UUID employeeId, String name) {
    this.position = position;
    this.accountId = accountId;
    this.employeeId = employeeId;
    this.name = name;
  }

  public int getPosition() {
    return position;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public String getName() {
    return name;
  }
}
