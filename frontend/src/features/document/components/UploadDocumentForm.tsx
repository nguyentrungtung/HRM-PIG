import { Button, DatePicker, Form, Input, Select, Space } from 'antd';
import type { Dayjs } from 'dayjs';
import { useState, type ChangeEvent, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { ApiError } from '../../../shared/api/client';
import { DATE_FORMAT } from '../../../shared/ui/dates';
import { endNotBefore } from '../../../shared/ui/formRules';
import { MAX_DOCUMENT_BYTES, type DocumentType } from '../api/useDocuments';

export interface UploadFormValues {
  docTypeId: string;
  issuedDate?: Dayjs;
  expiresAt?: Dayjs;
  note?: string;
}

interface UploadDocumentFormProps {
  types: DocumentType[];
  loading: boolean;
  onSubmit: (values: UploadFormValues, file: File) => Promise<void>;
  onClientError: (err: Error | null) => void;
  onCancel: () => void;
}

function UploadMetaFields({ types }: { types: DocumentType[] }): ReactElement {
  const { t } = useTranslation();
  const typeId = Form.useWatch<string | undefined>('docTypeId');
  const needsExpiry = types.find((dt) => dt.id === typeId)?.requiresExpiry ?? false;
  return (
    <>
      <div className="grid gap-3 md:grid-cols-3">
        <Form.Item
          name="docTypeId"
          label={t('document.upload.docType')}
          rules={[{ required: true }]}
        >
          <Select options={types.map((dt) => ({ label: dt.name, value: dt.id }))} />
        </Form.Item>
        <Form.Item name="issuedDate" label={t('document.upload.issuedDate')}>
          <DatePicker className="w-full" format={DATE_FORMAT} />
        </Form.Item>
        <Form.Item
          name="expiresAt"
          label={t('document.upload.expiresAt')}
          tooltip={t('document.upload.expiresHint')}
          dependencies={['issuedDate', 'docTypeId']}
          rules={[{ required: needsExpiry }, endNotBefore('issuedDate', t)]}
        >
          <DatePicker className="w-full" format={DATE_FORMAT} />
        </Form.Item>
      </div>
      <Form.Item name="note" label={t('document.upload.note')} rules={[{ max: 1000 }]}>
        <Input maxLength={1000} />
      </Form.Item>
    </>
  );
}

export function UploadDocumentForm(props: UploadDocumentFormProps): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<UploadFormValues>();
  const [pickedFile, setPickedFile] = useState<File | null>(null);

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>): void => {
    const file = event.target.files?.[0] ?? null;
    setPickedFile(file);
    props.onClientError(
      file && file.size > MAX_DOCUMENT_BYTES
        ? new ApiError(400, 'DOC_FILE_TOO_LARGE', { detail: 'File exceeds 20 MB limit' })
        : null,
    );
  };

  const handleFinish = (values: UploadFormValues): void => {
    if (!pickedFile) {
      props.onClientError(new ApiError(400, 'DOC_EMPTY_FILE'));
      return;
    }
    if (pickedFile.size > MAX_DOCUMENT_BYTES) {
      props.onClientError(new ApiError(400, 'DOC_FILE_TOO_LARGE'));
      return;
    }
    props.onClientError(null);
    void props
      .onSubmit(values, pickedFile)
      .then(() => {
        form.resetFields();
        setPickedFile(null);
      })
      .catch(() => undefined);
  };

  return (
    <Form
      form={form}
      layout="vertical"
      className="mb-4 rounded border border-border p-4"
      onFinish={handleFinish}
    >
      <p className="mb-2 text-sm text-text-muted">{t('document.upload.dropHint')}</p>
      <div className="mb-3">
        <input
          aria-label={t('document.upload.selectFile')}
          type="file"
          accept=".pdf,.jpg,.jpeg,.png,.doc,.docx,.xls,.xlsx"
          onChange={handleFileChange}
        />
      </div>
      <UploadMetaFields types={props.types} />
      <Space>
        <Button type="primary" htmlType="submit" loading={props.loading}>
          {t('document.upload.submit')}
        </Button>
        <Button onClick={props.onCancel}>{t('document.upload.cancel')}</Button>
      </Space>
    </Form>
  );
}
