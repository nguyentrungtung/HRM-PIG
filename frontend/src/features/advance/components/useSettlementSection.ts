import dayjs from 'dayjs';
import { useState, type Dispatch, type SetStateAction } from 'react';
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
import type { EditableSettlementLine } from './SettlementLinesTable';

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

export interface SettlementSectionState {
  canEdit: boolean;
  lines: EditableSettlementLine[];
  setLines: Dispatch<SetStateAction<EditableSettlementLine[]>>;
  receipts: AdvanceReceipt[];
  addReceipt: (saved: AdvanceReceipt) => void;
  returnOpen: boolean;
  setReturnOpen: Dispatch<SetStateAction<boolean>>;
  confirmOpen: boolean;
  setConfirmOpen: Dispatch<SetStateAction<boolean>>;
  assetTargetLine: SettlementLine | null;
  setAssetTargetLine: Dispatch<SetStateAction<SettlementLine | null>>;
  actions: ReturnType<typeof useSettlementActions>;
  totalActual: number;
}

export function useSettlementSectionState(
  advance: AdvanceDetail,
  isRequester: boolean,
): SettlementSectionState {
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
