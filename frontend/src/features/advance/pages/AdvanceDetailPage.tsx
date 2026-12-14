import { ArrowLeftOutlined } from '@ant-design/icons';
import { Button, Card, Descriptions, Result, Skeleton, Space, Tag, Timeline } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { paths } from '../../../shared/paths';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { advanceErrorKey, isAdvanceNoAccess } from '../api/errors';
import { useAdvance, useCancelAdvance, type AdvanceDetail } from '../api/useAdvances';
import { AdvanceStatusTag } from '../components/AdvanceStatusTag';
import { DisburseModal } from '../components/DisburseModal';
import { ErrorAlert } from '../components/ErrorAlert';
import { SettlementSection } from '../components/SettlementSection';
import { formatDate, formatVnd } from '../components/format';

function AdvanceDescriptionsCard({ advance }: { advance: AdvanceDetail }): ReactElement {
  const { t } = useTranslation();
  return (
    <Card>
      <Descriptions bordered column={{ xs: 1, md: 2 }}>
        <Descriptions.Item label={t('advance.detail.requester')}>
          {advance.submitterName}
        </Descriptions.Item>
        <Descriptions.Item label={t('advance.detail.category')}>
          {t(`advance.categories.${advance.category}`)}
        </Descriptions.Item>
        <Descriptions.Item label={t('advance.detail.neededBy')}>
          {formatDate(advance.neededDate)}
        </Descriptions.Item>
        <Descriptions.Item label={t('advance.detail.requestedAmount')}>
          {formatVnd(advance.requestedAmount)}
        </Descriptions.Item>
        <Descriptions.Item label={t('advance.detail.disbursedAmount')}>
          {formatVnd(advance.disbursedAmount)}
        </Descriptions.Item>
        <Descriptions.Item label={t('advance.detail.disbursedAt')}>
          {formatDate(advance.disbursedDate)}
        </Descriptions.Item>
        <Descriptions.Item label={t('advance.detail.disbursementMethod')}>
          {advance.disbursementMethod
            ? t(`advance.paymentMethods.${advance.disbursementMethod}`)
            : '—'}
        </Descriptions.Item>
        <Descriptions.Item label={t('advance.detail.settlementDueDate')}>
          {formatDate(advance.settlementDueDate)}
        </Descriptions.Item>
        <Descriptions.Item label={t('advance.detail.purpose')} span={2}>
          {advance.purpose}
        </Descriptions.Item>
        {advance.note ? (
          <Descriptions.Item label={t('advance.detail.note')} span={2}>
            {advance.note}
          </Descriptions.Item>
        ) : null}
      </Descriptions>
    </Card>
  );
}

function AdvanceTimelineCard({ advance }: { advance: AdvanceDetail }): ReactElement | null {
  const { t } = useTranslation();
  if (advance.steps.length === 0) return null;
  return (
    <Card
      title={t('advance.detail.workflowTitle')}
      extra={
        <Link to={paths.request(advance.workflowRequestId)}>
          {t('advance.detail.workflowLink')}
        </Link>
      }
      className="mt-4"
    >
      <Timeline
        items={advance.steps.map((step) => ({
          content: (
            <div className="flex flex-wrap items-center gap-2">
              <span>
                {step.position}. {step.kind}
              </span>
              <Tag>{step.state}</Tag>
              {step.decidedByName ? (
                <span className="text-slate-500">— {step.decidedByName}</span>
              ) : null}
              {step.reason ? <span className="text-slate-500">({step.reason})</span> : null}
            </div>
          ),
        }))}
      />
    </Card>
  );
}

const SETTLEMENT_STATUSES = new Set(['DISBURSED', 'PENDING_CONFIRMATION', 'SETTLED']);

function AdvanceDetailHeader({
  advance,
  isRequester,
  canUpdate,
  cancelPending,
  onCancel,
  onOpenDisburse,
}: {
  advance: AdvanceDetail;
  isRequester: boolean;
  canUpdate: boolean;
  cancelPending: boolean;
  onCancel: () => void;
  onOpenDisburse: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <div className="flex flex-wrap items-center gap-3">
        <Link to={paths.advances}>
          <Button icon={<ArrowLeftOutlined />}>{t('advance.detail.back')}</Button>
        </Link>
        <h1 className="m-0 text-xl font-semibold">{advance.code}</h1>
        <AdvanceStatusTag status={advance.status} overdue={advance.overdue} />
      </div>
      <Space>
        {isRequester && advance.status === 'PENDING_APPROVAL' ? (
          <Button danger loading={cancelPending} onClick={onCancel}>
            {t('advance.detail.actions.cancel')}
          </Button>
        ) : null}
        {canUpdate && advance.status === 'PENDING_DISBURSEMENT' ? (
          <Button type="primary" onClick={onOpenDisburse}>
            {t('advance.detail.actions.disburse')}
          </Button>
        ) : null}
      </Space>
    </div>
  );
}

function useCancelAdvanceAction(id: string, version: number) {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const cancel = useCancelAdvance(id);
  const trigger = (): void => {
    confirm({
      title: t('advance.detail.actions.cancelTitle'),
      description: t('advance.detail.actions.cancelContent'),
      confirmText: t('advance.detail.actions.cancel'),
      tone: 'danger',
      onConfirm: async () => {
        try {
          await cancel.mutateAsync({ version });
          notify.success(t('advance.detail.actions.cancelled'));
        } catch (err) {
          notify.error(t(advanceErrorKey(err as Error)));
        }
      },
    });
  };
  return { cancel, trigger };
}

function AdvanceDetailBody({ advance }: { advance: AdvanceDetail }): ReactElement {
  const me = useMe();
  const isRequester = me.data?.id === advance.submitterAccountId;
  const canUpdate = can(me.data, advance.companyId, 'ADVANCES:UPDATE');
  return (
    <>
      <AdvanceDescriptionsCard advance={advance} />
      <AdvanceTimelineCard advance={advance} />
      {SETTLEMENT_STATUSES.has(advance.status) ? (
        <SettlementSection
          key={`${advance.id}-${String(advance.version)}`}
          advance={advance}
          isRequester={isRequester}
          canReviewSettlement={canUpdate}
          canCreateAsset={canUpdate && can(me.data, advance.companyId, 'ASSETS:CREATE')}
        />
      ) : null}
    </>
  );
}

export function AdvanceDetailPage(): ReactElement {
  const { id } = useParams();
  const { t } = useTranslation();
  const me = useMe();
  const detail = useAdvance(id);
  const { cancel, trigger } = useCancelAdvanceAction(id ?? '', detail.data?.version ?? 0);
  const [disburseOpen, setDisburseOpen] = useState(false);

  if (detail.isLoading) return <Skeleton active paragraph={{ rows: 8 }} />;
  if (isAdvanceNoAccess(detail.error) || !detail.data) {
    return (
      <Result
        status="404"
        title={t('advance.detail.notFound')}
        extra={
          <Link to={paths.advances}>
            <Button type="primary">{t('advance.detail.back')}</Button>
          </Link>
        }
      />
    );
  }

  const advance = detail.data;
  return (
    <div>
      <AdvanceDetailHeader
        advance={advance}
        isRequester={me.data?.id === advance.submitterAccountId}
        canUpdate={can(me.data, advance.companyId, 'ADVANCES:UPDATE')}
        cancelPending={cancel.isPending}
        onCancel={trigger}
        onOpenDisburse={() => {
          setDisburseOpen(true);
        }}
      />
      <ErrorAlert error={cancel.error} />
      <AdvanceDetailBody advance={advance} />
      <DisburseModal
        advance={advance}
        open={disburseOpen}
        onClose={() => {
          setDisburseOpen(false);
        }}
      />
    </div>
  );
}
