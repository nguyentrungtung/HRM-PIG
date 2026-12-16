import { ArrowLeftOutlined, CloseOutlined, SaveOutlined, SendOutlined } from '@ant-design/icons';
import {
  Alert,
  Button,
  Card,
  Descriptions,
  Empty,
  Form,
  Input,
  Skeleton,
  Tag,
  Timeline,
  type FormInstance,
} from 'antd';
import { useRef, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { paths } from '../../../shared/paths';
import { formatDate } from '../../../shared/ui/dates';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { isCorrespondenceNoAccess } from '../api/errors';
import {
  correspondenceAttachmentUrl,
  useCancelOutgoing,
  useOutgoingLetter,
  useSubmitOutgoing,
  useUpdateOutgoingDraft,
  type ApprovalStepResponse,
  type OutgoingLetterDetail,
} from '../api/useCorrespondence';
import { AttachmentUploadField } from '../components/AttachmentUploadField';
import { ErrorAlert } from '../components/ErrorAlert';
import { LetterStatusTag } from '../components/LetterStatusTag';
import { PublishOutgoingModal } from '../components/PublishOutgoingModal';

interface DraftEditValues {
  subject: string;
  recipient: string;
  content: string;
  draftAttachmentId: string | null;
  draftAttachmentName: string | null;
}

function OutgoingDetailHeader({
  letter,
  canWithdraw,
  canPublish,
  withdrawPending,
  onWithdraw,
  onPublish,
}: {
  letter: OutgoingLetterDetail;
  canWithdraw: boolean;
  canPublish: boolean;
  withdrawPending: boolean;
  onWithdraw: () => void;
  onPublish: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const displayNumber = letter.formattedNumber ?? t('correspondence.outgoing.pendingNumber');
  return (
    <div className="flex flex-wrap items-center justify-between gap-3">
      <div className="flex flex-wrap items-center gap-3">
        <Link to={paths.outgoingLetters} className="text-link">
          <ArrowLeftOutlined /> {t('correspondence.outgoing.back')}
        </Link>
        <h1 className="m-0 text-xl font-semibold text-text">
          {displayNumber} — {letter.subject}
        </h1>
        <LetterStatusTag status={letter.status} />
      </div>
      <div className="flex flex-wrap items-center gap-2">
        {canWithdraw ? (
          <Button danger icon={<CloseOutlined />} loading={withdrawPending} onClick={onWithdraw}>
            {t('correspondence.outgoing.actions.withdraw')}
          </Button>
        ) : null}
        {canPublish ? (
          <Button type="primary" icon={<SendOutlined />} onClick={onPublish}>
            {t('correspondence.outgoing.actions.publish')}
          </Button>
        ) : null}
      </div>
    </div>
  );
}

function OutgoingMetadataCard({ letter }: { letter: OutgoingLetterDetail }): ReactElement {
  const { t } = useTranslation();
  return (
    <Card>
      <Descriptions column={{ xs: 1, sm: 2 }} bordered size="small">
        <Descriptions.Item label={t('correspondence.outgoing.columns.number')}>
          {letter.formattedNumber ?? t('correspondence.outgoing.pendingNumber')}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.outgoing.fields.register')}>
          {letter.registerName} ({String(letter.year)})
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.outgoing.columns.author')}>
          {letter.authorName ?? '—'}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.outgoing.columns.status')}>
          <LetterStatusTag status={letter.status} />
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.outgoing.fields.recipient')} span={2}>
          {letter.recipient}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.outgoing.fields.subject')} span={2}>
          {letter.subject}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.outgoing.fields.content')} span={2}>
          {letter.content ?? '—'}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.outgoing.fields.draftFile')}>
          {letter.draftAttachmentId ? (
            <a
              href={correspondenceAttachmentUrl(letter.id, letter.draftAttachmentId)}
              target="_blank"
              rel="noreferrer"
            >
              {letter.draftAttachmentName ?? t('correspondence.attachments.download')}
            </a>
          ) : (
            t('correspondence.attachments.none')
          )}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.outgoing.fields.scanFile')}>
          {letter.scanAttachmentId ? (
            <a
              href={correspondenceAttachmentUrl(letter.id, letter.scanAttachmentId)}
              target="_blank"
              rel="noreferrer"
            >
              {letter.scanAttachmentName ?? t('correspondence.attachments.download')}
            </a>
          ) : (
            t('correspondence.attachments.none')
          )}
        </Descriptions.Item>
      </Descriptions>
    </Card>
  );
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

function OutgoingDraftEditorCard({
  letter,
  onCancelDraft,
  cancelPending,
}: {
  letter: OutgoingLetterDetail;
  onCancelDraft: () => void;
  cancelPending: boolean;
}): ReactElement {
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

function stepItem(step: ApprovalStepResponse, t: ReturnType<typeof useTranslation>['t']) {
  const kindLabel = t(`workflow.approverKinds.${step.kind}`, { defaultValue: step.kind });
  return {
    content: (
      <div className="flex flex-wrap items-center gap-2">
        <span>
          {step.position}. {kindLabel}
        </span>
        <Tag>{step.state}</Tag>
        {step.approverNames.length > 0 ? (
          <span className="text-text-muted">({step.approverNames.join(', ')})</span>
        ) : null}
        {step.decidedByName ? <span>— {step.decidedByName}</span> : null}
        {step.decidedAt ? (
          <span className="text-text-muted">{formatDate(step.decidedAt)}</span>
        ) : null}
        {step.reason ? <span className="text-text-muted">({step.reason})</span> : null}
      </div>
    ),
  };
}

function OutgoingTimelineCard({ letter }: { letter: OutgoingLetterDetail }): ReactElement {
  const { t } = useTranslation();
  return (
    <Card title={t('correspondence.outgoing.timelineTitle')}>
      {letter.approvalSteps.length === 0 ? (
        <Empty description={t('correspondence.outgoing.noTimeline')} />
      ) : (
        <Timeline items={letter.approvalSteps.map((s) => stepItem(s, t))} />
      )}
    </Card>
  );
}

function useOutgoingCancel(letter: OutgoingLetterDetail) {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const cancel = useCancelOutgoing(letter.id);

  const askCancel = (withdraw: boolean): void => {
    confirm({
      title: t(
        withdraw
          ? 'correspondence.outgoing.confirmWithdraw'
          : 'correspondence.outgoing.confirmCancel',
      ),
      description: letter.subject,
      confirmText: t(
        withdraw
          ? 'correspondence.outgoing.actions.withdraw'
          : 'correspondence.outgoing.actions.cancelDraft',
      ),
      onConfirm: async () => {
        await cancel.mutateAsync({ version: letter.version });
        notify.success(
          t(
            withdraw
              ? 'correspondence.outgoing.done.withdrawn'
              : 'correspondence.outgoing.done.cancelled',
          ),
        );
      },
    });
  };

  return { cancel, askCancel };
}

function OutgoingDetailBody({
  letter,
  isAuthor,
  canUpdate,
}: {
  letter: OutgoingLetterDetail;
  isAuthor: boolean;
  canUpdate: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const { cancel, askCancel } = useOutgoingCancel(letter);
  const [publishOpen, setPublishOpen] = useState(false);
  const canEdit = letter.status === 'DRAFT' && (isAuthor || canUpdate);
  const canWithdraw = letter.status === 'PENDING_APPROVAL' && (isAuthor || canUpdate);

  return (
    <div className="space-y-4">
      <OutgoingDetailHeader
        letter={letter}
        canWithdraw={canWithdraw}
        canPublish={letter.status === 'NUMBERED' && canUpdate}
        withdrawPending={cancel.isPending}
        onWithdraw={() => {
          askCancel(true);
        }}
        onPublish={() => {
          setPublishOpen(true);
        }}
      />
      <ErrorAlert error={cancel.error} />
      {letter.lastRejectionReason ? (
        <Alert
          type="warning"
          showIcon
          title={t('correspondence.outgoing.rejectedBanner', {
            reason: letter.lastRejectionReason,
          })}
        />
      ) : null}
      {canEdit ? (
        <OutgoingDraftEditorCard
          letter={letter}
          cancelPending={cancel.isPending}
          onCancelDraft={() => {
            askCancel(false);
          }}
        />
      ) : (
        <OutgoingMetadataCard letter={letter} />
      )}
      <OutgoingTimelineCard letter={letter} />
      <PublishOutgoingModal
        open={publishOpen}
        letter={letter}
        onClose={() => {
          setPublishOpen(false);
        }}
      />
    </div>
  );
}

export function OutgoingLetterDetailPage(): ReactElement {
  const { id } = useParams<{ id: string }>();
  const { t } = useTranslation();
  const me = useMe();
  const detail = useOutgoingLetter(id);

  if (detail.isLoading) return <Skeleton active />;
  if (detail.error) {
    return (
      <div>
        <ErrorAlert error={detail.error} />
        {isCorrespondenceNoAccess(detail.error) ? (
          <Alert
            type="warning"
            showIcon
            title={t('correspondence.outgoing.notFound')}
            className="mb-4"
          />
        ) : null}
        <Link to={paths.outgoingLetters}>
          <ArrowLeftOutlined /> {t('correspondence.outgoing.back')}
        </Link>
      </div>
    );
  }
  if (!detail.data) return <Empty description={t('correspondence.outgoing.notFound')} />;
  const isAuthor = Boolean(me.data?.id && detail.data.authorAccountId === me.data.id);
  const canUpdate = can(me.data, detail.data.companyId, 'CORRESPONDENCE:UPDATE');
  return <OutgoingDetailBody letter={detail.data} isAuthor={isAuthor} canUpdate={canUpdate} />;
}
