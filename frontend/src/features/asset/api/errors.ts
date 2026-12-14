import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  ASSET_NOT_FOUND: 'asset.errors.notFound',
  ASSET_TYPE_NOT_FOUND: 'asset.errors.typeNotFound',
  ASSET_TYPE_PREFIX_TAKEN: 'asset.errors.prefixTaken',
  ASSET_TYPE_INACTIVE: 'asset.errors.typeInactive',
  ASSET_CODE_TAKEN: 'asset.errors.codeTaken',
  ASSET_NOT_IN_STOCK: 'asset.errors.notInStock',
  ASSET_NOT_IN_USE: 'asset.errors.notInUse',
  ASSET_HELD: 'asset.errors.held',
  ASSET_INVALID_TRANSITION: 'asset.errors.invalidTransition',
  ASSET_INVALID_PLACE: 'asset.errors.invalidPlace',
  ASSET_NO_PHOTO: 'asset.errors.noPhoto',
  DOC_FILE_TOO_LARGE: 'asset.errors.photoTooLarge',
  DOC_UNSUPPORTED_TYPE: 'asset.errors.photoType',
  DOC_EMPTY_FILE: 'asset.errors.photoType',
  DOC_VIRUS_DETECTED: 'asset.errors.virus',
  DOC_VIRUS_SCAN_UNAVAILABLE: 'asset.errors.scanner',
  COMMON_CONFLICT: 'asset.errors.conflict',
  COMMON_FORBIDDEN: 'asset.errors.forbidden',
  COMMON_VALIDATION_FAILED: 'asset.errors.validation',
};

/** i18n key of an asset error; unknown failures get the generic message. */
export function errorKey(error: Error): string {
  if (error instanceof ApiError && error.code) {
    return ERROR_KEYS[error.code] ?? 'asset.errors.failed';
  }
  if (error instanceof ApiError && error.status === 403) {
    return 'asset.errors.forbidden';
  }
  return 'asset.errors.failed';
}

/** Whether the request was refused (no right) or the asset is outside the caller's companies. */
export function isNoAccess(error: Error | null): boolean {
  return error instanceof ApiError && (error.status === 403 || error.status === 404);
}
