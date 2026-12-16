import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons';
import { Button, Empty, Skeleton, Space, Table, Tooltip } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import dayjs from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { formatVnd } from '../../../shared/ui/money';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useCreateTaxTable,
  useDeleteTaxTable,
  useTaxTables,
  useUpdateTaxTable,
  type TaxTable,
  type TaxTableRequest,
  type TaxTableType,
} from '../api/usePayroll';
import { PayrollErrorAlert } from './PayrollErrorAlert';
import { TaxTableModal } from './TaxTableModal';

function summarizeTable(row: TaxTable, t: TFunction): string {
  if (row.tableType === 'INSURANCE' && row.insurance) {
    return row.insurance.items
      .map((it) => `${it.code} ${String(it.employeeRatePct)}% (${formatVnd(it.capAmount)})`)
      .join(' · ');
  }
  if (row.tableType === 'PIT_BRACKET' && row.pit) {
    return `${String(row.pit.brackets.length)} (${row.pit.brackets.map((b) => `${String(b.ratePct)}%`).join(', ')})`;
  }
  if (row.tableType === 'FAMILY_DEDUCTION' && row.familyDeduction) {
    return `${t('payroll.taxTables.deduction.self')}: ${formatVnd(row.familyDeduction.selfDeduction)} · ${t('payroll.taxTables.deduction.dependent')}: ${formatVnd(row.familyDeduction.dependentDeduction)}`;
  }
  return '—';
}

interface TaxTablePermissions {
  canCreate: boolean;
  canUpdate: boolean;
  canDelete: boolean;
}

function RowActions({
  t,
  row,
  perms,
  onEdit,
  onDelete,
}: {
  t: TFunction;
  row: TaxTable;
  perms: TaxTablePermissions;
  onEdit: (row: TaxTable) => void;
  onDelete: (row: TaxTable) => void;
}): ReactElement {
  return (
    <Space size={4}>
      {perms.canUpdate && (
        <Tooltip title={t('payroll.taxTables.editTable')}>
          <Button
            type="text"
            icon={<EditOutlined />}
            aria-label={t('payroll.taxTables.editTable')}
            onClick={() => {
              onEdit(row);
            }}
          />
        </Tooltip>
      )}
      {perms.canDelete && (
        <Tooltip title={t('common.delete')}>
          <Button
            type="text"
            danger
            icon={<DeleteOutlined />}
            aria-label={t('payroll.taxTables.deleteTitle', { date: row.effectiveFrom })}
            onClick={() => {
              onDelete(row);
            }}
          />
        </Tooltip>
      )}
    </Space>
  );
}

function buildColumns(
  t: TFunction,
  perms: TaxTablePermissions,
  onEdit: (row: TaxTable) => void,
  onDelete: (row: TaxTable) => void,
): ColumnsType<TaxTable> {
  const base: ColumnsType<TaxTable> = [
    {
      title: t('payroll.taxTables.effectiveFrom'),
      dataIndex: 'effectiveFrom',
      width: 140,
      render: (d: string) => dayjs(d).format('DD/MM/YYYY'),
    },
    {
      title: t('payroll.taxTables.title'),
      key: 'summary',
      render: (_, row) => summarizeTable(row, t),
    },
    {
      title: t('payroll.taxTables.note'),
      dataIndex: 'note',
      width: 220,
      render: (v: string | null | undefined) => v ?? '—',
    },
  ];
  if (!perms.canUpdate && !perms.canDelete) return base;
  return [
    ...base,
    {
      title: t('payroll.formulas.columns.actions'),
      key: 'actions',
      width: 110,
      render: (_, row) => (
        <RowActions t={t} row={row} perms={perms} onEdit={onEdit} onDelete={onDelete} />
      ),
    },
  ];
}

function useTaxTableCrud(companyId: string) {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const createMut = useCreateTaxTable(companyId);
  const updateMut = useUpdateTaxTable(companyId);
  const deleteMut = useDeleteTaxTable(companyId);

  const save = (editingId: string | null, body: TaxTableRequest, onDone: () => void): void => {
    const date = dayjs(body.effectiveFrom).format('DD/MM/YYYY');
    if (editingId) {
      updateMut.mutate(
        { tableId: editingId, body },
        {
          onSuccess: () => {
            notify.success(t('payroll.taxTables.done.updated', { date }));
            onDone();
          },
        },
      );
      return;
    }
    createMut.mutate(body, {
      onSuccess: () => {
        notify.success(t('payroll.taxTables.done.created', { date }));
        onDone();
      },
    });
  };

  const remove = (row: TaxTable): void => {
    const date = dayjs(row.effectiveFrom).format('DD/MM/YYYY');
    confirm({
      title: t('payroll.taxTables.deleteTitle', { date }),
      description: t('payroll.taxTables.deleteConfirm', { date }),
      confirmText: t('common.delete'),
      onConfirm: async () => {
        await deleteMut.mutateAsync(row.id);
        notify.success(t('payroll.taxTables.done.deleted', { date }));
      },
    });
  };

  return {
    saving: createMut.isPending || updateMut.isPending,
    mutationError: createMut.error ?? updateMut.error ?? deleteMut.error,
    save,
    remove,
  };
}

function TaxTablesContent({
  loading,
  rows,
  perms,
  onEdit,
  onDelete,
}: {
  loading: boolean;
  rows: TaxTable[];
  perms: TaxTablePermissions;
  onEdit: (row: TaxTable) => void;
  onDelete: (row: TaxTable) => void;
}): ReactElement {
  const { t } = useTranslation();
  if (loading) return <Skeleton active paragraph={{ rows: 4 }} />;
  return (
    <Table
      rowKey="id"
      dataSource={rows}
      pagination={false}
      scroll={{ x: 'max-content' }}
      locale={{ emptyText: <Empty description={t('payroll.taxTables.empty')} /> }}
      columns={buildColumns(t, perms, onEdit, onDelete)}
    />
  );
}

interface TaxTablesTabProps extends TaxTablePermissions {
  companyId: string;
  tableType: TaxTableType;
}

/** Lists and manages effective-dated tax/insurance/deduction tables of one type (US-32). */
export function TaxTablesTab({
  companyId,
  tableType,
  canCreate,
  canUpdate,
  canDelete,
}: TaxTablesTabProps): ReactElement {
  const { t } = useTranslation();
  const listQuery = useTaxTables(companyId, tableType);
  const crud = useTaxTableCrud(companyId);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<TaxTable | null>(null);
  const closeModal = (): void => {
    setModalOpen(false);
    setEditing(null);
  };
  return (
    <div>
      {canCreate && (
        <div className="mb-3 flex justify-end">
          <Button
            type="primary"
            icon={<PlusOutlined />}
            onClick={() => {
              setEditing(null);
              setModalOpen(true);
            }}
          >
            {t('payroll.taxTables.addTable')}
          </Button>
        </div>
      )}
      <PayrollErrorAlert error={listQuery.error ?? crud.mutationError} />
      <TaxTablesContent
        loading={listQuery.isLoading}
        rows={listQuery.data ?? []}
        perms={{ canCreate, canUpdate, canDelete }}
        onEdit={(row) => {
          setEditing(row);
          setModalOpen(true);
        }}
        onDelete={crud.remove}
      />
      <TaxTableModal
        key={`${tableType}-${editing?.id ?? 'new'}-${modalOpen ? 'open' : 'closed'}`}
        open={modalOpen}
        tableType={tableType}
        initial={editing}
        saving={crud.saving}
        error={crud.mutationError}
        onCancel={closeModal}
        onSave={(body) => {
          crud.save(editing?.id ?? null, body, closeModal);
        }}
      />
    </div>
  );
}
