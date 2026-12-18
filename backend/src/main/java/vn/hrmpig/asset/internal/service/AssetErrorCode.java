package vn.hrmpig.asset.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the asset module (RFC 9457 {@code code}). */
public enum AssetErrorCode implements ErrorCode {
  ASSET_NOT_FOUND(HttpStatus.NOT_FOUND),
  ASSET_TYPE_NOT_FOUND(HttpStatus.NOT_FOUND),
  ASSET_TYPE_PREFIX_TAKEN(HttpStatus.CONFLICT),
  ASSET_TYPE_INACTIVE(HttpStatus.BAD_REQUEST),
  ASSET_CODE_TAKEN(HttpStatus.CONFLICT),
  ASSET_NOT_IN_STOCK(HttpStatus.CONFLICT),
  ASSET_NOT_IN_USE(HttpStatus.CONFLICT),
  ASSET_HELD(HttpStatus.CONFLICT),
  ASSET_INVALID_TRANSITION(HttpStatus.CONFLICT),
  ASSET_INVALID_PLACE(HttpStatus.BAD_REQUEST),
  ASSET_INVALID_PAGE(HttpStatus.BAD_REQUEST),
  ASSET_NO_PHOTO(HttpStatus.NOT_FOUND),
  ASSET_PHOTO_EMPTY(HttpStatus.BAD_REQUEST, "DOC_EMPTY_FILE"),
  ASSET_PHOTO_TOO_LARGE(HttpStatus.BAD_REQUEST, "DOC_FILE_TOO_LARGE");

  private final HttpStatus status;
  private final String code;

  AssetErrorCode(HttpStatus status) {
    this.status = status;
    this.code = name();
  }

  AssetErrorCode(HttpStatus status, String code) {
    this.status = status;
    this.code = code;
  }

  @Override
  public String code() {
    return code;
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
