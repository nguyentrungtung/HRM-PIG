package vn.hrmpig.shared;

import java.util.Map;

/** Expected business failure; rendered as RFC 9457 problem details with its {@link ErrorCode}. */
public class BusinessException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final transient ErrorCode errorCode;
  private final transient Map<String, Object> properties;

  /** Creates the exception with the code itself as message. */
  public BusinessException(ErrorCode errorCode) {
    this(errorCode, errorCode.code());
  }

  /** Creates the exception with a detail message that is safe to show to the caller. */
  public BusinessException(ErrorCode errorCode, String detail) {
    this(errorCode, detail, Map.of());
  }

  /** Adds machine-readable facts (e.g. {@code employeeCount}) to the problem body. */
  public BusinessException(ErrorCode errorCode, String detail, Map<String, Object> properties) {
    super(detail);
    this.errorCode = errorCode;
    this.properties = Map.copyOf(properties);
  }

  public ErrorCode getErrorCode() {
    return errorCode;
  }

  public Map<String, Object> getProperties() {
    return properties;
  }
}
