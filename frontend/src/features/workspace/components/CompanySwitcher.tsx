import { BankOutlined } from '@ant-design/icons';
import { Select } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useWorkingCompany } from '../api/workingCompany';

/**
 * Header picker of the working company (TASK-057 AC5): every company-bound page and the rights shown follow it.
 * One company only → its name, no dropdown.
 */
export function CompanySwitcher(): ReactElement | null {
  const { t } = useTranslation();
  const { companyId, companies, setCompanyId } = useWorkingCompany();
  if (companies.length === 0) {
    return null;
  }
  if (companies.length === 1) {
    return (
      <span className="flex items-center gap-2 text-text" title={t('organization.working.label')}>
        <BankOutlined aria-hidden />
        <span className="max-w-60 truncate">{companies[0]?.name}</span>
      </span>
    );
  }
  return (
    <Select
      aria-label={t('organization.working.label')}
      className="w-60 max-w-[40vw]"
      prefix={<BankOutlined aria-hidden />}
      value={companyId}
      onChange={setCompanyId}
      options={companies.map((company) => ({ value: company.id, label: company.name }))}
      popupMatchSelectWidth={false}
    />
  );
}
