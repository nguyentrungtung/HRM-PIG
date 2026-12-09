package vn.hrmpig.shared;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ProblemDetail;

/**
 * Builds RFC 9457 problem details with {@code code} and {@code correlationId}, for the MVC handler
 * and for filters that answer before MVC (security entry point, access denied handler).
 */
public final class ProblemDetails {

  /** Request attribute holding the correlation id set by the correlation filter. */
  public static final String CORRELATION_ATTRIBUTE = "vn.hrmpig.shared.correlationId";

  private ProblemDetails() {}

  /** Problem for {@code errorCode} with a detail that is safe to show to the caller. */
  public static ProblemDetail of(ErrorCode errorCode, String detail, HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(errorCode.status(), detail);
    return withCode(problem, errorCode, request.getAttribute(CORRELATION_ATTRIBUTE));
  }

  /** Adds {@code code} and {@code correlationId} to an existing problem. */
  public static ProblemDetail withCode(
      ProblemDetail problem, ErrorCode errorCode, Object correlationId) {
    problem.setProperty("code", errorCode.code());
    problem.setProperty("correlationId", correlationId);
    return problem;
  }
}
