import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons';
import {
  Button,
  Card,
  DatePicker,
  Descriptions,
  Empty,
  Skeleton,
  Space,
  Table,
  Tag,
  Tooltip,
  Typography,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import dayjs from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { formatVnd } from '../../../shared/ui/money';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import {
  useCreateEmployeeSalary,
  useDeleteEmployeeSalary,
  useEmployeeSalaries,
  useUpdateEmployeeSalary,
  type EmployeeSalary,
  type EmployeeSalaryRequest,
} from '../api/useEmployeeSalaries';
import { EmployeeSalaryModal } from './EmployeeSalaryModal';
import { PayrollErrorAlert } from './PayrollErrorAlert';

interface SalaryPermissions {
  canCreate: boolean;
  canUpdate: boolean;
  canDelete: boolean;
}

interface ColumnOptions {
  t: TFunction;
  effectiveId: string | null;
  perms: SalaryPermissions;
  busyId: string | null;
  onEdit: (row: EmployeeSalary) => void;
  onDelete: (row: EmployeeSalary) => void;
}

function formatBank(row: EmployeeSalary): string {
  const parts = [row.bankAccount, row.bankName, row.bankBranch].filter(
    (v): v is string => typeof v === 'string' && v.trim().length > 0,
  );
  return parts.length > 0 ? parts.join(' · ') : '—';
}

function RowActions({
  t,
  row,
  perms,
  busyId,
  onEdit,
  onDelete,
}: {
  t: TFunction;
  row: EmployeeSalary;
  perms: SalaryPermissions;
  busyId: string | null;
  onEdit: (row: EmployeeSalary) => void;
  onDelete: (row: EmployeeSalary) => void;
}): ReactElement {
  return (
    <Space size={4}>
      {perms.canUpdate && (
        <Tooltip title={t('payroll.salary.edit')}>
          <Button
            type="text"
            icon={<EditOutlined />}
            aria-label={t('payroll.salary.edit')}
            disabled={busyId === row.id}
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
            loading={busyId === row.id}
            aria-label={t('payroll.salary.deleteTitle', {
              date: dayjs(row.effectiveFrom).format('DD/MM/YYYY'),
            })}
            onClick={() => {
              onDelete(row);
            }}
          />
        </Tooltip>
      )}
    </Space>
  );
}

function moneyColumn(
  title: string,
  dataIndex: keyof EmployeeSalary,
): ColumnsType<EmployeeSalary>[number] {
  return { title, dataIndex, align: 'right', render: (v: number) => formatVnd(v) };
}

function buildColumns(opts: ColumnOptions): ColumnsType<EmployeeSalary> {
  const { t, effectiveId, perms, busyId, onEdit, onDelete } = opts;
  const cols: ColumnsType<EmployeeSalary> = [
    {
      title: t('payroll.salary.effectiveFrom'),
      dataIndex: 'effectiveFrom',
      width: 175,
      render: (d: string, row) => (
        <Space size={6}>
          <span>{dayjs(d).format('DD/MM/YYYY')}</span>
          {row.id === effectiveId && <Tag color="#166534">{t('payroll.salary.currentBadge')}</Tag>}
        </Space>
      ),
    },
    moneyColumn(t('payroll.salary.baseSalary'), 'baseSalary'),
    moneyColumn(t('payroll.salary.insuranceSalary'), 'insuranceSalary'),
    moneyColumn(t('payroll.salary.taxableAllowance'), 'taxableAllowance'),
    moneyColumn(t('payroll.salary.nonTaxableAllowance'), 'nonTaxableAllowance'),
    {
      title: t('payroll.salary.dependentsCount'),
      dataIndex: 'dependentsCount',
      align: 'right',
      width: 120,
    },
    { title: t('payroll.salary.bankAccount'), key: 'bank', render: (_, row) => formatBank(row) },
  ];
  if (!perms.canUpdate && !perms.canDelete) return cols;
  return [
    ...cols,
    {
      title: t('payroll.formulas.columns.actions'),
      key: 'actions',
      width: 100,
      render: (_, row) => (
        <RowActions
          t={t}
          row={row}
          perms={perms}
          busyId={busyId}
          onEdit={onEdit}
          onDelete={onDelete}
        />
      ),
    },
  ];
}

function EffectiveSummary({
  effective,
  asOf,
}: {
  effective: EmployeeSalary | null | undefined;
  asOf: string;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Card size="small" className="mb-4" title={t('payroll.salary.currentTitle')}>
      {effective ? (
        <Descriptions size="small" column={{ xs: 1, sm: 2, md: 3 }}>
          <Descriptions.Item label={t('payroll.salary.effectiveFrom')}>
            {dayjs(effective.effectiveFrom).format('DD/MM/YYYY')}
          </Descriptions.Item>
          <Descriptions.Item label={t('payroll.salary.baseSalary')}>
            <Typography.Text strong>{formatVnd(effective.baseSalary)}</Typography.Text>
          </Descriptions.Item>
          <Descriptions.Item label={t('payroll.salary.insuranceSalary')}>
            {formatVnd(effective.insuranceSalary)}
          </Descriptions.Item>
          <Descriptions.Item label={t('payroll.salary.taxableAllowance')}>
            {formatVnd(effective.taxableAllowance)}
          </Descriptions.Item>
          <Descriptions.Item label={t('payroll.salary.nonTaxableAllowance')}>
            {formatVnd(effective.nonTaxableAllowance)}
          </Descriptions.Item>
          <Descriptions.Item label={t('payroll.salary.dependentsCount')}>
            {effective.dependentsCount}
          </Descriptions.Item>
          <Descriptions.Item label={t('payroll.salary.bankAccount')}>
            {formatBank(effective)}
          </Descriptions.Item>
          {effective.allowanceDetail && (
            <Descriptions.Item label={t('payroll.salary.allowanceDetail')} span={2}>
              {effective.allowanceDetail}
            </Descriptions.Item>
          )}
          {effective.note && (
            <Descriptions.Item label={t('payroll.salary.note')} span={3}>
              {effective.note}
            </Descriptions.Item>
          )}
        </Descriptions>
      ) : (
        <Typography.Text type="secondary">
          {t('payroll.salary.noEffective', { date: dayjs(asOf).format('DD/MM/YYYY') })}
        </Typography.Text>
      )}
    </Card>
  );
}

function useSalaryDelete(companyId: string, employeeId: string, onReset: () => void) {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const deleteMut = useDeleteEmployeeSalary(companyId, employeeId);
  const [busyId, setBusyId] = useState<string | null>(null);

  const remove = (row: EmployeeSalary): void => {
    if (busyId === row.id) return;
    const date = dayjs(row.effectiveFrom).format('DD/MM/YYYY');
    confirm({
      title: t('payroll.salary.deleteTitle', { date }),
      description: t('payroll.salary.deleteConfirm', { date }),
      confirmText: t('common.delete'),
      onConfirm: async () => {
        onReset();
        deleteMut.reset();
        setBusyId(row.id);
        try {
          await deleteMut.mutateAsync(row.id);
          notify.success(t('payroll.salary.done.deleted', { date }));
        } finally {
          setBusyId(null);
        }
      },
    });
  };

  return {
    busyId,
    deleteError: deleteMut.error,
    resetDelete: deleteMut.reset,
    remove,
  };
}

function useSalaryCrud(companyId: string, employeeId: string) {
  const { t } = useTranslation();
  const notify = useNotify();
  const createMut = useCreateEmployeeSalary(companyId, employeeId);
  const updateMut = useUpdateEmployeeSalary(companyId, employeeId);
  const resetSave = (): void => {
    createMut.reset();
    updateMut.reset();
  };
  const del = useSalaryDelete(companyId, employeeId, resetSave);
  const resetErrors = (): void => {
    resetSave();
    del.resetDelete();
  };

  const save = async (
    editingId: string | null,
    body: EmployeeSalaryRequest,
    onDone: () => void,
  ): Promise<void> => {
    if (createMut.isPending || updateMut.isPending) return;
    resetErrors();
    const date = dayjs(body.effectiveFrom).format('DD/MM/YYYY');
    const msgKey = editingId ? 'payroll.salary.done.updated' : 'payroll.salary.done.created';
    try {
      await (editingId
        ? updateMut.mutateAsync({ salaryId: editingId, body })
        : createMut.mutateAsync(body));
      notify.success(t(msgKey, { date }));
      onDone();
    } catch {
      // Mutation error state is surfaced by PayrollErrorAlert inside the modal.
    }
  };

  return {
    saving: createMut.isPending || updateMut.isPending,
    createError: createMut.error,
    updateError: updateMut.error,
    deleteError: del.deleteError,
    busyId: del.busyId,
    resetErrors,
    save,
    remove: del.remove,
  };
}

function SalaryToolbar({
  asOf,
  canCreate,
  onAsOfChange,
  onAdd,
}: {
  asOf: string | undefined;
  canCreate: boolean;
  onAsOfChange: (next: string | undefined) => void;
  onAdd: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
      <Space wrap>
        <Typography.Text strong>{t('payroll.salary.asOf')}:</Typography.Text>
        <DatePicker
          aria-label={t('payroll.salary.asOf')}
          format="DD/MM/YYYY"
          value={asOf ? dayjs(asOf) : null}
          onChange={(d) => {
            onAsOfChange(d ? d.format('YYYY-MM-DD') : undefined);
          }}
        />
      </Space>
      {canCreate && (
        <Button type="primary" icon={<PlusOutlined />} onClick={onAdd}>
          {t('payroll.salary.add')}
        </Button>
      )}
    </div>
  );
}

function useSalaryPermissions(companyId: string): SalaryPermissions & { canView: boolean } {
  const me = useMe();
  const hasSensitive = can(me.data, companyId, 'SENSITIVE:VIEW');
  return {
    canView: hasSensitive && can(me.data, companyId, 'PAYROLL:VIEW'),
    canCreate: hasSensitive && can(me.data, companyId, 'PAYROLL:CREATE'),
    canUpdate: hasSensitive && can(me.data, companyId, 'PAYROLL:UPDATE'),
    canDelete: hasSensitive && can(me.data, companyId, 'PAYROLL:DELETE'),
  };
}

function SalaryTabBody({
  loading,
  hasError,
  overview,
  fallbackAsOf,
  perms,
  busyId,
  onEdit,
  onDelete,
}: {
  loading: boolean;
  hasError: boolean;
  overview: ReturnType<typeof useEmployeeSalaries>['data'];
  fallbackAsOf: string;
  perms: SalaryPermissions;
  busyId: string | null;
  onEdit: (row: EmployeeSalary) => void;
  onDelete: (row: EmployeeSalary) => void;
}): ReactElement | null {
  const { t } = useTranslation();
  if (loading) return <Skeleton active paragraph={{ rows: 5 }} />;
  if (hasError || !overview) return null;
  if (overview.history.length === 0) return <Empty description={t('payroll.salary.empty')} />;
  return (
    <>
      <EffectiveSummary effective={overview.effective} asOf={overview.asOf || fallbackAsOf} />
      <Table<EmployeeSalary>
        rowKey="id"
        dataSource={overview.history}
        pagination={false}
        scroll={{ x: 'max-content' }}
        columns={buildColumns({
          t,
          effectiveId: overview.effective?.id ?? null,
          perms,
          busyId,
          onEdit,
          onDelete,
        })}
      />
    </>
  );
}

/**
 * Employee profile "Lương" tab (US-33, BR-03). Requires PAYROLL:VIEW + SENSITIVE:VIEW;
 * renders Loading, Error, Empty, and Success states with effective-dated salary history.
 */
export function EmployeeSalaryTab({
  companyId,
  employeeId,
}: {
  companyId: string;
  employeeId: string;
}): ReactElement | null {
  const perms = useSalaryPermissions(companyId);
  const [asOf, setAsOf] = useState<string | undefined>(undefined);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<EmployeeSalary | null>(null);
  const overview = useEmployeeSalaries(companyId, employeeId, asOf, perms.canView);
  const crud = useSalaryCrud(companyId, employeeId);

  if (!perms.canView) return null;

  const closeModal = (): void => {
    crud.resetErrors();
    setModalOpen(false);
    setEditing(null);
  };
  const openModal = (row: EmployeeSalary | null): void => {
    crud.resetErrors();
    setEditing(row);
    setModalOpen(true);
  };
  const modalKey = `${editing?.id ?? 'new'}-${modalOpen ? 'open' : 'closed'}`;
  const modalError = editing ? crud.updateError : crud.createError;

  return (
    <div>
      <SalaryToolbar
        asOf={asOf}
        canCreate={perms.canCreate}
        onAsOfChange={setAsOf}
        onAdd={() => {
          openModal(null);
        }}
      />
      <PayrollErrorAlert error={overview.error ?? crud.deleteError} />
      <SalaryTabBody
        loading={overview.isLoading}
        hasError={Boolean(overview.error)}
        overview={overview.data}
        fallbackAsOf={asOf ?? dayjs().format('YYYY-MM-DD')}
        perms={perms}
        busyId={crud.busyId}
        onEdit={openModal}
        onDelete={crud.remove}
      />
      <EmployeeSalaryModal
        key={modalKey}
        open={modalOpen}
        initial={editing}
        saving={crud.saving}
        error={modalError}
        onCancel={closeModal}
        onSave={(body) => crud.save(editing?.id ?? null, body, closeModal)}
      />
    </div>
  );
}
