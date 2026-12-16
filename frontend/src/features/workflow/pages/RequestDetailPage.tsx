import { Button, Card, Descriptions, Space, Tag, Timeline, Typography } from 'antd';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useParams } from 'react-router';
import { DATE_FORMAT } from '../../../shared/ui/dates';
import { RichTextDisplay } from '../../../shared/ui/RichTextDisplay';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe, type CurrentAccount } from '../../identity';
import { errorMessage } from '../api/errors';
import {
  useApproveRequest,
  useCancelRequest,
  useRejectRequest,
  useRequest,
  useRevokeRequest,
  type RequestDetail,
  type RequestStep,
  type StepState,
} from '../api/useRequests';
import { ErrorAlert } from '../components/ErrorAlert';
import { QuotaTag } from '../components/QuotaTag';
import { RejectModal } from '../components/RejectModal';
import { RequestStatusTag } from '../components/RequestStatusTag';

const STEP_COLOR: Record<StepState, string> = {
  WAITING: 'gray',
  PENDING: 'blue',
  APPROVED: 'green',
  REJECTED: 'red',
  SKIPPED: 'gray',
};

/** A stored field value as the reader expects it: Vietnamese dates, formatted text (TASK-062). */
function FieldValueText({ type, value }: { type: string; value: string }): ReactElement {
  if (type === 'TEXT') {
    return <RichTextDisplay html={value} />;
  }
  if (type === 'DATE') {
    return <>{dayjs(value).format(DATE_FORMAT)}</>;
  }
  if (type === 'DATE_RANGE') {
    const [from, to] = value.split('/');
    return <>{`${dayjs(from).format(DATE_FORMAT)} – ${dayjs(to).format(DATE_FORMAT)}`}</>;
  }
  return <>{value}</>;
}

function StepTimelineItem({ step, t }: { step: RequestStep; t: TFunction }): ReactElement {
  return (
    <div>
      <Space>
        <Typography.Text strong>
          {t('workflow.requests.stepLabel', {
            n: step.position,
            kind: t(`workflow.approverKinds.${step.kind}`),
          })}
        </Typography.Text>
        <Tag>{t(`workflow.requests.stepStates.${step.state}`)}</Tag>
      </Space>
      {step.approvers.length > 0 && (
        <div className="text-sm opacity-75">
          {t('workflow.requests.approversLabel')}:{' '}
          {step.approvers
            .map((a) =>
              a.delegatedFromName
                ? t('workflow.requests.delegatedApprover', {
                    delegate: a.name ?? a.accountId,
                    delegator: a.delegatedFromName,
                  })
                : (a.name ?? a.accountId),
            )
            .join(', ')}
        </div>
      )}
      {step.decidedByName && (
        <div className="text-sm opacity-75">
          {t('workflow.requests.decidedBy', { name: step.decidedByName })}
        </div>
      )}
      {step.reason && (
        <div className="text-sm">
          {t('workflow.requests.reasonLabel')}: {step.reason}
        </div>
      )}
    </div>
  );
}

function RequestValuesCard({
  req,
  loading,
  t,
}: {
  req: RequestDetail | undefined;
  loading: boolean;
  t: TFunction;
}): ReactElement {
  return (
    <Card loading={loading} title={t('workflow.requests.valuesTitle')}>
      {req && (
        <Descriptions column={{ xs: 1, sm: 2 }} bordered size="small">
          <Descriptions.Item label={t('workflow.requests.submitter')}>
            {req.submitterName}
          </Descriptions.Item>
          <Descriptions.Item label={t('workflow.requests.submittedAt')}>
            {req.submittedAt.slice(0, 10)}
          </Descriptions.Item>
          {req.submitterRemainingLeave !== null && req.submitterRemainingLeave !== undefined && (
            <Descriptions.Item label={t('workflow.requests.remainingLeave')}>
              {t('workflow.requests.remainingLeaveDays', { days: req.submitterRemainingLeave })}
            </Descriptions.Item>
          )}
          {req.revokeReason && (
            <Descriptions.Item label={t('workflow.requests.revokedBy')} span="filled">
              {`${req.revokedByName ?? ''}: ${req.revokeReason}`}
            </Descriptions.Item>
          )}
          {req.values.map((v) => (
            <Descriptions.Item key={v.fieldId} label={v.label}>
              <FieldValueText type={v.type} value={v.value} />
            </Descriptions.Item>
          ))}
        </Descriptions>
      )}
    </Card>
  );
}

function RequestTimelineCard({
  req,
  loading,
  t,
}: {
  req: RequestDetail | undefined;
  loading: boolean;
  t: TFunction;
}): ReactElement {
  return (
    <Card loading={loading} title={t('workflow.requests.timelineTitle')}>
      {req && (
        <Timeline
          items={[
            {
              color: 'green',
              content: `${t('workflow.requests.submittedStep')} · ${req.submitterName}`,
            },
            ...req.steps.map((step) => ({
              color: STEP_COLOR[step.state],
              content: <StepTimelineItem step={step} t={t} />,
            })),
          ]}
        />
      )}
    </Card>
  );
}

function canAct(
  req: RequestDetail | undefined,
  meId: string | undefined,
): { approver: boolean; submitter: boolean } {
  if (!req || !meId || (req.status !== 'PENDING' && req.status !== 'IN_REVIEW')) {
    return { approver: false, submitter: false };
  }
  const step = req.steps.find((s) => s.position === req.currentStep);
  return {
    approver: step?.approvers.some((a) => a.accountId === meId) ?? false,
    submitter: req.submitterAccountId === meId,
  };
}

/** HR (timesheet editors) may take back an approved request (TASK-036 AC36). */
function canRevoke(req: RequestDetail | undefined, me: CurrentAccount | null | undefined): boolean {
  return req?.status === 'APPROVED' && can(me, req.companyId, 'TIMESHEETS:UPDATE');
}

function HeaderActions({
  approver,
  submitter,
  revoker,
  approving,
  cancelling,
  t,
  onApprove,
  onReject,
  onCancel,
  onRevoke,
}: {
  approver: boolean;
  submitter: boolean;
  /** HR may take back an approved request (TASK-036 AC36). */
  revoker: boolean;
  approving: boolean;
  cancelling: boolean;
  t: TFunction;
  onApprove: () => void;
  onReject: () => void;
  onCancel: () => void;
  onRevoke: () => void;
}): ReactElement {
  return (
    <Space>
      {revoker && (
        <Button danger onClick={onRevoke}>
          {t('workflow.requests.revoke')}
        </Button>
      )}
      {approver && (
        <>
          <Button type="primary" loading={approving} onClick={onApprove}>
            {t('workflow.requests.approve')}
          </Button>
          <Button danger onClick={onReject}>
            {t('workflow.requests.reject')}
          </Button>
        </>
      )}
      {submitter && (
        <Button danger loading={cancelling} onClick={onCancel}>
          {t('workflow.requests.cancelRequest')}
        </Button>
      )}
    </Space>
  );
}

function runAction(
  promise: Promise<unknown>,
  doneKey: string,
  t: TFunction,
  notify: ReturnType<typeof useNotify>,
): Promise<void> {
  return promise.then(
    () => {
      notify.success(t(doneKey));
    },
    (err: unknown) => {
      const { key, values } = errorMessage(err as Error);
      notify.error(t(key, values));
    },
  );
}

function useDetailActions(req: RequestDetail | undefined, t: TFunction) {
  const notify = useNotify();
  const confirm = useConfirm();
  const approve = useApproveRequest();
  const reject = useRejectRequest();
  const cancel = useCancelRequest();
  const revoke = useRevokeRequest();
  return {
    error: approve.error ?? reject.error ?? cancel.error ?? revoke.error,
    approving: approve.isPending,
    rejecting: reject.isPending || revoke.isPending,
    cancelling: cancel.isPending,
    onApprove: () => {
      if (req) {
        void runAction(
          approve.mutateAsync({ id: req.id, version: req.version }),
          'workflow.requests.done.approve',
          t,
          notify,
        );
      }
    },
    onReject: (reason: string, onDone: () => void) =>
      req
        ? runAction(
            reject.mutateAsync({ id: req.id, reason, version: req.version }).then(onDone),
            'workflow.requests.done.reject',
            t,
            notify,
          )
        : Promise.resolve(),
    onRevoke: (reason: string, onDone: () => void) =>
      req
        ? runAction(
            revoke.mutateAsync({ id: req.id, reason, version: req.version }).then(onDone),
            'workflow.requests.done.revoke',
            t,
            notify,
          )
        : Promise.resolve(),
    onCancel: () => {
      if (!req) return;
      confirm({
        title: t('workflow.requests.cancelConfirm'),
        description: t('workflow.requests.cancelDescription'),
        confirmText: t('workflow.requests.cancelRequest'),
        onConfirm: () =>
          runAction(
            cancel.mutateAsync({ id: req.id, version: req.version }),
            'workflow.requests.done.cancel',
            t,
            notify,
          ),
      });
    },
  };
}

/** Request detail with frozen values and approval timeline (US-13, US-14). */
export function RequestDetailPage(): ReactElement {
  const { id } = useParams();
  const { t } = useTranslation();
  const { data: me } = useMe();
  const detail = useRequest(id);
  const [reasonFor, setReasonFor] = useState<'reject' | 'revoke' | null>(null);
  const req = detail.data;
  const roles = canAct(req, me?.id);
  const revoker = canRevoke(req, me);
  const actions = useDetailActions(req, t);

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Space>
          <Typography.Title level={3} className="mb-0">
            {req?.typeName ?? t('workflow.requests.detailTitle')}
          </Typography.Title>
          {req && <RequestStatusTag status={req.status} />}
          <QuotaTag seq={req?.quotaSeq} limit={req?.quotaLimit} />
        </Space>
        <HeaderActions
          approver={roles.approver}
          submitter={roles.submitter}
          revoker={revoker}
          approving={actions.approving}
          cancelling={actions.cancelling}
          t={t}
          onApprove={actions.onApprove}
          onReject={() => {
            setReasonFor('reject');
          }}
          onCancel={actions.onCancel}
          onRevoke={() => {
            setReasonFor('revoke');
          }}
        />
      </div>
      <ErrorAlert error={detail.error ?? actions.error} />
      <RequestValuesCard req={req} loading={detail.isLoading} t={t} />
      <RequestTimelineCard req={req} loading={detail.isLoading} t={t} />
      <RejectModal
        mode={reasonFor ?? 'reject'}
        open={reasonFor !== null}
        loading={actions.rejecting}
        onCancel={() => {
          setReasonFor(null);
        }}
        onConfirm={(reason) =>
          (reasonFor === 'revoke' ? actions.onRevoke : actions.onReject)(reason, () => {
            setReasonFor(null);
          })
        }
      />
    </div>
  );
}
