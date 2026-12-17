import {
  ArrowDownOutlined,
  ArrowUpOutlined,
  DeleteOutlined,
  EditOutlined,
  HistoryOutlined,
  PlayCircleOutlined,
  PlusOutlined,
  SaveOutlined,
} from '@ant-design/icons';
import {
  Alert,
  Button,
  Empty,
  Input,
  Skeleton,
  Space,
  Table,
  Tag,
  Tooltip,
  Typography,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { isFormulaSetNotFound, payrollErrorKey, payrollErrorValues } from '../api/errors';
import {
  useActiveFormulaSet,
  usePayrollVariables,
  useSaveFormulaSet,
  type FormulaItemRequest,
} from '../api/usePayroll';
import { FormulaHistoryDrawer } from '../components/FormulaHistoryDrawer';
import { FormulaItemModal } from '../components/FormulaItemModal';
import { PayrollErrorAlert } from '../components/PayrollErrorAlert';

function renumber(items: readonly FormulaItemRequest[]): FormulaItemRequest[] {
  return items.map((item, idx) => ({ ...item, displayOrder: idx + 1 }));
}

function errorForRow(
  error: Error | null,
  code: string,
  t: TFunction,
): { start: number; end: number; message: string } | null {
  if (!error) return null;
  const values = payrollErrorValues(error);
  if (values.itemCode !== code) return null;
  const start = typeof values.startOffset === 'number' ? values.startOffset : 0;
  const end = typeof values.endOffset === 'number' ? values.endOffset : start;
  return { start, end, message: t(payrollErrorKey(error), values) };
}

function renderExpressionCell(
  expr: string,
  row: FormulaItemRequest,
  saveError: Error | null,
  t: TFunction,
): ReactElement {
  const err = errorForRow(saveError, row.code, t);
  if (!err) return <code className="font-mono text-xs">{expr}</code>;
  return (
    <div>
      <code className="font-mono text-xs">
        <span>{expr.slice(0, err.start)}</span>
        <mark className="bg-danger/20 text-danger px-0.5 font-semibold">
          {expr.slice(err.start, err.end) || '␣'}
        </mark>
        <span>{expr.slice(err.end)}</span>
      </code>
      <Typography.Text type="danger" className="mt-1 block text-xs">
        {err.message}
      </Typography.Text>
    </div>
  );
}

interface TableActions {
  canUpdate: boolean;
  totalCount: number;
  saveError: Error | null;
  onMove: (index: number, delta: -1 | 1) => void;
  onEdit: (row: FormulaItemRequest) => void;
  onRemove: (code: string) => void;
}

function FormulaRowActions({
  t,
  row,
  index,
  actions,
}: {
  t: TFunction;
  row: FormulaItemRequest;
  index: number;
  actions: TableActions;
}): ReactElement {
  return (
    <Space size={4}>
      <Tooltip title={t('payroll.formulas.moveUp')}>
        <Button
          type="text"
          icon={<ArrowUpOutlined />}
          aria-label={t('payroll.formulas.moveUp')}
          disabled={index === 0}
          onClick={() => {
            actions.onMove(index, -1);
          }}
        />
      </Tooltip>
      <Tooltip title={t('payroll.formulas.moveDown')}>
        <Button
          type="text"
          icon={<ArrowDownOutlined />}
          aria-label={t('payroll.formulas.moveDown')}
          disabled={index === actions.totalCount - 1}
          onClick={() => {
            actions.onMove(index, 1);
          }}
        />
      </Tooltip>
      <Tooltip title={t('payroll.formulas.editItem')}>
        <Button
          type="text"
          icon={<EditOutlined />}
          aria-label={t('payroll.formulas.editItem')}
          onClick={() => {
            actions.onEdit(row);
          }}
        />
      </Tooltip>
      <Tooltip title={t('payroll.formulas.removeItem')}>
        <Button
          type="text"
          danger
          icon={<DeleteOutlined />}
          aria-label={t('payroll.formulas.removeItem')}
          onClick={() => {
            actions.onRemove(row.code);
          }}
        />
      </Tooltip>
    </Space>
  );
}

function buildFormulaColumns(t: TFunction, actions: TableActions): ColumnsType<FormulaItemRequest> {
  const base: ColumnsType<FormulaItemRequest> = [
    { title: t('payroll.formulas.columns.order'), dataIndex: 'displayOrder', width: 70 },
    {
      title: t('payroll.formulas.columns.code'),
      dataIndex: 'code',
      width: 180,
      render: (code: string) => <code className="font-mono text-xs">{code}</code>,
    },
    { title: t('payroll.formulas.columns.name'), dataIndex: 'name', width: 200 },
    {
      title: t('payroll.formulas.columns.kind'),
      dataIndex: 'kind',
      width: 170,
      render: (kind: FormulaItemRequest['kind']) => (
        <Tag color={kind === 'DEDUCTION' ? 'red' : kind === 'TAXABLE_INCOME' ? 'blue' : 'green'}>
          {t(`payroll.formulas.kinds.${kind}`)}
        </Tag>
      ),
    },
    {
      title: t('payroll.formulas.columns.expression'),
      dataIndex: 'expression',
      render: (expr: string, row) => renderExpressionCell(expr, row, actions.saveError, t),
    },
  ];
  if (!actions.canUpdate) return base;
  return [
    ...base,
    {
      title: t('payroll.formulas.columns.actions'),
      key: 'actions',
      width: 150,
      render: (_, row, index) => (
        <FormulaRowActions t={t} row={row} index={index} actions={actions} />
      ),
    },
  ];
}

function FormulaHeader({
  versionNumber,
  canUpdate,
  dirty,
  hasItems,
  saving,
  onHistory,
  onDryRun,
  onAdd,
  onSave,
}: {
  versionNumber?: number;
  canUpdate: boolean;
  dirty: boolean;
  hasItems: boolean;
  saving: boolean;
  onHistory: () => void;
  onDryRun: () => void;
  onAdd: () => void;
  onSave: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <Space wrap>
        <Typography.Title level={3} className="m-0">
          {t('payroll.formulas.title')}
        </Typography.Title>
        {versionNumber !== undefined && (
          <Tag color="blue">{t('payroll.formulas.versionBadge', { version: versionNumber })}</Tag>
        )}
      </Space>
      <Space wrap>
        <Button icon={<HistoryOutlined />} onClick={onHistory}>
          {t('payroll.formulas.history')}
        </Button>
        <Button icon={<PlayCircleOutlined />} onClick={onDryRun}>
          {t('payroll.formulas.dryRun')}
        </Button>
        {canUpdate && (
          <>
            <Button icon={<PlusOutlined />} onClick={onAdd}>
              {t('payroll.formulas.addItem')}
            </Button>
            <Button
              type="primary"
              icon={<SaveOutlined />}
              disabled={!dirty || !hasItems}
              loading={saving}
              onClick={onSave}
            >
              {t('payroll.formulas.saveVersion')}
            </Button>
          </>
        )}
      </Space>
    </div>
  );
}

function FormulaEmptyState({
  canUpdate,
  onAdd,
}: {
  canUpdate: boolean;
  onAdd: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Empty description={t('payroll.formulas.noActive')}>
      <Typography.Text type="secondary" className="mb-3 block">
        {t('payroll.formulas.emptyHint')}
      </Typography.Text>
      {canUpdate && (
        <Button type="primary" icon={<PlusOutlined />} onClick={onAdd}>
          {t('payroll.formulas.addItem')}
        </Button>
      )}
    </Empty>
  );
}

function FormulaUnsavedBanner({
  note,
  onNoteChange,
}: {
  note: string;
  onNoteChange: (val: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Alert
      className="mb-4"
      type="info"
      showIcon
      title={t('payroll.formulas.unsavedChanges')}
      action={
        <Input
          size="small"
          maxLength={500}
          placeholder={t('payroll.formulas.notePlaceholder')}
          value={note}
          onChange={(e) => {
            onNoteChange(e.target.value);
          }}
        />
      }
    />
  );
}

function toDraftItems(
  items: readonly {
    code: string;
    name: string;
    kind: FormulaItemRequest['kind'];
    displayOrder: number;
    expression: string;
  }[] = [],
): FormulaItemRequest[] {
  return items.map((it) => ({
    code: it.code,
    name: it.name,
    kind: it.kind,
    displayOrder: it.displayOrder,
    expression: it.expression,
  }));
}

interface DraftState {
  items: FormulaItemRequest[];
  baseVersionNumber: number | null;
}

function swapItems(
  items: FormulaItemRequest[],
  index: number,
  delta: -1 | 1,
): FormulaItemRequest[] {
  const copy = [...items];
  const current = copy[index];
  const swap = copy[index + delta];
  if (!current || !swap) return items;
  copy[index] = swap;
  copy[index + delta] = current;
  return copy;
}

function useFormulaDraft(companyId: string) {
  const { t } = useTranslation();
  const notify = useNotify();
  const activeQuery = useActiveFormulaSet(companyId);
  const saveMutation = useSaveFormulaSet(companyId);
  const [draft, setDraft] = useState<DraftState | null>(null);
  const [note, setNote] = useState('');
  const draftItems = draft?.items ?? toDraftItems(activeQuery.data?.items);
  const baseVersion = draft ? draft.baseVersionNumber : (activeQuery.data?.versionNumber ?? null);

  const applyDraft = (updater: (current: FormulaItemRequest[]) => FormulaItemRequest[]): void => {
    setDraft({ items: renumber(updater(draftItems)), baseVersionNumber: baseVersion });
  };

  const saveVersion = (): void => {
    if (draftItems.length === 0) return;
    const body = {
      expectedVersionNumber: baseVersion,
      note: note.trim() || null,
      items: renumber(draftItems),
    };
    saveMutation.mutate(body, {
      onSuccess: (res) => {
        notify.success(t('payroll.formulas.done.saved', { version: res.versionNumber }));
        setDraft(null);
        setNote('');
      },
    });
  };

  return {
    activeQuery,
    saveMutation,
    draftItems,
    isDirty: draft !== null,
    note,
    setNote,
    moveItem: (index: number, delta: -1 | 1) => {
      applyDraft((items) => swapItems(items, index, delta));
    },
    saveVersion,
    upsertItem: (editingCode: string | null, item: FormulaItemRequest) => {
      applyDraft((items) =>
        editingCode ? items.map((it) => (it.code === editingCode ? item : it)) : [...items, item],
      );
    },
    removeItem: (code: string) => {
      applyDraft((items) => items.filter((it) => it.code !== code));
    },
    resetDraft: () => {
      setDraft(null);
    },
  };
}

function FormulaTable({
  loading,
  items,
  canUpdate,
  saveError,
  onMove,
  onEdit,
  onRemove,
  onAdd,
}: {
  loading: boolean;
  items: FormulaItemRequest[];
  canUpdate: boolean;
  saveError: Error | null;
  onMove: (index: number, delta: -1 | 1) => void;
  onEdit: (row: FormulaItemRequest) => void;
  onRemove: (code: string) => void;
  onAdd: () => void;
}): ReactElement {
  const { t } = useTranslation();
  if (loading) return <Skeleton active paragraph={{ rows: 6 }} />;
  const columns = buildFormulaColumns(t, {
    canUpdate,
    totalCount: items.length,
    saveError,
    onMove,
    onEdit,
    onRemove,
  });
  return (
    <Table
      rowKey="code"
      dataSource={items}
      pagination={false}
      scroll={{ x: 'max-content' }}
      locale={{ emptyText: <FormulaEmptyState canUpdate={canUpdate} onAdd={onAdd} /> }}
      columns={columns}
    />
  );
}

function FormulaOverlays({
  companyId,
  modalOpen,
  editing,
  historyOpen,
  canUpdate,
  draft,
  variables,
  onCloseModal,
  onCloseHistory,
}: {
  companyId: string;
  modalOpen: boolean;
  editing: FormulaItemRequest | null;
  historyOpen: boolean;
  canUpdate: boolean;
  draft: ReturnType<typeof useFormulaDraft>;
  variables: ReturnType<typeof usePayrollVariables>['data'];
  onCloseModal: () => void;
  onCloseHistory: () => void;
}): ReactElement {
  return (
    <>
      <FormulaItemModal
        open={modalOpen}
        initial={editing}
        nextOrder={draft.draftItems.length + 1}
        variables={variables ?? []}
        existingCodes={draft.draftItems.map((i) => i.code)}
        onCancel={onCloseModal}
        onSave={(item) => {
          draft.upsertItem(editing?.code ?? null, item);
          onCloseModal();
        }}
      />
      <FormulaHistoryDrawer
        companyId={companyId}
        open={historyOpen}
        canUpdate={canUpdate}
        onClose={onCloseHistory}
        onRestored={draft.resetDraft}
      />
    </>
  );
}

function useFormulaOverlays() {
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<FormulaItemRequest | null>(null);
  const [historyOpen, setHistoryOpen] = useState(false);
  return {
    modalOpen,
    editing,
    historyOpen,
    openAdd: () => {
      setEditing(null);
      setModalOpen(true);
    },
    openEdit: (row: FormulaItemRequest) => {
      setEditing(row);
      setModalOpen(true);
    },
    closeModal: () => {
      setModalOpen(false);
      setEditing(null);
    },
    openHistory: () => {
      setHistoryOpen(true);
    },
    closeHistory: () => {
      setHistoryOpen(false);
    },
  };
}

function FormulaSetsContent({
  companyId,
  canUpdate,
}: {
  companyId: string;
  canUpdate: boolean;
}): ReactElement {
  const navigate = useNavigate();
  const variablesQuery = usePayrollVariables(companyId);
  const draft = useFormulaDraft(companyId);
  const ui = useFormulaOverlays();
  const loadError = isFormulaSetNotFound(draft.activeQuery.error) ? null : draft.activeQuery.error;
  return (
    <div className="min-w-0 max-w-full">
      <FormulaHeader
        versionNumber={draft.activeQuery.data?.versionNumber}
        canUpdate={canUpdate}
        dirty={draft.isDirty}
        hasItems={draft.draftItems.length > 0}
        saving={draft.saveMutation.isPending}
        onHistory={ui.openHistory}
        onDryRun={() => {
          void navigate(paths.payrollDryRun);
        }}
        onAdd={ui.openAdd}
        onSave={() => {
          draft.saveVersion();
        }}
      />
      <PayrollErrorAlert error={loadError ?? draft.saveMutation.error} />
      {draft.isDirty && <FormulaUnsavedBanner note={draft.note} onNoteChange={draft.setNote} />}
      <FormulaTable
        loading={draft.activeQuery.isLoading}
        items={draft.draftItems}
        canUpdate={canUpdate}
        saveError={draft.saveMutation.error}
        onMove={draft.moveItem}
        onEdit={ui.openEdit}
        onRemove={draft.removeItem}
        onAdd={ui.openAdd}
      />
      <FormulaOverlays
        companyId={companyId}
        modalOpen={ui.modalOpen}
        editing={ui.editing}
        historyOpen={ui.historyOpen}
        canUpdate={canUpdate}
        draft={draft}
        variables={variablesQuery.data}
        onCloseModal={ui.closeModal}
        onCloseHistory={ui.closeHistory}
      />
    </div>
  );
}

/** Manages versioned payroll formula items of the working company (US-30, BR-26). */
export function FormulaSetsPage(): ReactElement | null {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const me = useMe();
  if (!companyId) return null;
  if (me.isLoading) return <Skeleton active paragraph={{ rows: 3 }} />;
  if (!can(me.data, companyId, 'PAYROLL:VIEW')) {
    return <Alert type="error" showIcon title={t('payroll.errors.forbidden')} />;
  }
  return (
    <FormulaSetsContent
      key={companyId}
      companyId={companyId}
      canUpdate={can(me.data, companyId, 'PAYROLL:UPDATE')}
    />
  );
}
