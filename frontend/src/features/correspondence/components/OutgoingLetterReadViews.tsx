import { ArrowLeftOutlined, CloseOutlined, SendOutlined } from '@ant-design/icons';
import { Button, Card, Descriptions, Empty, Tag, Timeline } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import { formatDate } from '../../../shared/ui/dates';
import {
  correspondenceAttachmentUrl,
  type ApprovalStepResponse,
  type OutgoingLetterDetail,
} from '../api/useCorrespondence';
import { LetterStatusTag } from './LetterStatusTag';

export interface OutgoingDetailHeaderProps {
  letter: OutgoingLetterDetail;
  canWithdraw: boolean;
  canPublish: boolean;
  withdrawPending: boolean;
  onWithdraw: () => void;
  onPublish: () => void;
}

export function OutgoingDetailHeader({
  letter,
  canWithdraw,
  canPublish,
  withdrawPending,
  onWithdraw,
  onPublish,
}: OutgoingDetailHeaderProps): ReactElement {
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

export function OutgoingMetadataCard({ letter }: { letter: OutgoingLetterDetail }): ReactElement {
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

export function OutgoingTimelineCard({ letter }: { letter: OutgoingLetterDetail }): ReactElement {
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
