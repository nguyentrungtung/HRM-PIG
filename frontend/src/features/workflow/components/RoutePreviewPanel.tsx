import { Alert, Button, Form, Input, Select, Tag } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import {
  conditionFields,
  usePreviewRoute,
  type PreviewStep,
  type RequestType,
} from '../api/useRequestTypes';
import { ErrorAlert } from './ErrorAlert';

interface PreviewForm {
  employeeId?: string | null;
  values?: Record<string, string | undefined>;
}

const OUTCOME_COLOR: Record<PreviewStep['outcome'], string | undefined> = {
  ASSIGNED: 'green',
  SKIPPED: undefined,
  UNASSIGNED: 'red',
};

function PreviewResult({ steps }: { steps: readonly PreviewStep[] }): ReactElement {
  const { t } = useTranslation();
  return (
    <ol aria-label={t('workflow.preview.result')} className="mt-4 flex flex-col gap-2">
      {steps.map((step) => (
        <li
          key={step.position}
          className="flex flex-col gap-1 rounded border border-border bg-surface p-3"
        >
          <div className="flex flex-wrap items-center gap-2">
            <span className="font-medium">
              {t('workflow.preview.step', {
                n: step.position,
                kind: t(`workflow.approverKinds.${step.approverKind}`),
              })}
            </span>
            <Tag color={OUTCOME_COLOR[step.outcome]}>
              {t(`workflow.preview.outcomes.${step.outcome}`)}
            </Tag>
          </div>
          {step.approvers.length > 0 && (
            <div>
              {step.companyHr && `${t('workflow.preview.companyHr')}: `}
              {step.approvers
                .map((approver) => approver.name ?? t('workflow.preview.unnamed'))
                .join(', ')}
            </div>
          )}
          {step.note !== 'NONE' && (
            <div className="text-sm text-text-muted">
              {t(`workflow.preview.notes.${step.note}`)}
            </div>
          )}
        </li>
      ))}
    </ol>
  );
}

/** Who would approve a request of an employee with these values (AC4–AC8); nothing is stored. */
export function RoutePreviewPanel({
  type,
  unsaved,
}: {
  type: RequestType;
  /** The editor holds changes the preview does not see yet. */
  unsaved: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const preview = usePreviewRoute(type.id);
  const fields = conditionFields(type.fields);
  return (
    <div>
      <p className="mb-4 text-sm text-text-muted">{t('workflow.preview.hint')}</p>
      {unsaved && (
        <Alert className="mb-4" type="warning" showIcon title={t('workflow.preview.saveFirst')} />
      )}
      <Form<PreviewForm>
        layout="vertical"
        onFinish={({ employeeId, values }) => {
          const filled = Object.fromEntries(
            Object.entries(values ?? {}).filter(
              (entry): entry is [string, string] => entry[1] !== undefined && entry[1] !== '',
            ),
          );
          preview.mutate({ employeeId: employeeId ?? '', values: filled });
        }}
      >
        <Form.Item
          label={t('workflow.preview.employee')}
          name="employeeId"
          rules={[{ required: true, message: t('workflow.required') }]}
        >
          <EmployeeSelect companyId={type.companyId} />
        </Form.Item>
        {fields.map((field) => (
          <Form.Item key={field.id} label={field.label} name={['values', field.id]}>
            {field.type === 'SELECT' ? (
              <Select
                allowClear
                options={field.options.map((value) => ({ value, label: value }))}
              />
            ) : (
              <Input inputMode="decimal" />
            )}
          </Form.Item>
        ))}
        <Button type="primary" htmlType="submit" loading={preview.isPending}>
          {t('workflow.preview.run')}
        </Button>
      </Form>
      <div className="mt-4">
        <ErrorAlert error={preview.error} />
      </div>
      {preview.data && <PreviewResult steps={preview.data.steps} />}
    </div>
  );
}
