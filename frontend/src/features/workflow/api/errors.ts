import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  WORKFLOW_DUPLICATE_NAME: 'workflow.errors.duplicateName',
  WORKFLOW_TEMPLATE_NOT_DELETABLE: 'workflow.errors.templateNotDeletable',
  WORKFLOW_TYPE_IN_USE: 'workflow.errors.typeInUse',
  WORKFLOW_SYSTEM_FIELD_LOCKED: 'workflow.errors.systemFieldLocked',
  WORKFLOW_INVALID_FIELD: 'workflow.errors.invalidField',
  WORKFLOW_INVALID_STEP: 'workflow.errors.invalidStep',
  WORKFLOW_INVALID_CONDITION: 'workflow.errors.invalidCondition',
  WORKFLOW_ROUTE_REQUIRED: 'workflow.errors.routeRequired',
  WORKFLOW_INVALID_EMPLOYEE: 'workflow.errors.invalidEmployee',
  WORKFLOW_INVALID_VALUE: 'workflow.errors.invalidValue',
  WORKFLOW_TYPE_INACTIVE: 'workflow.errors.typeInactive',
  WORKFLOW_LEAVE_EXCEEDED: 'workflow.errors.leaveExceeded',
  WORKFLOW_PERIOD_LOCKED: 'workflow.errors.periodLocked',
  WORKFLOW_NO_APPROVER: 'workflow.errors.noApprover',
  WORKFLOW_REQUEST_CLOSED: 'workflow.errors.requestClosed',
  WORKFLOW_REQUEST_NOT_APPROVED: 'workflow.errors.requestNotApproved',
  WORKFLOW_SYSTEM_MANAGED_TYPE: 'workflow.errors.systemManaged',
  WORKFLOW_DELEGATION_OVERLAP: 'workflow.errors.delegationOverlap',
  WORKFLOW_DELEGATION_CHAIN: 'workflow.errors.delegationChain',
  WORKFLOW_DELEGATION_SELF: 'workflow.errors.delegationSelf',
  WORKFLOW_DELEGATION_INVALID_DELEGATE: 'workflow.errors.delegationInvalidDelegate',
  WORKFLOW_DELEGATION_PAST_DATE: 'workflow.errors.delegationPastDate',
  WORKFLOW_DELEGATION_ALREADY_REVOKED: 'workflow.errors.delegationAlreadyRevoked',
  COMMON_VALIDATION_FAILED: 'workflow.errors.validationFailed',
  COMMON_CONFLICT: 'workflow.errors.conflict',
  COMMON_FORBIDDEN: 'workflow.errors.forbidden',
};

/** i18n key + values of a workflow error (`field`, `step`, `remaining` from the problem). */
export function errorMessage(error: Error): { key: string; values: Record<string, unknown> } {
  if (!(error instanceof ApiError)) {
    return { key: 'workflow.errors.failed', values: {} };
  }
  const { field, step, remaining } = error.properties;
  return {
    key: (error.code && ERROR_KEYS[error.code]) ?? 'workflow.errors.failed',
    values: { field: text(field), step: text(step), remaining: text(remaining) },
  };
}

function text(value: unknown): string {
  return typeof value === 'string' || typeof value === 'number' ? String(value) : '';
}
