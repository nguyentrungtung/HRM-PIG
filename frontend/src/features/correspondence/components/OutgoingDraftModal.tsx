import { Form, Input, Modal, Select, type FormInstance } from 'antd';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useCreateOutgoingDraft,
  useRegisters,
  type CorrespondenceRegisterResponse,
  type OutgoingLetterDetail,
} from '../api/useCorrespondence';
import { AttachmentUploadField } from './AttachmentUploadField';
import { ErrorAlert } from './ErrorAlert';

interface DraftFormValues {
  registerId: string;
  subject: string;
  recipient: string;
  content?: string;
  draftAttachmentId?: string | null;
  draftAttachmentName?: string | null;
}

interface Props {
  open: boolean;
  companyId: string;
  onClose: () => void;
  onCreated?: (letter: OutgoingLetterDetail) => void;
}

function DraftFileField({
  companyId,
  form,
}: {
  companyId: string;
  form: FormInstance<DraftFormValues>;
}): ReactElement {
  const { t } = useTranslation();
  const draftName = Form.useWatch('draftAttachmentName', form);
  return (
    <>
      <Form.Item name="draftAttachmentId" hidden>
        <Input />
      </Form.Item>
      <Form.Item name="draftAttachmentName" hidden>
        <Input />
      </Form.Item>
      <Form.Item label={t('correspondence.outgoing.fields.draftFile')}>
        <AttachmentUploadField
          companyId={companyId}
          kind="DRAFT"
          attachmentName={draftName}
          onUploaded={(id, name) => {
            form.setFieldsValue({ draftAttachmentId: id, draftAttachmentName: name });
          }}
          onClear={() => {
            form.setFieldsValue({ draftAttachmentId: null, draftAttachmentName: null });
          }}
        />
      </Form.Item>
    </>
  );
}

function OutgoingDraftFields({
  companyId,
  form,
  registers,
  loadingRegisters,
}: {
  companyId: string;
  form: FormInstance<DraftFormValues>;
  registers: CorrespondenceRegisterResponse[];
  loadingRegisters: boolean;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="registerId"
        label={t('correspondence.outgoing.fields.register')}
        rules={[{ required: true }]}
      >
        <Select
          loading={loadingRegisters}
          options={registers.map((r) => ({ value: r.id, label: `${r.name} (${String(r.year)})` }))}
        />
      </Form.Item>
      <Form.Item
        name="subject"
        label={t('correspondence.outgoing.fields.subject')}
        rules={[{ required: true, whitespace: true }]}
      >
        <Input maxLength={500} />
      </Form.Item>
      <Form.Item
        name="recipient"
        label={t('correspondence.outgoing.fields.recipient')}
        rules={[{ required: true, whitespace: true }]}
      >
        <Input maxLength={255} />
      </Form.Item>
      <Form.Item name="content" label={t('correspondence.outgoing.fields.content')}>
        <Input.TextArea rows={4} maxLength={4000} />
      </Form.Item>
      <DraftFileField companyId={companyId} form={form} />
    </>
  );
}

async function submitDraft(opts: {
  form: FormInstance<DraftFormValues>;
  create: ReturnType<typeof useCreateOutgoingDraft>;
  notify: ReturnType<typeof useNotify>;
  t: ReturnType<typeof useTranslation>['t'];
  onClose: () => void;
  onCreated?: (letter: OutgoingLetterDetail) => void;
}): Promise<void> {
  const values = await opts.form.validateFields().catch(() => undefined);
  if (!values) return;
  try {
    const created = await opts.create.mutateAsync({
      registerId: values.registerId,
      subject: values.subject.trim(),
      recipient: values.recipient.trim(),
      content: values.content?.trim() ? values.content.trim() : null,
      draftAttachmentId: values.draftAttachmentId ?? null,
    });
    opts.notify.success(opts.t('correspondence.outgoing.done.created'));
    opts.onCreated?.(created);
    opts.onClose();
  } catch {
    // ErrorAlert renders create.error
  }
}

export function OutgoingDraftModal({ open, companyId, onClose, onCreated }: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<DraftFormValues>();
  const registers = useRegisters(open ? companyId : undefined, 'OUTGOING');
  const create = useCreateOutgoingDraft(companyId);
  const submittingRef = useRef(false);
  const activeRegisters = (registers.data ?? []).filter((r) => r.active);

  useEffect(() => {
    if (!open) return;
    create.reset();
    form.setFieldsValue({
      registerId: activeRegisters[0]?.id ?? '',
      subject: '',
      recipient: '',
      content: '',
      draftAttachmentId: null,
      draftAttachmentName: null,
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, registers.data]);

  const handleOk = async (): Promise<void> => {
    if (submittingRef.current) return;
    submittingRef.current = true;
    try {
      await submitDraft({ form, create, notify, t, onClose, onCreated });
    } finally {
      submittingRef.current = false;
    }
  };

  return (
    <Modal
      open={open}
      title={t('correspondence.outgoing.modalTitle')}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={create.isPending}
      onOk={() => void handleOk()}
      onCancel={onClose}
      destroyOnHidden
    >
      <ErrorAlert error={create.error} />
      <Form form={form} layout="vertical">
        <OutgoingDraftFields
          companyId={companyId}
          form={form}
          registers={activeRegisters}
          loadingRegisters={registers.isLoading}
        />
      </Form>
    </Modal>
  );
}
