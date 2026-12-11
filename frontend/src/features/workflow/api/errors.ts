import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  WORKFLOW_DUPLICATE_NAME: 'workflow.errors.duplicateName',
  WORKFLOW_TEMPLATE_NOT_DELETABLE: 'workflow.errors.templateNotDeletable',
  WORKFLOW_SYSTEM_FIELD_LOCKED: 'workflow.errors.systemFieldLocked',
  WORKFLOW_INVALID_FIELD: 'workflow.errors.invalidField',
  WORKFLOW_INVALID_STEP: 'workflow.errors.invalidStep',
  WORKFLOW_INVALID_CONDITION: 'workflow.errors.invalidCondition',
  WORKFLOW_ROUTE_REQUIRED: 'workflow.errors.routeRequired',
  WORKFLOW_INVALID_EMPLOYEE: 'workflow.errors.invalidEmployee',
  COMMON_CONFLICT: 'workflow.errors.conflict',
  COMMON_FORBIDDEN: 'workflow.errors.forbidden',
};

/** i18n key + values of a workflow error: the field or step it is about (`field`, `step` from the problem). */
export function errorMessage(error: Error): { key: string; values: Record<string, unknown> } {
  if (!(error instanceof ApiError)) {
    return { key: 'workflow.errors.failed', values: {} };
  }
  const { field, step } = error.properties;
  return {
    key: (error.code && ERROR_KEYS[error.code]) ?? 'workflow.errors.failed',
    values: { field: text(field), step: text(step) },
  };
}

function text(value: unknown): string {
  return typeof value === 'string' || typeof value === 'number' ? String(value) : '';
}
