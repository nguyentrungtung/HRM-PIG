package vn.hrmpig.shared.internal.web;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.ErrorCode;
import vn.hrmpig.shared.ProblemDetails;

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
    ex.getProperties().forEach(problem::setProperty);
    return ResponseEntity.status(errorCode.status())
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(enrich(problem, errorCode, request));
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<ProblemDetail> handleUnauthenticated(WebRequest request) {
    return problem(CommonErrorCode.UNAUTHENTICATED, "Authentication required", request);
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ProblemDetail> handleDenied(WebRequest request) {
    return problem(CommonErrorCode.FORBIDDEN, "Access denied", request);
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  ResponseEntity<ProblemDetail> handleStale(WebRequest request) {
    return problem(
        CommonErrorCode.CONFLICT, "The record was changed by someone else; reload it", request);
  }

  /** Constraint names and SQL stay in the log, never in the response. */
  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ProblemDetail> handleIntegrity(
      DataIntegrityViolationException ex, WebRequest request) {
    LOG.warn("Data integrity violation: {}", ex.getMostSpecificCause().getClass().getSimpleName());
    return problem(CommonErrorCode.CONFLICT, "The data conflicts with existing records", request);
  }

  @ExceptionHandler(ConstraintViolationException.class)
  ResponseEntity<ProblemDetail> handleConstraint(
      ConstraintViolationException ex, WebRequest request) {
    List<Map<String, String>> errors =
        ex.getConstraintViolations().stream()
            .map(v -> Map.of("field", v.getPropertyPath().toString(), "message", v.getMessage()))
            .toList();
    ResponseEntity<ProblemDetail> response =
        problem(CommonErrorCode.VALIDATION_FAILED, "Invalid request", request);
    response.getBody().setProperty("errors", errors);
    return response;
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, WebRequest request) {
    if (isCommittedOrEventStreamResponse(request)) {
      LOG.debug("Ignoring exception on committed or SSE response: {}", ex.getMessage());
      return null;
    }
    LOG.error("Unexpected error", ex);
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
    return ResponseEntity.internalServerError()
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(enrich(problem, CommonErrorCode.INTERNAL_ERROR, request));
  }

  @Override
  protected ResponseEntity<Object> handleAsyncRequestTimeoutException(
      AsyncRequestTimeoutException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    if (isEventStreamOrCommitted(request)) {
      LOG.debug("SSE async request timed out");
      return null;
    }
    return super.handleAsyncRequestTimeoutException(ex, headers, status, request);
  }

  @Override
  protected ResponseEntity<Object> handleAsyncRequestNotUsableException(
      AsyncRequestNotUsableException ex, WebRequest request) {
    if (isEventStreamOrCommitted(request)) {
      LOG.debug("SSE client disconnected: {}", ex.getMessage());
      return null;
    }
    return super.handleAsyncRequestNotUsableException(ex, request);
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
  protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
      MaxUploadSizeExceededException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "File exceeds 200 MB limit");
    problem.setProperty("code", "DOC_FILE_TOO_LARGE");
    return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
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

  private static ResponseEntity<ProblemDetail> problem(
      ErrorCode errorCode, String detail, WebRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(errorCode.status(), detail);
    return ResponseEntity.status(errorCode.status())
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(enrich(problem, errorCode, request));
  }

  private static ProblemDetail enrich(
      ProblemDetail problem, ErrorCode errorCode, WebRequest request) {
    return ProblemDetails.withCode(problem, errorCode, correlationId(request));
  }

  private static Object correlationId(WebRequest request) {
    return request.getAttribute(CorrelationIdFilter.ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
  }

  private static boolean isCommittedOrEventStreamResponse(WebRequest request) {
    if (!(request instanceof ServletWebRequest servletRequest)) {
      return false;
    }
    HttpServletResponse response = servletRequest.getResponse();
    if (response != null && response.isCommitted()) {
      return true;
    }
    String contentType = response == null ? null : response.getContentType();
    return contentType != null && contentType.contains(MediaType.TEXT_EVENT_STREAM_VALUE);
  }

  private static boolean isEventStreamOrCommitted(WebRequest request) {
    if (isCommittedOrEventStreamResponse(request)) {
      return true;
    }
    if (!(request instanceof ServletWebRequest servletRequest)) {
      return false;
    }
    String accept = servletRequest.getRequest().getHeader(HttpHeaders.ACCEPT);
    return accept != null && accept.contains(MediaType.TEXT_EVENT_STREAM_VALUE);
  }
}
