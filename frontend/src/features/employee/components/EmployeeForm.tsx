import { Alert, Button, Form, Skeleton, Space } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { errorKey, fieldErrors } from '../api/errors';
import { useCustomFields, type CustomField } from '../api/useCustomFields';
import { useSaveEmployee, type Employee, type EmployeeSaved } from '../api/useEmployees';
import { CustomValueFields } from './CustomValueFields';
import { fromEmployee, toRequest, type EmployeeFormValues } from './formValues';
import { DependentList, EducationList } from './ListFields';
import { AddressFields, MoneyFields } from './OptionalFields';
import { ContactFields, JobFields, PersonFields, PlacementFields } from './ProfileFields';

interface EmployeeFormProps {
  /** The record to change (shown unmasked), or undefined to create one. */
  employee?: Employee;
  /** Company of a new record: the working company (TASK-057). */
  companyId?: string;
  onSaved: (saved: EmployeeSaved) => void;
  onCancel: () => void;
}

/** The server reports "born before hire" on a field of its own; show it on the birth date. */
const SERVER_FIELDS: Partial<Record<string, string>> = { bornBeforeHire: 'dateOfBirth' };

/** Form name of a server field error: `customValues.<id>` is a nested field. */
function formName(field: string): string | string[] {
  if (field.startsWith('customValues.')) {
    return ['customValues', field.slice('customValues.'.length)];
  }
  return SERVER_FIELDS[field] ?? field;
}

/**
 * Create or edit a record (US-02, BR-07); server field errors land on their fields. The custom fields of the company
 * load first, so their values start filled in (US-03).
 */
export function EmployeeForm(props: EmployeeFormProps): ReactElement {
  const fields = useCustomFields(props.employee?.companyId ?? props.companyId);
  if (fields.isPending && fields.fetchStatus !== 'idle') {
    return <Skeleton active />;
  }
  return <EmployeeFormBody {...props} fields={fields.data} />;
}

/** The record's own fields; on an existing record the post fields are locked (TASK-018). */
function ProfileGrid({ employee }: { employee: Employee | undefined }): ReactElement {
  return (
    <div className="grid gap-x-4 md:grid-cols-2">
      <PlacementFields locked={Boolean(employee)} />
      <PersonFields />
      <ContactFields />
      <JobFields
        employeeId={employee?.id}
        managerName={employee?.managerName}
        locked={Boolean(employee)}
      />
      <AddressFields />
      <MoneyFields />
    </div>
  );
}

function EmployeeFormBody({
  employee,
  companyId,
  onSaved,
  onCancel,
  fields,
}: EmployeeFormProps & { fields: CustomField[] | undefined }): ReactElement {
  const { t } = useTranslation();
  const save = useSaveEmployee();
  const [form] = Form.useForm<EmployeeFormValues>();
  const submit = (values: EmployeeFormValues): void => {
    const body = toRequest(values, employee?.version, fields);
    const change = employee
      ? { kind: 'update' as const, id: employee.id, body }
      : { kind: 'create' as const, body };
    save.mutate(change, {
      onSuccess: onSaved,
      onError: (error) => {
        form.setFields(
          fieldErrors(error).map((e) => ({
            // top-level names only; nested paths (dependents[0].taxCode) stay in the alert
            name: formName(e.field) as keyof EmployeeFormValues,
            errors: [e.message],
          })),
        );
      },
    });
  };
  return (
    <Form<EmployeeFormValues>
      form={form}
      layout="vertical"
      initialValues={
        employee
          ? fromEmployee(employee, fields)
          : { companyId, dependents: [], education: [], customValues: {} }
      }
      onFinish={submit}
    >
      {save.error && (
        <Alert className="mb-4" type="error" showIcon title={t(errorKey(save.error))} />
      )}
      <ProfileGrid employee={employee} />
      <CustomValueFields fields={fields ?? []} />
      <DependentList />
      <EducationList />
      <Space>
        <Button type="primary" htmlType="submit" loading={save.isPending}>
          {t('employee.form.save')}
        </Button>
        <Button onClick={onCancel}>{t('employee.form.cancel')}</Button>
      </Space>
    </Form>
  );
}
