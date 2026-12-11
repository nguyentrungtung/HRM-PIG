import { Alert, Button, Form, Space } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { errorKey, fieldErrors } from '../api/errors';
import { useSaveEmployee, type Employee, type EmployeeSaved } from '../api/useEmployees';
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

/** Create or edit a record (US-02, BR-07); server field errors land on their fields. */
export function EmployeeForm({
  employee,
  companyId,
  onSaved,
  onCancel,
}: EmployeeFormProps): ReactElement {
  const { t } = useTranslation();
  const save = useSaveEmployee();
  const [form] = Form.useForm<EmployeeFormValues>();
  const submit = (values: EmployeeFormValues): void => {
    const body = toRequest(values, employee?.version);
    const change = employee
      ? { kind: 'update' as const, id: employee.id, body }
      : { kind: 'create' as const, body };
    save.mutate(change, {
      onSuccess: onSaved,
      onError: (error) => {
        form.setFields(
          fieldErrors(error).map((e) => ({
            // top-level names only; nested paths (dependents[0].taxCode) stay in the alert
            name: (SERVER_FIELDS[e.field] ?? e.field) as keyof EmployeeFormValues,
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
        employee ? fromEmployee(employee) : { companyId, dependents: [], education: [] }
      }
      onFinish={submit}
    >
      {save.error && (
        <Alert className="mb-4" type="error" showIcon title={t(errorKey(save.error))} />
      )}
      <div className="grid gap-x-4 md:grid-cols-2">
        <PlacementFields />
        <PersonFields />
        <ContactFields />
        <JobFields employeeId={employee?.id} managerName={employee?.managerName} />
        <AddressFields />
        <MoneyFields />
      </div>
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
