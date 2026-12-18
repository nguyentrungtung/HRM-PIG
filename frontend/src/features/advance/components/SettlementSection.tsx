import { Alert, Button, Card, Input, Modal, Space, Typography } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { AdvanceDetail } from '../api/useAdvances';
import { CreateAssetFromLineModal } from './CreateAssetFromLineModal';
import { ErrorAlert } from './ErrorAlert';
import { SettlementLinesTable } from './SettlementLinesTable';
import { SettlementReceiptsPanel } from './SettlementReceiptsPanel';
import { formatVnd } from './format';
import { useSettlementSectionState, type SettlementSectionState } from './useSettlementSection';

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
      cancelText={t('common.cancel')}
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
      cancelText={t('common.cancel')}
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

function SettlementDialogs({
  advance,
  s,
}: {
  advance: AdvanceDetail;
  s: SettlementSectionState;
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
