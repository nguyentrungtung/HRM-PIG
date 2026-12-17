import { ArrowLeftOutlined, CheckOutlined, EditOutlined, SendOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Descriptions, Empty, Skeleton, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { paths } from '../../../shared/paths';
import { formatDate } from '../../../shared/ui/dates';
import { can, useMe } from '../../identity';
import { isCorrespondenceNoAccess } from '../api/errors';
import {
  correspondenceAttachmentUrl,
  useIncomingLetter,
  type IncomingLetterDetail,
  type LetterAssignmentResponse,
} from '../api/useCorrespondence';
import { AssignLetterModal } from '../components/AssignLetterModal';
import { CompleteAssignmentModal } from '../components/CompleteAssignmentModal';
import { ErrorAlert } from '../components/ErrorAlert';
import { LetterStatusTag } from '../components/LetterStatusTag';
import { RegisterIncomingModal } from '../components/RegisterIncomingModal';

function renderDueCell(t: TFunction, row: LetterAssignmentResponse): ReactElement {
  return (
    <span className="inline-flex flex-wrap items-center gap-1">
      <span>{formatDate(row.dueDate)}</span>
      {row.overdue ? <Tag color="#D1242F">{t('correspondence.incoming.overdueTag')}</Tag> : null}
    </span>
  );
}

function completeActionColumn(
  t: TFunction,
  myAccountId: string | undefined,
  canUpdate: boolean,
  onComplete: (assignmentId: string) => void,
): ColumnsType<LetterAssignmentResponse>[number] {
  return {
    title: '',
    key: 'actions',
    width: 140,
    render: (_, row) => {
      const mayComplete =
        row.status === 'PENDING' && (row.assigneeAccountId === myAccountId || canUpdate);
      if (!mayComplete) return null;
      return (
        <Button
          size="small"
          type="primary"
          icon={<CheckOutlined />}
          onClick={() => {
            onComplete(row.id);
          }}
        >
          {t('correspondence.incoming.completeAction')}
        </Button>
      );
    },
  };
}

function assignmentColumns(
  t: TFunction,
  myAccountId: string | undefined,
  canUpdate: boolean,
  onComplete: (assignmentId: string) => void,
): ColumnsType<LetterAssignmentResponse> {
  return [
    { title: '#', dataIndex: 'position', key: 'position', width: 56 },
    {
      title: t('correspondence.incoming.columns.assignees'),
      dataIndex: 'assigneeName',
      key: 'assigneeName',
    },
    {
      title: t('correspondence.incoming.assigner'),
      dataIndex: 'assignedByName',
      key: 'assignedByName',
    },
    {
      title: t('correspondence.incoming.assign.instruction'),
      dataIndex: 'instruction',
      key: 'instruction',
    },
    {
      title: t('correspondence.incoming.columns.dueDate'),
      key: 'dueDate',
      render: (_, row) => renderDueCell(t, row),
    },
    {
      title: t('correspondence.incoming.columns.status'),
      key: 'status',
      render: (_, row) => (
        <Tag color={row.status === 'COMPLETED' ? '#1A7F37' : '#9A6700'}>
          {t(`correspondence.assignmentStatuses.${row.status}`)}
        </Tag>
      ),
    },
    {
      title: t('correspondence.incoming.resultNote'),
      dataIndex: 'resultNote',
      key: 'resultNote',
      render: (val?: string | null) => val ?? '—',
    },
    completeActionColumn(t, myAccountId, canUpdate, onComplete),
  ];
}

function IncomingMetadataCard({ letter }: { letter: IncomingLetterDetail }): ReactElement {
  const { t } = useTranslation();
  return (
    <Card>
      <Descriptions column={{ xs: 1, sm: 2 }} bordered size="small">
        <Descriptions.Item label={t('correspondence.incoming.columns.number')}>
          {letter.formattedNumber}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.incoming.fields.register')}>
          {letter.registerName} ({String(letter.year)})
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.incoming.fields.originalNumber')}>
          {letter.originalNumber}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.incoming.fields.sender')}>
          {letter.sender}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.incoming.fields.documentDate')}>
          {formatDate(letter.documentDate)}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.incoming.fields.receivedDate')}>
          {formatDate(letter.receivedDate)}
        </Descriptions.Item>
        <Descriptions.Item label={t('correspondence.incoming.fields.subject')} span={2}>
          {letter.subject}
        </Descriptions.Item>
        {letter.content ? (
          <Descriptions.Item label={t('correspondence.incoming.fields.content')} span={2}>
            {letter.content}
          </Descriptions.Item>
        ) : null}
        <Descriptions.Item label={t('correspondence.incoming.fields.scan')} span={2}>
          {letter.scanAttachmentId ? (
            <a
              href={correspondenceAttachmentUrl(letter.id, letter.scanAttachmentId)}
              target="_blank"
              rel="noreferrer"
              className="text-link underline"
            >
              {letter.scanAttachmentName ?? t('correspondence.attachments.download')}
            </a>
          ) : (
            <span className="text-text-muted">{t('correspondence.attachments.none')}</span>
          )}
        </Descriptions.Item>
      </Descriptions>
    </Card>
  );
}

function IncomingDetailHeader({
  letter,
  editable,
  onEdit,
  onAssign,
}: {
  letter: IncomingLetterDetail;
  editable: boolean;
  onEdit: () => void;
  onAssign: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="flex flex-wrap items-center justify-between gap-3">
      <div className="flex flex-wrap items-center gap-3">
        <Link to={paths.incomingLetters} className="text-link">
          <ArrowLeftOutlined /> {t('correspondence.incoming.back')}
        </Link>
        <h1 className="m-0 text-xl font-semibold text-text">
          {letter.formattedNumber} — {letter.subject}
        </h1>
        <LetterStatusTag status={letter.status} overdue={letter.hasOverdueAssignment} />
      </div>
      {editable ? (
        <div className="flex flex-wrap items-center gap-2">
          <Button icon={<EditOutlined />} onClick={onEdit}>
            {t('correspondence.incoming.editAction')}
          </Button>
          <Button type="primary" icon={<SendOutlined />} onClick={onAssign}>
            {t('correspondence.incoming.assignAction')}
          </Button>
        </div>
      ) : null}
    </div>
  );
}

function IncomingDetailModals({
  letter,
  editOpen,
  assignOpen,
  completingId,
  onCloseEdit,
  onCloseAssign,
  onCloseComplete,
}: {
  letter: IncomingLetterDetail;
  editOpen: boolean;
  assignOpen: boolean;
  completingId: string | null;
  onCloseEdit: () => void;
  onCloseAssign: () => void;
  onCloseComplete: () => void;
}): ReactElement {
  return (
    <>
      <RegisterIncomingModal
        open={editOpen}
        companyId={letter.companyId}
        editing={letter}
        onClose={onCloseEdit}
      />
      <AssignLetterModal
        open={assignOpen}
        companyId={letter.companyId}
        letterId={letter.id}
        version={letter.version}
        onClose={onCloseAssign}
      />
      <CompleteAssignmentModal
        open={completingId !== null}
        letterId={letter.id}
        assignmentId={completingId}
        onClose={onCloseComplete}
      />
    </>
  );
}

function IncomingDetailBody({
  letter,
  myAccountId,
  canUpdate,
}: {
  letter: IncomingLetterDetail;
  myAccountId: string | undefined;
  canUpdate: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const [editOpen, setEditOpen] = useState(false);
  const [assignOpen, setAssignOpen] = useState(false);
  const [completingId, setCompletingId] = useState<string | null>(null);

  return (
    <div className="space-y-4">
      <IncomingDetailHeader
        letter={letter}
        editable={canUpdate && letter.status !== 'COMPLETED'}
        onEdit={() => {
          setEditOpen(true);
        }}
        onAssign={() => {
          setAssignOpen(true);
        }}
      />
      <IncomingMetadataCard letter={letter} />
      <Card title={t('correspondence.incoming.historyTitle')}>
        {letter.assignments.length === 0 ? (
          <Empty description={t('correspondence.incoming.noAssignments')} />
        ) : (
          <Table
            rowKey="id"
            dataSource={letter.assignments}
            columns={assignmentColumns(t, myAccountId, canUpdate, setCompletingId)}
            pagination={false}
            scroll={{ x: true }}
          />
        )}
      </Card>
      <IncomingDetailModals
        letter={letter}
        editOpen={editOpen}
        assignOpen={assignOpen}
        completingId={completingId}
        onCloseEdit={() => {
          setEditOpen(false);
        }}
        onCloseAssign={() => {
          setAssignOpen(false);
        }}
        onCloseComplete={() => {
          setCompletingId(null);
        }}
      />
    </div>
  );
}

export function IncomingLetterDetailPage(): ReactElement {
  const { id } = useParams<{ id: string }>();
  const { t } = useTranslation();
  const me = useMe();
  const detail = useIncomingLetter(id);

  if (detail.isLoading) return <Skeleton active />;
  if (detail.error) {
    return (
      <div>
        <ErrorAlert error={detail.error} />
        {isCorrespondenceNoAccess(detail.error) ? (
          <Alert
            type="warning"
            showIcon
            title={t('correspondence.incoming.notFound')}
            className="mb-4"
          />
        ) : null}
        <Link to={paths.incomingLetters}>
          <ArrowLeftOutlined /> {t('correspondence.incoming.back')}
        </Link>
      </div>
    );
  }
  if (!detail.data) return <Empty description={t('correspondence.incoming.notFound')} />;
  return (
    <IncomingDetailBody
      letter={detail.data}
      myAccountId={me.data?.id}
      canUpdate={can(me.data, detail.data.companyId, 'CORRESPONDENCE:UPDATE')}
    />
  );
}
