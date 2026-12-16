package vn.hrmpig.workflow.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the workflow module (i18n keys on the frontend). */
public enum WorkflowErrorCode implements ErrorCode {
  /** Another type of the company has this name. */
  DUPLICATE_NAME(HttpStatus.CONFLICT),
  /** A template type can only be deactivated (BR-09, AC3). */
  TEMPLATE_NOT_DELETABLE(HttpStatus.CONFLICT),
  /** A system field of a template was removed or changed (AC12); {@code field} = its label. */
  SYSTEM_FIELD_LOCKED(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Unknown field id, duplicate label or bad choices; {@code field} = position from 1. */
  INVALID_FIELD(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Bad approver of a step; {@code step} = position from 1. */
  INVALID_STEP(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Condition on an unknown or unsuitable field, or a bad value (AC13); {@code step}. */
  INVALID_CONDITION(HttpStatus.UNPROCESSABLE_CONTENT),
  /** An active type needs at least one step. */
  ROUTE_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The employee of the preview is not a working employee of the type's company. */
  INVALID_EMPLOYEE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** A value of a request is missing or does not fit its field; {@code field} = its label. */
  INVALID_VALUE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The request type is not in use, so nobody can send it (US-11). */
  TYPE_INACTIVE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Annual leave asked for exceeds what is left; {@code remaining} = days left (BR-13). */
  LEAVE_EXCEEDED(HttpStatus.UNPROCESSABLE_CONTENT),
  /** A day of the request lies in a closed timesheet period (BR-17). */
  PERIOD_LOCKED(HttpStatus.UNPROCESSABLE_CONTENT),
  /** A step has nobody who can approve it; {@code step} = position from 1 (BR-10). */
  NO_APPROVER(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The request was already decided or cancelled (BR-11). */
  REQUEST_CLOSED(HttpStatus.CONFLICT),
  /** Only an approved request can be revoked (TASK-036 AC36). */
  REQUEST_NOT_APPROVED(HttpStatus.CONFLICT),
  /** Requests already exist for this type, so it can only be deactivated (AC3 of TASK-026). */
  TYPE_IN_USE(HttpStatus.CONFLICT),
  /** A system template owned by another module (e.g. advance) must be submitted from there. */
  SYSTEM_MANAGED_TYPE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Another active delegation by the same delegator overlaps the date range (US-15). */
  DELEGATION_OVERLAP(HttpStatus.CONFLICT),
  /** Chained delegations (A -> B -> C) are forbidden (BR-12, AC15.2). */
  DELEGATION_CHAIN(HttpStatus.UNPROCESSABLE_CONTENT),
  /** An approver cannot delegate to themselves (US-15). */
  DELEGATION_SELF(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Delegate is not a working employee with an active account in the same company. */
  DELEGATION_INVALID_DELEGATE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Delegation end date is already in the past. */
  DELEGATION_PAST_DATE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Delegation was already revoked. */
  DELEGATION_ALREADY_REVOKED(HttpStatus.CONFLICT);

  private final HttpStatus status;

  WorkflowErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "WORKFLOW_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
