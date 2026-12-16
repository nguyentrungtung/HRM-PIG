import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  ONBOARDING_TEMPLATE_NOT_FOUND: 'onboarding.errors.templateNotFound',
  ONBOARDING_TEMPLATE_NAME_EXISTS: 'onboarding.errors.templateNameExists',
  ONBOARDING_TEMPLATE_INVALID: 'onboarding.errors.templateInvalid',
  ONBOARDING_ASSIGNEE_REQUIRED: 'onboarding.errors.assigneeRequired',
  ONBOARDING_CHECKLIST_NOT_FOUND: 'onboarding.errors.checklistNotFound',
  ONBOARDING_ITEM_NOT_FOUND: 'onboarding.errors.itemNotFound',
  ONBOARDING_CHECKLIST_NOT_OPEN: 'onboarding.errors.checklistNotOpen',
  ONBOARDING_ITEM_ALREADY_RESOLVED: 'onboarding.errors.itemAlreadyResolved',
  ONBOARDING_SKIP_REASON_REQUIRED: 'onboarding.errors.skipReasonRequired',
  ONBOARDING_RETURN_CONDITION_REQUIRED: 'onboarding.errors.returnConditionRequired',
  ONBOARDING_INCOMPLETE_ITEMS: 'onboarding.errors.incompleteItems',
  ONBOARDING_INVALID_PAGE: 'onboarding.errors.failed',
  COMMON_CONFLICT: 'onboarding.errors.conflict',
  COMMON_FORBIDDEN: 'onboarding.errors.forbidden',
};

export function errorKey(error: Error): string {
  if (error instanceof ApiError && error.code) {
    return ERROR_KEYS[error.code] ?? 'onboarding.errors.failed';
  }
  if (error instanceof ApiError && error.status === 403) {
    return 'onboarding.errors.forbidden';
  }
  return 'onboarding.errors.failed';
}

export function incompleteTitles(error: Error | null): string[] {
  if (error instanceof ApiError && error.code === 'ONBOARDING_INCOMPLETE_ITEMS') {
    const raw = (error.properties as Record<string, unknown> | undefined)?.pendingTitles;
    return Array.isArray(raw) ? raw.map(String) : [];
  }
  return [];
}
