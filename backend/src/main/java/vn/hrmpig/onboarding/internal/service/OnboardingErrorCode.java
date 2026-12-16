package vn.hrmpig.onboarding.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the onboarding module (RFC 9457 {@code code}). */
public enum OnboardingErrorCode implements ErrorCode {
  ONBOARDING_TEMPLATE_NOT_FOUND(HttpStatus.NOT_FOUND),
  ONBOARDING_TEMPLATE_NAME_EXISTS(HttpStatus.CONFLICT),
  ONBOARDING_TEMPLATE_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
  ONBOARDING_ASSIGNEE_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT),
  ONBOARDING_CHECKLIST_NOT_FOUND(HttpStatus.NOT_FOUND),
  ONBOARDING_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND),
  ONBOARDING_CHECKLIST_NOT_OPEN(HttpStatus.CONFLICT),
  ONBOARDING_ITEM_ALREADY_RESOLVED(HttpStatus.CONFLICT),
  ONBOARDING_SKIP_REASON_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT),
  ONBOARDING_RETURN_CONDITION_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT),
  ONBOARDING_INCOMPLETE_ITEMS(HttpStatus.UNPROCESSABLE_CONTENT),
  ONBOARDING_INVALID_PAGE(HttpStatus.BAD_REQUEST);

  private final HttpStatus status;

  OnboardingErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
