import { Alert, Descriptions, Table, Tabs, Tag, type DescriptionsProps } from 'antd';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useUnits } from '../../organization';
import { useCompanies } from '../../workspace';
import { useCustomFields, type CustomField } from '../api/useCustomFields';
import type { Employee } from '../api/useEmployees';

const DATE_FORMAT = 'DD/MM/YYYY';

function date(value: string | null | undefined): string {
  return value ? dayjs(value).format(DATE_FORMAT) : '';
}

/** A cell of the dependents / education tables. */
function cell(column: string, value: unknown): string {
  if (column === 'dateOfBirth') {
    return date(typeof value === 'string' ? value : null);
  }
  return typeof value === 'string' || typeof value === 'number' ? String(value) : '';
}

function generalItems(t: TFunction, e: Employee, names: { company: string; unit: string }) {
  const item = (key: string, children: string | null | undefined) => ({
    key,
    label: t(`employee.fields.${key}`),
    children: children ?? '',
  });
  const contact = e.emergencyContact;
  return [
    item('code', e.code),
    item('attendanceCode', e.attendanceCode),
    item('fullName', e.fullName),
    item('company', names.company),
    item('unit', names.unit),
    item('jobTitle', e.jobTitle),
    item('hireDate', date(e.hireDate)),
    item('dateOfBirth', e.pseudonymizedAt ? '—' : date(e.dateOfBirth)),
    item('gender', t(`employee.genders.${e.gender}`)),
    item('nationalId', e.nationalId),
    item('phone', e.phone),
    item('email', e.email),
    item('address', e.address),
    item('taxCode', e.taxCode),
    item('socialInsuranceNo', e.socialInsuranceNo),
    item('bankAccount', e.bankAccount),
    item('bankName', e.bankName),
    item(
      'emergencyName',
      contact ? [contact.name, contact.relation, contact.phone].filter(Boolean).join(' · ') : '',
    ),
  ] satisfies DescriptionsProps['items'];
}

/** Custom field values in field order ("Thông tin khác", US-03). */
function customItems(e: Employee, fields: readonly CustomField[]) {
  return fields.map((f) => {
    const value = e.customValues[f.id];
    return {
      key: `custom-${f.id}`,
      label: f.name,
      children: f.type === 'DATE' ? date(value) : (value ?? ''),
    };
  }) satisfies DescriptionsProps['items'];
}

function ListTab({ e, kind }: { e: Employee; kind: 'dependents' | 'education' }): ReactElement {
  const { t } = useTranslation();
  const columns =
    kind === 'dependents'
      ? ['fullName', 'relation', 'dateOfBirth', 'taxCode']
      : ['level', 'school', 'major', 'graduationYear'];
  const rows: Record<string, unknown>[] = kind === 'dependents' ? e.dependents : e.education;
  return (
    <Table
      rowKey={(_, index) => String(index)}
      pagination={false}
      dataSource={rows}
      columns={columns.map((c) => ({
        title: t(`employee.fields.${c}`),
        dataIndex: c,
        render: (value: unknown) => cell(c, value),
      }))}
    />
  );
}

/** "Thông tin khác" of a record, when its company has custom fields (US-03). */
function CustomDetails({
  employee,
  mine,
}: {
  employee: Employee;
  mine: boolean;
}): ReactElement | null {
  const { t } = useTranslation();
  const fields = useCustomFields(employee.companyId, mine);
  if (!fields.data || fields.data.length === 0) {
    return null;
  }
  return (
    <Descriptions
      className="mt-4"
      bordered
      title={t('employee.custom.section')}
      column={{ xs: 1, md: 2 }}
      items={customItems(employee, fields.data)}
    />
  );
}

/** Names of the record's company and unit, '' until they load. */
function useNames(employee: Employee): { company: string; unit: string } {
  const companies = useCompanies();
  const units = useUnits(employee.companyId);
  return {
    company: companies.data?.find((c) => c.id === employee.companyId)?.name ?? '',
    unit: units.data?.find((u) => u.id === employee.unitId)?.name ?? '',
  };
}

/**
 * Read-only record: general information with the custom fields, dependents and education in tabs (US-02, US-05).
 * `mine`: the caller's own record, whose custom fields come from "my" endpoint.
 */
export function EmployeeDetails({
  employee,
  mine = false,
}: {
  employee: Employee;
  mine?: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const names = useNames(employee);
  const general = (
    <>
      {employee.pseudonymizedAt && (
        <>
          <Tag color="#531dab" className="mb-3">
            {t('employee.statuses.PSEUDONYMIZED')}
          </Tag>
          <Alert
            className="mb-3"
            type="info"
            showIcon
            title={t('employee.view.pseudonymized', {
              date: dayjs(employee.pseudonymizedAt).format(DATE_FORMAT),
            })}
          />
        </>
      )}
      {employee.sensitiveMasked && <Tag className="mb-3">{t('employee.view.masked')}</Tag>}
      <Descriptions bordered column={{ xs: 1, md: 2 }} items={generalItems(t, employee, names)} />
      <CustomDetails employee={employee} mine={mine} />
    </>
  );
  return (
    <Tabs
      items={[
        { key: 'general', label: t('employee.tabs.general'), children: general },
        {
          key: 'dependents',
          label: t('employee.tabs.dependents'),
          children: <ListTab e={employee} kind="dependents" />,
        },
        {
          key: 'education',
          label: t('employee.tabs.education'),
          children: <ListTab e={employee} kind="education" />,
        },
      ]}
    />
  );
}
