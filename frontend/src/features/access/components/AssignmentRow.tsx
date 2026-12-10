import { Button, Form, Select, TreeSelect } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { buildTree, useCompanies, useUnits } from '../../organization';
import { useRoles } from '../api/useAccess';

export interface AssignmentForm {
  companyId?: string;
  roleId?: string;
  unitId?: string;
}

interface AssignmentRowProps {
  /** Index in the `assignments` form list. */
  name: number;
  onRemove: () => void;
}

/** One role of an account: company → role → unit (only for UNIT-scoped roles, US-09 AC2). */
export function AssignmentRow({ name, onRemove }: AssignmentRowProps): ReactElement {
  const { t } = useTranslation();
  const form = Form.useFormInstance();
  const companyId = Form.useWatch<string | undefined>(['assignments', name, 'companyId'], form);
  const roleId = Form.useWatch<string | undefined>(['assignments', name, 'roleId'], form);
  const companies = useCompanies();
  const roles = useRoles(companyId);
  const units = useUnits(companyId);
  const role = roles.data?.find((r) => r.id === roleId);
  return (
    <div className="mb-2 flex flex-wrap items-start gap-2">
      <Form.Item
        name={[name, 'companyId']}
        className="mb-0 min-w-40 flex-1"
        rules={[{ required: true, message: t('access.required') }]}
      >
        <Select
          aria-label={t('access.company')}
          placeholder={t('access.company')}
          options={(companies.data ?? []).map((c) => ({ value: c.id, label: c.name }))}
          onChange={() => {
            form.setFieldValue(['assignments', name, 'roleId'], undefined);
            form.setFieldValue(['assignments', name, 'unitId'], undefined);
          }}
        />
      </Form.Item>
      <Form.Item
        name={[name, 'roleId']}
        className="mb-0 min-w-40 flex-1"
        rules={[{ required: true, message: t('access.required') }]}
      >
        <Select
          aria-label={t('access.accounts.role')}
          placeholder={t('access.accounts.role')}
          disabled={!companyId}
          options={(roles.data ?? []).map((r) => ({ value: r.id, label: r.name }))}
        />
      </Form.Item>
      {role?.scope === 'UNIT' && (
        <Form.Item
          name={[name, 'unitId']}
          className="mb-0 min-w-40 flex-1"
          rules={[{ required: true, message: t('access.accounts.unitRequired') }]}
        >
          <TreeSelect
            aria-label={t('access.accounts.unit')}
            placeholder={t('access.accounts.unit')}
            treeDefaultExpandAll
            fieldNames={{ value: 'key', label: 'title' }}
            treeData={buildTree(units.data ?? [])}
          />
        </Form.Item>
      )}
      <Button onClick={onRemove}>{t('access.delete')}</Button>
    </div>
  );
}
