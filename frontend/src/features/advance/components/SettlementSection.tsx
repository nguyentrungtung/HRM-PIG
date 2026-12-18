import { Card } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { AdvanceDetail } from '../api/useAdvances';
import { ErrorAlert } from './ErrorAlert';
import { SettlementLinesTable } from './SettlementLinesTable';
import { SettlementReceiptsPanel } from './SettlementReceiptsPanel';
import {
  SettlementDialogs,
  SettlementFooterBar,
  SettlementReturnBanner,
} from './SettlementReviewControls';
import { useSettlementSectionState } from './useSettlementSection';

export interface SettlementSectionProps {
  advance: AdvanceDetail;
  isRequester: boolean;
  canReviewSettlement: boolean;
  canCreateAsset: boolean;
}

export function SettlementSection({
  advance,
  isRequester,
  canReviewSettlement,
  canCreateAsset,
}: SettlementSectionProps): ReactElement {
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
