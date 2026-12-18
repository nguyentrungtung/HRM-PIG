import { CloseOutlined, SaveOutlined, SendOutlined } from '@ant-design/icons';
import { Button, Card, Form, Input, type FormInstance } from 'antd';
import { useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useSubmitOutgoing,
  useUpdateOutgoingDraft,
  type OutgoingLetterDetail,
} from '../api/useCorrespondence';
import { AttachmentUploadField } from './AttachmentUploadField';
import { ErrorAlert } from './ErrorAlert';

interface DraftEditValues {
  subject: string;
  recipient: string;
  content: string;
  draftAttachmentId: string | null;
  draftAttachmentName: string | null;
}

function DraftEditorFields({
  letter,
  form,
}: {
  letter: OutgoingLetterDetail;
  form: FormInstance<DraftEditValues>;
}): ReactElement {
  const { t } = useTranslation();
  const draftName = Form.useWatch('draftAttachmentName', form);
  return (
    <>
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
      <Form.Item name="draftAttachmentId" hidden>
        <Input />
      </Form.Item>
      <Form.Item name="draftAttachmentName" hidden>
        <Input />
      </Form.Item>
      <Form.Item label={t('correspondence.outgoing.fields.draftFile')}>
        <AttachmentUploadField
          companyId={letter.companyId}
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

function useDraftEditorActions(letter: OutgoingLetterDetail, form: FormInstance<DraftEditValues>) {
  const { t } = useTranslation();
  const notify = useNotify();
  const update = useUpdateOutgoingDraft(letter.id);
  const submit = useSubmitOutgoing(letter.id);
  const lockRef = useRef(false);

  const handleSave = async (): Promise<void> => {
    if (lockRef.current) return;
    const values = await form.validateFields().catch(() => undefined);
    if (!values) return;
    lockRef.current = true;
    try {
      await update.mutateAsync({
        subject: values.subject.trim(),
        recipient: values.recipient.trim(),
        content: values.content.trim() || null,
        draftAttachmentId: values.draftAttachmentId,
        version: letter.version,
      });
      notify.success(t('correspondence.outgoing.done.updated'));
    } catch {
      // ErrorAlert renders update.error
    } finally {
      lockRef.current = false;
    }
  };

  const handleSubmit = async (): Promise<void> => {
    if (lockRef.current) return;
    lockRef.current = true;
    try {
      await submit.mutateAsync({ version: letter.version });
      notify.success(t('correspondence.outgoing.done.submitted'));
    } catch {
      // ErrorAlert renders submit.error
    } finally {
      lockRef.current = false;
    }
  };

  return {
    error: update.error ?? submit.error,
    saving: update.isPending,
    submitting: submit.isPending,
    handleSave,
    handleSubmit,
  };
}

export interface OutgoingDraftEditorCardProps {
  letter: OutgoingLetterDetail;
  onCancelDraft: () => void;
  cancelPending: boolean;
}

export function OutgoingDraftEditorCard({
  letter,
  onCancelDraft,
  cancelPending,
}: OutgoingDraftEditorCardProps): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<DraftEditValues>();
  const actions = useDraftEditorActions(letter, form);

  return (
    <Card title={t('correspondence.outgoing.editTitle')}>
      <ErrorAlert error={actions.error} />
      <Form
        key={`${letter.id}:${String(letter.version)}`}
        form={form}
        layout="vertical"
        initialValues={{
          subject: letter.subject,
          recipient: letter.recipient,
          content: letter.content ?? '',
          draftAttachmentId: letter.draftAttachmentId ?? null,
          draftAttachmentName: letter.draftAttachmentName ?? null,
        }}
      >
        <DraftEditorFields letter={letter} form={form} />
        <div className="flex flex-wrap gap-2">
          <Button
            icon={<SaveOutlined />}
            loading={actions.saving}
            onClick={() => void actions.handleSave()}
          >
            {t('correspondence.outgoing.actions.saveDraft')}
          </Button>
          <Button
            type="primary"
            icon={<SendOutlined />}
            loading={actions.submitting}
            onClick={() => void actions.handleSubmit()}
          >
            {t('correspondence.outgoing.actions.submit')}
          </Button>
          <Button danger icon={<CloseOutlined />} loading={cancelPending} onClick={onCancelDraft}>
            {t('correspondence.outgoing.actions.cancelDraft')}
          </Button>
        </div>
      </Form>
    </Card>
  );
}
