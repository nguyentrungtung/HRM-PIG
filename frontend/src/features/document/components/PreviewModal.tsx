import { Modal } from 'antd';
import type { ReactElement } from 'react';
import type { DownloadUrl } from '../api/useDocuments';

interface PreviewModalProps {
  target: DownloadUrl | null;
  onClose: () => void;
}

export function PreviewModal({ target, onClose }: PreviewModalProps): ReactElement {
  const isImage = target?.contentType.startsWith('image/') ?? false;
  return (
    <Modal
      open={Boolean(target)}
      title={target?.filename ?? ''}
      footer={null}
      width={840}
      onCancel={onClose}
      destroyOnHidden
    >
      {target &&
        (isImage ? (
          <img
            src={target.url}
            alt={target.filename}
            className="max-h-[70vh] w-full object-contain"
          />
        ) : (
          <iframe title={target.filename} src={target.url} className="h-[70vh] w-full border-0" />
        ))}
    </Modal>
  );
}
