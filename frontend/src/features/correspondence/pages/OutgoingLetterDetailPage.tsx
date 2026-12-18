import { ArrowLeftOutlined } from '@ant-design/icons';
import { Alert, Empty, Skeleton } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { paths } from '../../../shared/paths';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { isCorrespondenceNoAccess } from '../api/errors';
import {
  useCancelOutgoing,
  useOutgoingLetter,
  type OutgoingLetterDetail,
} from '../api/useCorrespondence';
import { ErrorAlert } from '../components/ErrorAlert';
import { OutgoingDraftEditorCard } from '../components/OutgoingDraftEditorCard';
import {
  OutgoingDetailHeader,
  OutgoingMetadataCard,
  OutgoingTimelineCard,
} from '../components/OutgoingLetterReadViews';
import { PublishOutgoingModal } from '../components/PublishOutgoingModal';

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
