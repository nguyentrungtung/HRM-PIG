import { Button, Drawer, Empty, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import dayjs from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useFormulaSetHistory,
  useRestoreFormulaSet,
  type FormulaSetSummary,
} from '../api/usePayroll';
import { PayrollErrorAlert } from './PayrollErrorAlert';

interface Props {
  companyId: string;
  open: boolean;
  canUpdate: boolean;
  onClose: () => void;
  onRestored?: () => void;
}

function buildColumns(
  t: TFunction,
  canUpdate: boolean,
  pending: boolean,
  onRestore: (id: string, versionNumber: number) => void,
): ColumnsType<FormulaSetSummary> {
  return [
    {
      title: t('payroll.formulas.columns.version'),
      dataIndex: 'versionNumber',
      render: (ver: number, row) => (
        <span className="font-medium">
          v{ver}{' '}
          {row.active && (
            <Tag color="green">{t('payroll.formulas.versionBadge', { version: ver })}</Tag>
          )}
        </span>
      ),
    },
    { title: t('payroll.formulas.columns.itemCount'), dataIndex: 'itemCount', width: 90 },
    {
      title: t('payroll.formulas.columns.createdBy'),
      dataIndex: 'createdByName',
      render: (v: string | null | undefined) => v ?? '—',
    },
    {
      title: t('payroll.formulas.columns.createdAt'),
      dataIndex: 'createdAt',
      render: (v: string) => dayjs(v).format('DD/MM/YYYY HH:mm'),
    },
    {
      title: t('payroll.formulas.columns.note'),
      dataIndex: 'note',
      render: (v: string | null | undefined) => v ?? '—',
    },
    {
      title: t('payroll.formulas.columns.actions'),
      key: 'actions',
      render: (_, row) =>
        !row.active && canUpdate ? (
          <Button
            size="small"
            loading={pending}
            onClick={() => {
              onRestore(row.id, row.versionNumber);
            }}
          >
            {t('payroll.formulas.restore')}
          </Button>
        ) : null,
    },
  ];
}

/** Drawer listing historical formula versions with one-click restore (US-30). */
export function FormulaHistoryDrawer({
  companyId,
  open,
  canUpdate,
  onClose,
  onRestored,
}: Props): ReactElement {
  const { t } = useTranslation();
  const confirm = useConfirm();
  const notify = useNotify();
  const [page, setPage] = useState(0);
  const history = useFormulaSetHistory(companyId, page, open);
  const restore = useRestoreFormulaSet(companyId);

  const handleRestore = (id: string, versionNumber: number): void => {
    confirm({
      tone: 'primary',
      title: t('payroll.formulas.restoreTitle', { version: versionNumber }),
      description: t('payroll.formulas.restoreConfirm', { version: versionNumber }),
      confirmText: t('payroll.formulas.restore'),
      onConfirm: async () => {
        const res = await restore.mutateAsync(id);
        notify.success(t('payroll.formulas.done.restored', { version: res.versionNumber }));
        onRestored?.();
        onClose();
      },
    });
  };

  return (
    <Drawer open={open} onClose={onClose} title={t('payroll.formulas.history')} size="large">
      <PayrollErrorAlert error={history.error ?? restore.error} />
      <Table
        rowKey="id"
        loading={history.isLoading}
        dataSource={history.data?.content ?? []}
        locale={{ emptyText: <Empty description={t('payroll.formulas.historyEmpty')} /> }}
        pagination={{
          current: page + 1,
          pageSize: 20,
          total: history.data?.totalElements ?? 0,
          onChange: (next) => {
            setPage(next - 1);
          },
        }}
        columns={buildColumns(t, canUpdate, restore.isPending, handleRestore)}
      />
    </Drawer>
  );
}
