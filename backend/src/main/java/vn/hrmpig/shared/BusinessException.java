package vn.hrmpig.shared;

/** Expected business failure; rendered as RFC 9457 problem details with its {@link ErrorCode}. */
public class BusinessException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final transient ErrorCode errorCode;

  /** Creates the exception with the code itself as message. */
  public BusinessException(ErrorCode errorCode) {
    this(errorCode, errorCode.code());
  }

  /** Creates the exception with a detail message that is safe to show to the caller. */
  public BusinessException(ErrorCode errorCode, String detail) {
    super(detail);
    this.errorCode = errorCode;
  }

  public ErrorCode getErrorCode() {
    return errorCode;
  }
}
