import { Space, Tabs, Typography } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useWorkingCompany } from '../../workspace';
import { ImportTab } from '../components/ImportTab';
import { LocationsTab } from '../components/LocationsTab';
import { MappingsTab } from '../components/MappingsTab';

/** HR page for timekeeper file imports, column-mapping templates, and IP/GPS geofences (US-20, US-21). */
export function AttendanceImportsPage(): ReactElement | null {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  if (!companyId) {
    return null;
  }

  return (
    <Space orientation="vertical" size="middle" className="w-full">
      <Typography.Title level={3} className="!m-0">
        {t('attendance.imports.title')}
      </Typography.Title>
      <Tabs
        items={[
          {
            key: 'import',
            label: t('attendance.imports.tabs.import'),
            children: <ImportTab companyId={companyId} />,
          },
          {
            key: 'mappings',
            label: t('attendance.imports.tabs.mappings'),
            children: <MappingsTab companyId={companyId} />,
          },
          {
            key: 'locations',
            label: t('attendance.imports.tabs.locations'),
            children: <LocationsTab companyId={companyId} />,
          },
        ]}
      />
    </Space>
  );
}
