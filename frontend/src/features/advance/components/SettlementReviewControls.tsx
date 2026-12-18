import { Alert, Button, Input, Modal, Space, Typography } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { AdvanceDetail } from '../api/useAdvances';
import { CreateAssetFromLineModal } from './CreateAssetFromLineModal';
import { formatVnd } from './format';
import type { SettlementSectionState } from './useSettlementSection';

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

function SettlementNoteModal({
  open,
  pending,
  title,
  okText,
  placeholder,
  onClose,
  onSubmit,
}: {
  open: boolean;
  pending: boolean;
  title: string;
  okText: string;
  placeholder: string;
  onClose: () => void;
  onSubmit: (text: string) => Promise<void>;
}): ReactElement {
  const { t } = useTranslation();
  const [text, setText] = useState('');
  return (
    <Modal
      open={open}
      title={title}
      okText={okText}
      cancelText={t('common.cancel')}
      confirmLoading={pending}
      onCancel={onClose}
      onOk={() => {
        void onSubmit(text)
          .then(() => {
            setText('');
          })
          .catch(() => undefined);
      }}
    >
      <Input.TextArea
        rows={3}
        placeholder={placeholder}
        value={text}
        onChange={(e) => {
          setText(e.target.value);
        }}
      />
    </Modal>
  );
}

export function SettlementReturnBanner({
  advance,
}: {
  advance: AdvanceDetail;
}): ReactElement | null {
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

export interface SettlementFooterBarProps {
  totalActual: number;
  disbursedAmount: number;
  canEdit: boolean;
  canReview: boolean;
  submitPending: boolean;
  onSubmit: () => void;
  onOpenReturn: () => void;
  onOpenConfirm: () => void;
}

export function SettlementFooterBar({
  totalActual,
  disbursedAmount,
  canEdit,
  canReview,
  submitPending,
  onSubmit,
  onOpenReturn,
  onOpenConfirm,
}: SettlementFooterBarProps): ReactElement {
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

export function SettlementDialogs({
  advance,
  s,
}: {
  advance: AdvanceDetail;
  s: SettlementSectionState;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <SettlementNoteModal
        open={s.returnOpen}
        pending={s.actions.returnSettlement.isPending}
        title={t('advance.settlement.returnTitle')}
        okText={t('advance.settlement.returnSubmit')}
        placeholder={t('advance.settlement.returnReason')}
        onClose={() => {
          s.setReturnOpen(false);
        }}
        onSubmit={s.actions.returnAdvance}
      />
      <SettlementNoteModal
        open={s.confirmOpen}
        pending={s.actions.confirmSettlement.isPending}
        title={t('advance.settlement.confirmTitle')}
        okText={t('advance.settlement.confirmButton')}
        placeholder={t('advance.settlement.confirmNote')}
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
