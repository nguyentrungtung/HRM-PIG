import type {
  ApproverKind,
  ConditionOperator,
  FieldType,
  RequestType,
  RequestTypeRequest,
} from '../api/useRequestTypes';

export interface FieldForm {
  id: string | null;
  label: string;
  type: FieldType;
  required: boolean;
  options: string[];
  system: boolean;
}

export interface StepForm {
  approverKind: ApproverKind;
  approverEmployeeId: string | null;
  /** Shown in the picker before its search loads (read-only). */
  approverName: string | null;
  condition: { fieldId: string | null; operator?: ConditionOperator; value?: string };
}

export interface TypeForm {
  name: string;
  description: string | null;
  fields: FieldForm[];
  steps: StepForm[];
  /** Requests a month per employee before new ones are tagged (TASK-036 AC16); null = none. */
  monthlyQuota: number | null;
}

export const NEW_FIELD: FieldForm = {
  id: null,
  label: '',
  type: 'TEXT',
  required: false,
  options: [],
  system: false,
};

export const NEW_STEP: StepForm = {
  approverKind: 'DIRECT_MANAGER',
  approverEmployeeId: null,
  approverName: null,
  condition: { fieldId: null },
};

export function toForm(type: RequestType): TypeForm {
  return {
    name: type.name,
    description: type.description ?? null,
    monthlyQuota: type.monthlyQuota ?? null,
    fields: type.fields.map((field) => ({ ...field })),
    steps: type.steps.map((step) => ({
      approverKind: step.approverKind,
      approverEmployeeId: step.approverEmployeeId ?? null,
      approverName: step.approverName ?? null,
      condition: step.condition ? { ...step.condition } : { fieldId: null },
    })),
  };
}

/** The PUT body: a step without a condition field always applies; the employee only for an EMPLOYEE step. */
export function toRequest(form: TypeForm, version: number): RequestTypeRequest {
  return {
    name: form.name.trim(),
    description: form.description?.trim() ? form.description.trim() : null,
    fields: form.fields.map(({ id, label, type, required, options }) => ({
      id,
      label: label.trim(),
      type,
      required,
      options: type === 'SELECT' ? options : [],
    })),
    steps: form.steps.map(({ approverKind, approverEmployeeId, condition }) => ({
      approverKind,
      approverEmployeeId: approverKind === 'EMPLOYEE' ? approverEmployeeId : null,
      condition:
        condition.fieldId && condition.operator && condition.value
          ? {
              fieldId: condition.fieldId,
              operator: condition.operator,
              value: condition.value.trim(),
            }
          : null,
    })),
    monthlyQuota: form.monthlyQuota ?? null,
    version,
  };
}
