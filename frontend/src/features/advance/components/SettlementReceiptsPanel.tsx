import { EyeOutlined, UploadOutlined } from '@ant-design/icons';
import { Button, Modal, Typography } from 'antd';
import { useRef, useState, type ChangeEvent, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { advanceErrorKey } from '../api/errors';
import {
  MAX_RECEIPT_BYTES,
  advanceReceiptUrl,
  useUploadAdvanceReceipt,
  type AdvanceReceipt,
} from '../api/useAdvances';

const ACCEPTED_MIME = new Set(['image/jpeg', 'image/png', 'application/pdf']);

function ReceiptUploadButton({
  advanceId,
  onUploaded,
}: {
  advanceId: string;
  onUploaded: (receipt: AdvanceReceipt) => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const upload = useUploadAdvanceReceipt(advanceId);

  const handleFileChange = async (event: ChangeEvent<HTMLInputElement>): Promise<void> => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    if (!ACCEPTED_MIME.has(file.type)) {
      notify.error(t('advance.errors.receiptInvalidType'));
      return;
    }
    if (file.size > MAX_RECEIPT_BYTES) {
      notify.error(t('advance.errors.receiptTooLarge'));
      return;
    }
    try {
      onUploaded(await upload.mutateAsync(file));
    } catch (err) {
      notify.error(t(advanceErrorKey(err as Error)));
    }
  };

  return (
    <>
      <input
        ref={fileInputRef}
        type="file"
        accept=".jpg,.jpeg,.png,.pdf,image/jpeg,image/png,application/pdf"
        className="hidden"
        data-testid="receipt-file-input"
        onChange={(e) => {
          void handleFileChange(e);
        }}
      />
      <Button
        icon={<UploadOutlined />}
        loading={upload.isPending}
        onClick={() => {
          fileInputRef.current?.click();
        }}
      >
        {upload.isPending
          ? t('advance.settlement.uploading')
          : t('advance.settlement.uploadButton')}
      </Button>
    </>
  );
}

function ReceiptPreviewModal({
  advanceId,
  receipt,
  onClose,
}: {
  advanceId: string;
  receipt: AdvanceReceipt | null;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Modal
      open={Boolean(receipt)}
      title={receipt?.originalName ?? t('advance.settlement.previewTitle')}
      footer={null}
      onCancel={onClose}
      width={720}
    >
      {receipt ? (
        receipt.contentType.startsWith('image/') ? (
          <img
            src={advanceReceiptUrl(advanceId, receipt.attachmentId)}
            alt={receipt.originalName}
            className="max-h-96 w-full object-contain"
          />
        ) : (
          <div className="py-6 text-center">
            <a
              href={advanceReceiptUrl(advanceId, receipt.attachmentId)}
              target="_blank"
              rel="noreferrer"
            >
              {t('advance.settlement.openPdf')}: {receipt.originalName}
            </a>
          </div>
        )
      ) : null}
    </Modal>
  );
}

export function SettlementReceiptsPanel({
  advanceId,
  receipts,
  canEdit,
  onUploaded,
}: {
  advanceId: string;
  receipts: readonly AdvanceReceipt[];
  canEdit: boolean;
  onUploaded: (receipt: AdvanceReceipt) => void;
}): ReactElement {
  const { t } = useTranslation();
  const [previewReceipt, setPreviewReceipt] = useState<AdvanceReceipt | null>(null);
  return (
    <div className="mb-6">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <Typography.Text strong>{t('advance.settlement.receiptsTitle')}</Typography.Text>
        {canEdit ? <ReceiptUploadButton advanceId={advanceId} onUploaded={onUploaded} /> : null}
      </div>
      {receipts.length === 0 ? (
        <Typography.Text type="secondary">{t('advance.settlement.noReceipts')}</Typography.Text>
      ) : (
        <div className="flex flex-wrap gap-2">
          {receipts.map((receipt) => (
            <Button
              key={receipt.attachmentId}
              size="small"
              icon={<EyeOutlined />}
              onClick={() => {
                setPreviewReceipt(receipt);
              }}
            >
              {receipt.originalName}
            </Button>
          ))}
        </div>
      )}
      <ReceiptPreviewModal
        advanceId={advanceId}
        receipt={previewReceipt}
        onClose={() => {
          setPreviewReceipt(null);
        }}
      />
    </div>
  );
}
