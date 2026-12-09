package vn.hrmpig.shared;

import org.springframework.http.HttpStatus;

/**
 * A business error: a stable code (also the frontend i18n key) and the HTTP status it maps to. Each
 * module declares its own enum implementing this interface.
 */
public interface ErrorCode {

  /** Stable machine-readable code, e.g. {@code COMMON_NOT_FOUND}. */
  String code();

  /** HTTP status returned for this error. */
  HttpStatus status();
}
