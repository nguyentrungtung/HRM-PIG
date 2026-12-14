import { Alert, Button, Card, Input, Modal, Space, Typography } from 'antd';
import dayjs from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { advanceErrorKey } from '../api/errors';
import {
  useConfirmSettlement,
  useReturnSettlement,
  useSubmitSettlement,
  type AdvanceDetail,
  type AdvanceReceipt,
  type SettlementLine,
} from '../api/useAdvances';
import { CreateAssetFromLineModal } from './CreateAssetFromLineModal';
import { ErrorAlert } from './ErrorAlert';
import { SettlementLinesTable, type EditableSettlementLine } from './SettlementLinesTable';
import { SettlementReceiptsPanel } from './SettlementReceiptsPanel';
import { formatVnd } from './format';

function toEditableLines(lines: readonly SettlementLine[]): EditableSettlementLine[] {
  if (lines.length === 0) {
    return [
      {
        key: 'line-0',
        description: '',
        purchaseDate: dayjs().format('YYYY-MM-DD'),
        amount: 0,
        receiptAttachmentId: '',
        noReceiptReason: '',
      },
    ];
  }
  return lines.map((line, idx) => ({
    key: line.id || `line-${String(idx)}`,
    description: line.description,
    purchaseDate: line.purchaseDate,
    amount: line.amount,
    receiptAttachmentId: line.receiptAttachmentId ?? '',
    noReceiptReason: line.noReceiptReason ?? '',
  }));
}

function initialReceipts(lines: readonly SettlementLine[]): AdvanceReceipt[] {
  const seen = new Map<string, AdvanceReceipt>();
  for (const line of lines) {
    if (line.receiptAttachmentId && !seen.has(line.receiptAttachmentId)) {
      seen.set(line.receiptAttachmentId, {
        attachmentId: line.receiptAttachmentId,
        originalName: line.receiptName ?? line.receiptAttachmentId,
        contentType: 'application/pdf',
        sizeBytes: 0,
      });
    }
  }
  return [...seen.values()];
}

function BalanceSummary({
  totalActual,
  disbursedAmount,
}: {
  totalActual: number;
  disbursedAmount: number;
}): ReactElement {
  const { t } = useTranslation();
  const diff = totalActual - disbursedAmount;
  const diffLabel =
    diff === 0
      ? t('advance.detail.evenBalance')
      : diff < 0
        ? t('advance.detail.refundDue', { amount: formatVnd(Math.abs(diff)) })
        : t('advance.detail.topUpDue', { amount: formatVnd(diff) });
  return (
    <div className="flex flex-wrap gap-6">
      <div>
        <Typography.Text type="secondary">{t('advance.settlement.totalActual')}: </Typography.Text>
        <Typography.Text strong>{formatVnd(totalActual)}</Typography.Text>
      </div>
      <div>
        <Typography.Text type="secondary">{t('advance.settlement.disbursed')}: </Typography.Text>
        <Typography.Text strong>{formatVnd(disbursedAmount)}</Typography.Text>
      </div>
      <div>
        <Typography.Text type="secondary">{t('advance.detail.differenceLabel')}: </Typography.Text>
        <Typography.Text strong>{diffLabel}</Typography.Text>
      </div>
    </div>
  );
}

function ReturnModal({
  open,
  pending,
  onClose,
  onSubmit,
}: {
  open: boolean;
  pending: boolean;
  onClose: () => void;
  onSubmit: (reason: string) => Promise<void>;
}): ReactElement {
  const { t } = useTranslation();
  const [reason, setReason] = useState('');
  return (
    <Modal
      open={open}
      title={t('advance.settlement.returnTitle')}
      okText={t('advance.settlement.returnSubmit')}
      cancelText={t('common.actions.cancel')}
      confirmLoading={pending}
      onCancel={onClose}
      onOk={() => {
        void onSubmit(reason).then(() => {
          setReason('');
        });
      }}
    >
      <Input.TextArea
        rows={3}
        placeholder={t('advance.settlement.returnReason')}
        value={reason}
        onChange={(e) => {
          setReason(e.target.value);
        }}
      />
    </Modal>
  );
}

function ConfirmModal({
  open,
  pending,
  onClose,
  onSubmit,
}: {
  open: boolean;
  pending: boolean;
  onClose: () => void;
  onSubmit: (note: string) => Promise<void>;
}): ReactElement {
  const { t } = useTranslation();
  const [note, setNote] = useState('');
  return (
    <Modal
      open={open}
      title={t('advance.settlement.confirmTitle')}
      okText={t('advance.settlement.confirmButton')}
      cancelText={t('common.actions.cancel')}
      confirmLoading={pending}
      onCancel={onClose}
      onOk={() => {
        void onSubmit(note).then(() => {
          setNote('');
        });
      }}
    >
      <Input.TextArea
        rows={3}
        placeholder={t('advance.settlement.confirmNote')}
        value={note}
        onChange={(e) => {
          setNote(e.target.value);
        }}
      />
    </Modal>
  );
}

function SettlementFooterBar({
  totalActual,
  disbursedAmount,
  canEdit,
  canReview,
  submitPending,
  onSubmit,
  onOpenReturn,
  onOpenConfirm,
}: {
  totalActual: number;
  disbursedAmount: number;
  canEdit: boolean;
  canReview: boolean;
  submitPending: boolean;
  onSubmit: () => void;
  onOpenReturn: () => void;
  onOpenConfirm: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="flex flex-wrap items-center justify-between gap-4 border-t border-slate-200 pt-4 dark:border-slate-700">
      <BalanceSummary totalActual={totalActual} disbursedAmount={disbursedAmount} />
      <Space>
        {canEdit ? (
          <Button type="primary" loading={submitPending} onClick={onSubmit}>
            {t('advance.settlement.submit')}
          </Button>
        ) : null}
        {canReview ? (
          <>
            <Button onClick={onOpenReturn}>{t('advance.settlement.returnButton')}</Button>
            <Button type="primary" onClick={onOpenConfirm}>
              {t('advance.settlement.confirmButton')}
            </Button>
          </>
        ) : null}
      </Space>
    </div>
  );
}

function useSettlementActions(
  advance: AdvanceDetail,
  onCloseReturn: () => void,
  onCloseConfirm: () => void,
) {
  const { t } = useTranslation();
  const notify = useNotify();
  const submitSettlement = useSubmitSettlement(advance.id);
  const returnSettlement = useReturnSettlement(advance.id);
  const confirmSettlement = useConfirmSettlement(advance.id);

  const submitLines = async (lines: readonly EditableSettlementLine[]): Promise<void> => {
    const trimmed = lines.map((line) => ({
      description: line.description.trim(),
      purchaseDate: line.purchaseDate || dayjs().format('YYYY-MM-DD'),
      amount: Math.max(1, Math.round(line.amount || 0)),
      receiptAttachmentId: line.receiptAttachmentId || undefined,
      noReceiptReason: line.noReceiptReason.trim() || undefined,
    }));
    if (trimmed.some((line) => !line.description || !line.receiptAttachmentId)) {
      notify.error(t('advance.errors.receiptRequired'));
      return;
    }
    try {
      await submitSettlement.mutateAsync({ version: advance.version, lines: trimmed });
      notify.success(t('advance.settlement.submitted'));
    } catch (err) {
      notify.error(t(advanceErrorKey(err as Error)));
    }
  };

  const returnAdvance = async (reason: string): Promise<void> => {
    if (!reason.trim()) {
      notify.error(t('access.required'));
      return;
    }
    await returnSettlement.mutateAsync({ version: advance.version, reason: reason.trim() });
    notify.success(t('advance.settlement.returned'));
    onCloseReturn();
  };

  const confirmAdvance = async (note: string): Promise<void> => {
    await confirmSettlement.mutateAsync({
      version: advance.version,
      note: note.trim() || undefined,
    });
    notify.success(t('advance.settlement.confirmed'));
    onCloseConfirm();
  };

  return {
    submitSettlement,
    returnSettlement,
    confirmSettlement,
    submitLines,
    returnAdvance,
    confirmAdvance,
  };
}

function SettlementReturnBanner({ advance }: { advance: AdvanceDetail }): ReactElement | null {
  const { t } = useTranslation();
  if (advance.status !== 'DISBURSED' || !advance.returnReason) return null;
  return (
    <Alert
      type="warning"
      showIcon
      className="mb-4"
      title={t('advance.settlement.returnReasonBanner', { reason: advance.returnReason })}
    />
  );
}

function useSettlementSectionState(advance: AdvanceDetail, isRequester: boolean) {
  const canEdit = isRequester && advance.status === 'DISBURSED';
  const [lines, setLines] = useState<EditableSettlementLine[]>(() =>
    toEditableLines(advance.lines),
  );
  const [receipts, setReceipts] = useState<AdvanceReceipt[]>(() => initialReceipts(advance.lines));
  const [returnOpen, setReturnOpen] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [assetTargetLine, setAssetTargetLine] = useState<SettlementLine | null>(null);
  const actions = useSettlementActions(
    advance,
    () => {
      setReturnOpen(false);
    },
    () => {
      setConfirmOpen(false);
    },
  );
  const totalActual = canEdit
    ? lines.reduce((sum, l) => sum + (l.amount || 0), 0)
    : (advance.totalSpent ?? 0);
  const addReceipt = (saved: AdvanceReceipt): void => {
    setReceipts((prev) =>
      prev.some((r) => r.attachmentId === saved.attachmentId) ? prev : [...prev, saved],
    );
  };
  return {
    canEdit,
    lines,
    setLines,
    receipts,
    addReceipt,
    returnOpen,
    setReturnOpen,
    confirmOpen,
    setConfirmOpen,
    assetTargetLine,
    setAssetTargetLine,
    actions,
    totalActual,
  };
}

function SettlementDialogs({
  advance,
  s,
}: {
  advance: AdvanceDetail;
  s: ReturnType<typeof useSettlementSectionState>;
}): ReactElement {
  return (
    <>
      <ReturnModal
        open={s.returnOpen}
        pending={s.actions.returnSettlement.isPending}
        onClose={() => {
          s.setReturnOpen(false);
        }}
        onSubmit={s.actions.returnAdvance}
      />
      <ConfirmModal
        open={s.confirmOpen}
        pending={s.actions.confirmSettlement.isPending}
        onClose={() => {
          s.setConfirmOpen(false);
        }}
        onSubmit={s.actions.confirmAdvance}
      />
      <CreateAssetFromLineModal
        advance={advance}
        line={s.assetTargetLine}
        open={Boolean(s.assetTargetLine)}
        onClose={() => {
          s.setAssetTargetLine(null);
        }}
      />
    </>
  );
}

export function SettlementSection({
  advance,
  isRequester,
  canReviewSettlement,
  canCreateAsset,
}: {
  advance: AdvanceDetail;
  isRequester: boolean;
  canReviewSettlement: boolean;
  canCreateAsset: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const s = useSettlementSectionState(advance, isRequester);
  return (
    <Card title={t('advance.settlement.title')} className="mt-4">
      <ErrorAlert
        error={
          s.actions.submitSettlement.error ??
          s.actions.returnSettlement.error ??
          s.actions.confirmSettlement.error
        }
      />
      <SettlementReturnBanner advance={advance} />
      <SettlementReceiptsPanel
        advanceId={advance.id}
        receipts={s.receipts}
        canEdit={s.canEdit}
        onUploaded={s.addReceipt}
      />
      <SettlementLinesTable
        canEdit={s.canEdit}
        editableLines={s.lines}
        readOnlyLines={advance.lines}
        receipts={s.receipts}
        canCreateAsset={canCreateAsset}
        settled={advance.status === 'SETTLED'}
        onLinesChange={s.setLines}
        onCreateAsset={s.setAssetTargetLine}
      />
      <SettlementFooterBar
        totalActual={s.totalActual}
        disbursedAmount={advance.disbursedAmount ?? 0}
        canEdit={s.canEdit}
        canReview={canReviewSettlement && advance.status === 'PENDING_CONFIRMATION'}
        submitPending={s.actions.submitSettlement.isPending}
        onSubmit={() => {
          void s.actions.submitLines(s.lines);
        }}
        onOpenReturn={() => {
          s.setReturnOpen(true);
        }}
        onOpenConfirm={() => {
          s.setConfirmOpen(true);
        }}
      />
      <SettlementDialogs advance={advance} s={s} />
    </Card>
  );
}
