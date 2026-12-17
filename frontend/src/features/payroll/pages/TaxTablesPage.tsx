import { Alert, Card, DatePicker, Descriptions, Skeleton, Tabs, Tag, Typography } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { formatVnd } from '../../../shared/ui/money';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { useEffectiveTaxTables } from '../api/usePayroll';
import { OvertimeRatesTab } from '../components/OvertimeRatesTab';
import { PayrollErrorAlert } from '../components/PayrollErrorAlert';
import { TaxTablesTab } from '../components/TaxTablesTab';

function EffectiveSummary({
  data,
}: {
  data: ReturnType<typeof useEffectiveTaxTables>['data'];
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Descriptions size="small" column={{ xs: 1, md: 3 }}>
      <Descriptions.Item label={t('payroll.taxTables.tabs.INSURANCE')}>
        {data?.insurance ? (
          <Tag color="blue">{dayjs(data.insurance.effectiveFrom).format('DD/MM/YYYY')}</Tag>
        ) : (
          '—'
        )}
      </Descriptions.Item>
      <Descriptions.Item label={t('payroll.taxTables.tabs.PIT_BRACKET')}>
        {data?.pit ? (
          <Tag color="purple">{dayjs(data.pit.effectiveFrom).format('DD/MM/YYYY')}</Tag>
        ) : (
          '—'
        )}
      </Descriptions.Item>
      <Descriptions.Item label={t('payroll.taxTables.tabs.FAMILY_DEDUCTION')}>
        {data?.familyDeduction?.familyDeduction ? (
          <span>
            {formatVnd(data.familyDeduction.familyDeduction.selfDeduction)} /{' '}
            {formatVnd(data.familyDeduction.familyDeduction.dependentDeduction)}
          </span>
        ) : (
          '—'
        )}
      </Descriptions.Item>
    </Descriptions>
  );
}

function EffectivePreviewCard({
  companyId,
  month,
  onMonthChange,
}: {
  companyId: string;
  month: Dayjs;
  onMonthChange: (next: Dayjs) => void;
}): ReactElement {
  const { t } = useTranslation();
  const query = useEffectiveTaxTables(companyId, month.format('YYYY-MM'));

  return (
    <Card className="mb-4">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <Typography.Title level={5} className="m-0">
          {t('payroll.taxTables.effectiveCheckTitle')}
        </Typography.Title>
        <DatePicker
          picker="month"
          format="MM/YYYY"
          allowClear={false}
          aria-label={t('payroll.taxTables.effectiveCheckMonth')}
          value={month}
          onChange={(next) => {
            if (next) onMonthChange(next);
          }}
        />
      </div>
      <PayrollErrorAlert error={query.error} />
      {query.isLoading ? (
        <Skeleton active paragraph={{ rows: 2 }} />
      ) : (
        <EffectiveSummary data={query.data} />
      )}
    </Card>
  );
}

function buildTabItems(
  companyId: string,
  t: ReturnType<typeof useTranslation>['t'],
  perms: { canCreate: boolean; canUpdate: boolean; canDelete: boolean },
) {
  return [
    {
      key: 'INSURANCE',
      label: t('payroll.taxTables.tabs.INSURANCE'),
      children: <TaxTablesTab companyId={companyId} tableType="INSURANCE" {...perms} />,
    },
    {
      key: 'PIT_BRACKET',
      label: t('payroll.taxTables.tabs.PIT_BRACKET'),
      children: <TaxTablesTab companyId={companyId} tableType="PIT_BRACKET" {...perms} />,
    },
    {
      key: 'FAMILY_DEDUCTION',
      label: t('payroll.taxTables.tabs.FAMILY_DEDUCTION'),
      children: <TaxTablesTab companyId={companyId} tableType="FAMILY_DEDUCTION" {...perms} />,
    },
    {
      key: 'OVERTIME',
      label: t('payroll.taxTables.tabs.OVERTIME'),
      children: <OvertimeRatesTab companyId={companyId} canUpdate={perms.canUpdate} />,
    },
  ];
}

function TaxTablesContent({
  companyId,
  perms,
}: {
  companyId: string;
  perms: { canCreate: boolean; canUpdate: boolean; canDelete: boolean };
}): ReactElement {
  const { t } = useTranslation();
  const [checkMonth, setCheckMonth] = useState<Dayjs>(() => dayjs());

  return (
    <div className="min-w-0 max-w-full overflow-x-hidden">
      <Typography.Title level={3} className="mb-4">
        {t('payroll.taxTables.title')}
      </Typography.Title>
      <EffectivePreviewCard
        companyId={companyId}
        month={checkMonth}
        onMonthChange={setCheckMonth}
      />
      <Tabs items={buildTabItems(companyId, t, perms)} />
    </div>
  );
}

/** Manages effective-dated insurance, progressive PIT, family deduction, and OT rates (US-32). */
export function TaxTablesPage(): ReactElement | null {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const me = useMe();

  if (!companyId) return null;
  if (me.isLoading) return <Skeleton active paragraph={{ rows: 3 }} />;
  if (!can(me.data, companyId, 'PAYROLL:VIEW')) {
    return <Alert type="error" showIcon title={t('payroll.errors.forbidden')} />;
  }

  const perms = {
    canCreate: can(me.data, companyId, 'PAYROLL:CREATE'),
    canUpdate: can(me.data, companyId, 'PAYROLL:UPDATE'),
    canDelete: can(me.data, companyId, 'PAYROLL:DELETE'),
  };

  return <TaxTablesContent key={companyId} companyId={companyId} perms={perms} />;
}
