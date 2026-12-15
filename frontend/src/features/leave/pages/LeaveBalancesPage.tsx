import { Button, Input, Select, Table, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useQueryClient } from '@tanstack/react-query';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { can, useMe } from '../../identity';
import { ExcelImportPanel } from '../../../shared/ui/ExcelImportPanel';
import { useWorkingCompany } from '../../workspace';
import { leaveKeys, useLeaveBalances, type LeaveBalance } from '../api/useLeave';
import { AdjustModal } from '../components/AdjustModal';
import { ErrorAlert } from '../components/ErrorAlert';
import { PolicyCard } from '../components/PolicyCard';

const PAGE_SIZE = 20;

function yearOptions(): { value: number; label: string }[] {
  const now = new Date().getFullYear();
  return [now - 1, now, now + 1].map((year) => ({ value: year, label: String(year) }));
}

function buildColumns(
  t: TFunction,
  canManage: boolean,
  onAdjust: (row: LeaveBalance) => void,
): ColumnsType<LeaveBalance> {
  const days = (key: keyof LeaveBalance, title: string): ColumnsType<LeaveBalance>[number] => ({
    title,
    dataIndex: key,
    align: 'right',
  });
  return [
    { title: t('leave.balances.code'), dataIndex: 'employeeCode' },
    { title: t('leave.balances.employee'), dataIndex: 'employeeName' },
    days('annualQuota', t('leave.balances.annualQuota')),
    days('entitled', t('leave.balances.entitled')),
    days('carriedOver', t('leave.balances.carriedOver')),
    days('adjusted', t('leave.balances.adjusted')),
    days('used', t('leave.balances.used')),
    days('remaining', t('leave.balances.remaining')),
    ...(canManage
      ? [
          {
            title: t('leave.balances.actions'),
            key: 'actions',
            render: (_: unknown, row: LeaveBalance) => (
              <Button
                size="small"
                onClick={() => {
                  onAdjust(row);
                }}
              >
                {t('leave.balances.adjust')}
              </Button>
            ),
          },
        ]
      : []),
  ];
}

function BalanceToolbar({
  year,
  onYear,
  onSearch,
}: {
  year: number;
  onYear: (year: number) => void;
  onSearch: (q: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap gap-2">
      <Select
        aria-label={t('leave.balances.year')}
        value={year}
        options={yearOptions()}
        onChange={onYear}
      />
      <Input.Search
        allowClear
        className="max-w-xs"
        placeholder={t('leave.balances.search')}
        onSearch={(value) => {
          onSearch(value.trim());
        }}
      />
    </div>
  );
}

/** Opening balances from Excel (TASK-036 AC5). */
function OpeningImport({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  return (
    <ExcelImportPanel
      title={t('leave.openingImport.title')}
      hint={t('leave.openingImport.hint')}
      templateUrl="/api/v1/leave-opening-import-template"
      uploadPath={`/companies/${encodeURIComponent(companyId)}/leave-balances/opening-imports`}
      onImported={() => {
        void queryClient.invalidateQueries({ queryKey: leaveKeys.all });
      }}
    />
  );
}

/** HR only: the policy and the opening-balance import. */
function ManageCards({ companyId }: { companyId: string }): ReactElement {
  return (
    <>
      <PolicyCard companyId={companyId} />
      <OpeningImport companyId={companyId} />
    </>
  );
}

/** Leave balances of the working company (US-18): everyone sees what their data scope allows; HR also edits the policy. */
export function LeaveBalancesPage(): ReactElement {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const me = useMe();
  const canManage = can(me.data, companyId, 'ATTENDANCE:UPDATE');
  const [year, setYear] = useState(new Date().getFullYear());
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const [target, setTarget] = useState<LeaveBalance | null>(null);
  const list = useLeaveBalances(companyId, year, q, page);

  return (
    <div>
      <Typography.Title level={3} className="mb-4">
        {t('leave.balances.title')}
      </Typography.Title>
      {canManage && companyId && <ManageCards companyId={companyId} />}
      <BalanceToolbar
        year={year}
        onYear={(next) => {
          setYear(next);
          setPage(0);
        }}
        onSearch={(next) => {
          setQ(next);
          setPage(0);
        }}
      />
      <ErrorAlert error={list.error} />
      <Table<LeaveBalance>
        rowKey="employeeId"
        loading={list.isLoading}
        columns={buildColumns(t, canManage, setTarget)}
        dataSource={list.data?.content ?? []}
        locale={{ emptyText: t('leave.balances.empty') }}
        pagination={{
          current: page + 1,
          pageSize: PAGE_SIZE,
          total: list.data?.totalElements ?? 0,
          onChange: (next) => {
            setPage(next - 1);
          },
        }}
      />
      {companyId && target && (
        <AdjustModal
          key={target.employeeId}
          companyId={companyId}
          balance={target}
          onClose={() => {
            setTarget(null);
          }}
        />
      )}
    </div>
  );
}
