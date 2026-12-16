import { DatePicker, Form, Input, Modal, Select } from 'antd';
import type { FormInstance } from 'antd';
import type { Dayjs } from 'dayjs';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT, fromIsoDate, toIsoDate } from '../../../shared/ui/dates';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useRegisterIncoming,
  useRegisters,
  useUpdateIncoming,
  type CorrespondenceRegisterResponse,
  type IncomingLetterDetail,
} from '../api/useCorrespondence';
import { AttachmentUploadField } from './AttachmentUploadField';
import { ErrorAlert } from './ErrorAlert';

interface IncomingFormValues {
  registerId: string;
  originalNumber: string;
  documentDate: Dayjs;
  receivedDate: Dayjs;
  sender: string;
  subject: string;
  content?: string;
  scanAttachmentId?: string | null;
  scanAttachmentName?: string | null;
}

interface Props {
  open: boolean;
  companyId: string;
  editing?: IncomingLetterDetail | null;
  onClose: () => void;
  onRegistered?: (letter: IncomingLetterDetail) => void;
}

function initialIncomingValues(
  editing: IncomingLetterDetail | null,
  activeRegisters: CorrespondenceRegisterResponse[],
): Partial<IncomingFormValues> {
  if (editing) {
    return {
      registerId: editing.registerId,
      originalNumber: editing.originalNumber,
      documentDate: fromIsoDate(editing.documentDate),
      receivedDate: fromIsoDate(editing.receivedDate),
      sender: editing.sender,
      subject: editing.subject,
      content: editing.content ?? '',
      scanAttachmentId: editing.scanAttachmentId ?? null,
      scanAttachmentName: editing.scanAttachmentName ?? null,
    };
  }
  const def = activeRegisters.find((r) => r.isDefault) ?? activeRegisters[0];
  return {
    registerId: def?.id,
    originalNumber: '',
    sender: '',
    subject: '',
    content: '',
    scanAttachmentId: null,
    scanAttachmentName: null,
  };
}

function IncomingDatesRow(): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
      <Form.Item
        name="documentDate"
        label={t('correspondence.incoming.fields.documentDate')}
        rules={[{ required: true }]}
      >
        <DatePicker className="w-full" format={DATE_FORMAT} />
      </Form.Item>
      <Form.Item
        name="receivedDate"
        label={t('correspondence.incoming.fields.receivedDate')}
        rules={[{ required: true }]}
      >
        <DatePicker className="w-full" format={DATE_FORMAT} />
      </Form.Item>
    </div>
  );
}

function IncomingScanField({
  companyId,
  form,
}: {
  companyId: string;
  form: FormInstance<IncomingFormValues>;
}): ReactElement {
  const { t } = useTranslation();
  const scanName = Form.useWatch('scanAttachmentName', form);
  return (
    <>
      <Form.Item name="scanAttachmentId" hidden>
        <Input />
      </Form.Item>
      <Form.Item name="scanAttachmentName" hidden>
        <Input />
      </Form.Item>
      <Form.Item label={t('correspondence.incoming.fields.scan')}>
        <AttachmentUploadField
          companyId={companyId}
          kind="SCAN"
          attachmentName={scanName}
          onUploaded={(id, name) => {
            form.setFieldsValue({ scanAttachmentId: id, scanAttachmentName: name });
          }}
          onClear={() => {
            form.setFieldsValue({ scanAttachmentId: null, scanAttachmentName: null });
          }}
        />
      </Form.Item>
    </>
  );
}

function IncomingFields({
  companyId,
  form,
  isEditing,
  registers,
  loadingRegisters,
}: {
  companyId: string;
  form: FormInstance<IncomingFormValues>;
  isEditing: boolean;
  registers: CorrespondenceRegisterResponse[];
  loadingRegisters: boolean;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      {!isEditing ? (
        <Form.Item
          name="registerId"
          label={t('correspondence.incoming.fields.register')}
          rules={[{ required: true }]}
        >
          <Select
            loading={loadingRegisters}
            options={registers.map((r) => ({
              value: r.id,
              label: `${r.name} (${String(r.year)})`,
            }))}
          />
        </Form.Item>
      ) : null}
      <Form.Item
        name="originalNumber"
        label={t('correspondence.incoming.fields.originalNumber')}
        rules={[{ required: true, whitespace: true }]}
      >
        <Input maxLength={100} />
      </Form.Item>
      <IncomingDatesRow />
      <Form.Item
        name="sender"
        label={t('correspondence.incoming.fields.sender')}
        rules={[{ required: true, whitespace: true }]}
      >
        <Input maxLength={255} />
      </Form.Item>
      <Form.Item
        name="subject"
        label={t('correspondence.incoming.fields.subject')}
        rules={[{ required: true, whitespace: true }]}
      >
        <Input maxLength={500} />
      </Form.Item>
      <Form.Item name="content" label={t('correspondence.incoming.fields.content')}>
        <Input.TextArea rows={3} maxLength={2000} />
      </Form.Item>
      <IncomingScanField companyId={companyId} form={form} />
    </>
  );
}

async function submitIncoming(
  form: FormInstance<IncomingFormValues>,
  editing: IncomingLetterDetail | null,
  registerIncoming: ReturnType<typeof useRegisterIncoming>,
  updateIncoming: ReturnType<typeof useUpdateIncoming>,
): Promise<{ created?: IncomingLetterDetail; updated?: boolean } | null> {
  const values = await form.validateFields().catch(() => undefined);
  const documentDate = toIsoDate(values?.documentDate);
  const receivedDate = toIsoDate(values?.receivedDate);
  if (!values || !documentDate || !receivedDate) return null;
  const content = values.content?.trim() ? values.content.trim() : null;
  const scanAttachmentId = values.scanAttachmentId ?? null;
  if (editing) {
    await updateIncoming.mutateAsync({
      originalNumber: values.originalNumber.trim(),
      documentDate,
      receivedDate,
      sender: values.sender.trim(),
      subject: values.subject.trim(),
      content,
      scanAttachmentId,
      version: editing.version,
    });
    return { updated: true };
  }
  const created = await registerIncoming.mutateAsync({
    registerId: values.registerId,
    originalNumber: values.originalNumber.trim(),
    documentDate,
    receivedDate,
    sender: values.sender.trim(),
    subject: values.subject.trim(),
    content,
    scanAttachmentId,
  });
  return { created };
}

function notifyIncomingResult(
  res: { created?: IncomingLetterDetail; updated?: boolean },
  notify: ReturnType<typeof useNotify>,
  t: ReturnType<typeof useTranslation>['t'],
  onRegistered?: (letter: IncomingLetterDetail) => void,
): void {
  if (res.updated) {
    notify.success(t('correspondence.incoming.done.updated'));
    return;
  }
  if (res.created) {
    notify.success(
      t('correspondence.incoming.done.registered', { number: res.created.formattedNumber }),
    );
    onRegistered?.(res.created);
  }
}

async function runIncomingSubmit(opts: {
  form: FormInstance<IncomingFormValues>;
  editing: IncomingLetterDetail | null;
  registerIncoming: ReturnType<typeof useRegisterIncoming>;
  updateIncoming: ReturnType<typeof useUpdateIncoming>;
  notify: ReturnType<typeof useNotify>;
  t: ReturnType<typeof useTranslation>['t'];
  onClose: () => void;
  onRegistered?: (letter: IncomingLetterDetail) => void;
}): Promise<void> {
  try {
    const res = await submitIncoming(
      opts.form,
      opts.editing,
      opts.registerIncoming,
      opts.updateIncoming,
    );
    if (!res) return;
    notifyIncomingResult(res, opts.notify, opts.t, opts.onRegistered);
    opts.onClose();
  } catch {
    // ErrorAlert renders mutation.error
  }
}

function useIncomingModalState(
  open: boolean,
  companyId: string,
  editing: IncomingLetterDetail | null,
) {
  const [form] = Form.useForm<IncomingFormValues>();
  const registers = useRegisters(open ? companyId : undefined, 'INCOMING');
  const registerIncoming = useRegisterIncoming(companyId);
  const updateIncoming = useUpdateIncoming(editing?.id ?? '');
  const activeRegisters = (registers.data ?? []).filter((r) => r.active);
  useEffect(() => {
    if (!open) return;
    registerIncoming.reset();
    updateIncoming.reset();
    form.setFieldsValue(initialIncomingValues(editing, activeRegisters));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, editing, registers.data]);
  return {
    form,
    activeRegisters,
    loadingRegisters: registers.isLoading,
    registerIncoming,
    updateIncoming,
    mutation: editing ? updateIncoming : registerIncoming,
  };
}

export function RegisterIncomingModal({
  open,
  companyId,
  editing = null,
  onClose,
  onRegistered,
}: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const submittingRef = useRef(false);
  const state = useIncomingModalState(open, companyId, editing);

  const handleOk = async (): Promise<void> => {
    if (submittingRef.current) return;
    submittingRef.current = true;
    try {
      await runIncomingSubmit({
        ...state,
        form: state.form,
        editing,
        notify,
        t,
        onClose,
        onRegistered,
      });
    } finally {
      submittingRef.current = false;
    }
  };

  return (
    <Modal
      open={open}
      title={t(
        editing ? 'correspondence.incoming.editModalTitle' : 'correspondence.incoming.modalTitle',
      )}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={state.mutation.isPending}
      onOk={() => void handleOk()}
      onCancel={onClose}
      destroyOnHidden
    >
      <ErrorAlert error={state.mutation.error} />
      <Form form={state.form} layout="vertical">
        <IncomingFields
          companyId={companyId}
          form={state.form}
          isEditing={Boolean(editing)}
          registers={state.activeRegisters}
          loadingRegisters={state.loadingRegisters}
        />
      </Form>
    </Modal>
  );
}
