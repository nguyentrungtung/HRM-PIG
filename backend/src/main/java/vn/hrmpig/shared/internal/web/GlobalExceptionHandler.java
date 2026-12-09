package vn.hrmpig.shared.internal.web;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.ErrorCode;

/**
 * Renders every error as RFC 9457 problem details with {@code code} and {@code correlationId};
 * unexpected errors never expose their message or stack trace.
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(BusinessException.class)
  ResponseEntity<ProblemDetail> handleBusiness(BusinessException ex, WebRequest request) {
    ErrorCode errorCode = ex.getErrorCode();
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(errorCode.status(), ex.getMessage());
    return ResponseEntity.status(errorCode.status()).body(enrich(problem, errorCode, request));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, WebRequest request) {
    LOG.error("Unexpected error", ex);
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
    return ResponseEntity.internalServerError()
        .body(enrich(problem, CommonErrorCode.INTERNAL_ERROR, request));
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    ProblemDetail problem = ex.getBody();
    List<Map<String, String>> errors =
        ex.getBindingResult().getFieldErrors().stream()
            .map(e ->
                Map.of(
                    "field",
                    e.getField(),
                    "message",
                    e.getDefaultMessage() == null ? "invalid" : e.getDefaultMessage()))
            .toList();
    problem.setProperty("errors", errors);
    problem.setProperty("code", CommonErrorCode.VALIDATION_FAILED.code());
    return handleExceptionInternal(ex, problem, headers, status, request);
  }

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    ResponseEntity<Object> response =
        super.handleExceptionInternal(ex, body, headers, statusCode, request);
    if (response != null && response.getBody() instanceof ProblemDetail problem) {
      problem.setProperty("correlationId", correlationId(request));
    }
    return response;
  }

  private static ProblemDetail enrich(
      ProblemDetail problem, ErrorCode errorCode, WebRequest request) {
    problem.setProperty("code", errorCode.code());
    problem.setProperty("correlationId", correlationId(request));
    return problem;
  }

  private static Object correlationId(WebRequest request) {
    return request.getAttribute(CorrelationIdFilter.ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
  }
}
