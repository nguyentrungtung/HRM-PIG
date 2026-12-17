import { Form, Input, Modal } from 'antd';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { usePublishOutgoing, type OutgoingLetterDetail } from '../api/useCorrespondence';
import { AttachmentUploadField } from './AttachmentUploadField';
import { ErrorAlert } from './ErrorAlert';

interface PublishFormValues {
  scanAttachmentId: string;
  scanAttachmentName?: string | null;
}

interface Props {
  open: boolean;
  letter: OutgoingLetterDetail;
  onClose: () => void;
}

function PublishFormBody({
  letter,
  form,
}: {
  letter: OutgoingLetterDetail;
  form: ReturnType<typeof Form.useForm<PublishFormValues>>[0];
}): ReactElement {
  const { t } = useTranslation();
  const scanName = Form.useWatch('scanAttachmentName', form);
  return (
    <Form form={form} layout="vertical">
      <Form.Item
        name="scanAttachmentId"
        rules={[{ required: true, message: t('correspondence.errors.scanRequired') }]}
        noStyle
      >
        <Input type="hidden" />
      </Form.Item>
      <Form.Item name="scanAttachmentName" hidden>
        <Input />
      </Form.Item>
      <Form.Item label={t('correspondence.outgoing.fields.scanFile')} required>
        <AttachmentUploadField
          companyId={letter.companyId}
          kind="SCAN"
          attachmentName={scanName}
          onUploaded={(id, name) => {
            form.setFieldsValue({ scanAttachmentId: id, scanAttachmentName: name });
          }}
          onClear={() => {
            form.setFieldsValue({ scanAttachmentId: '', scanAttachmentName: null });
          }}
        />
      </Form.Item>
    </Form>
  );
}

export function PublishOutgoingModal({ open, letter, onClose }: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<PublishFormValues>();
  const publish = usePublishOutgoing(letter.id);
  const submittingRef = useRef(false);

  useEffect(() => {
    if (!open) return;
    publish.reset();
    form.setFieldsValue({
      scanAttachmentId: letter.scanAttachmentId ?? '',
      scanAttachmentName: letter.scanAttachmentName ?? null,
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, letter.id, letter.scanAttachmentId, letter.scanAttachmentName]);

  const handleOk = async (): Promise<void> => {
    if (submittingRef.current) return;
    const values = await form.validateFields().catch(() => undefined);
    if (!values?.scanAttachmentId) return;
    submittingRef.current = true;
    try {
      const published = await publish.mutateAsync({
        scanAttachmentId: values.scanAttachmentId,
        version: letter.version,
      });
      notify.success(
        t('correspondence.outgoing.done.published', {
          number: published.formattedNumber ?? '',
        }),
      );
      onClose();
    } catch {
      // ErrorAlert renders publish.error
    } finally {
      submittingRef.current = false;
    }
  };

  return (
    <Modal
      open={open}
      title={t('correspondence.outgoing.publishModalTitle')}
      okText={t('correspondence.outgoing.actions.publish')}
      cancelText={t('common.cancel')}
      confirmLoading={publish.isPending}
      onOk={() => void handleOk()}
      onCancel={onClose}
      destroyOnHidden
    >
      <ErrorAlert error={publish.error} />
      <PublishFormBody letter={letter} form={form} />
    </Modal>
  );
}
