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
  INVALID_EMPLOYEE(HttpStatus.UNPROCESSABLE_CONTENT);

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
