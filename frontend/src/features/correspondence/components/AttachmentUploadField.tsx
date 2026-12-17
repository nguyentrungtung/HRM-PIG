import { DeleteOutlined, UploadOutlined } from '@ant-design/icons';
import { Button, Upload } from 'antd';
import type { RcFile } from 'antd/es/upload';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { correspondenceErrorKey } from '../api/errors';
import {
  MAX_CORRESPONDENCE_FILE_BYTES,
  useUploadCorrespondenceAttachment,
  type CorrespondenceAttachmentKind,
} from '../api/useCorrespondence';

interface Props {
  companyId: string;
  kind: CorrespondenceAttachmentKind;
  attachmentName: string | null | undefined;
  onUploaded: (attachmentId: string, filename: string) => void;
  onClear?: () => void;
  disabled?: boolean;
}

function AttachmentLabel({
  attachmentName,
  disabled,
  onClear,
}: {
  attachmentName: string | null | undefined;
  disabled: boolean;
  onClear?: () => void;
}): ReactElement {
  const { t } = useTranslation();
  if (!attachmentName) {
    return <span className="text-sm text-text-muted">{t('correspondence.attachments.none')}</span>;
  }
  return (
    <span className="inline-flex items-center gap-1 text-sm text-text">
      <span>{attachmentName}</span>
      {onClear && !disabled ? (
        <Button
          type="text"
          size="small"
          icon={<DeleteOutlined />}
          aria-label={t('common.delete')}
          onClick={onClear}
        />
      ) : null}
    </span>
  );
}

export function AttachmentUploadField({
  companyId,
  kind,
  attachmentName,
  onUploaded,
  onClear,
  disabled = false,
}: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const upload = useUploadCorrespondenceAttachment(companyId);
  const accept = kind === 'SCAN' ? '.pdf,.jpg,.jpeg,.png' : '.pdf,.jpg,.jpeg,.png,.doc,.docx';

  const handleBeforeUpload = (file: RcFile): boolean | string => {
    if (file.size > MAX_CORRESPONDENCE_FILE_BYTES) {
      notify.error(t('correspondence.attachments.tooLarge'));
      return Upload.LIST_IGNORE;
    }
    void upload
      .mutateAsync({ file, kind })
      .then((saved) => {
        onUploaded(saved.id, saved.originalName);
        notify.success(t('correspondence.attachments.uploaded', { name: saved.originalName }));
      })
      .catch((err: unknown) => {
        notify.error(
          err instanceof Error ? t(correspondenceErrorKey(err)) : t('correspondence.errors.failed'),
        );
      });
    return false;
  };

  return (
    <div className="flex flex-wrap items-center gap-2">
      <Upload
        accept={accept}
        showUploadList={false}
        disabled={disabled || upload.isPending}
        beforeUpload={handleBeforeUpload}
      >
        <Button icon={<UploadOutlined />} loading={upload.isPending} disabled={disabled}>
          {t('correspondence.attachments.upload')}
        </Button>
      </Upload>
      <AttachmentLabel attachmentName={attachmentName} disabled={disabled} onClear={onClear} />
    </div>
  );
}
