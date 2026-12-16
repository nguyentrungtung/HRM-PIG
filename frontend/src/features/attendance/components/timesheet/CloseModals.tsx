import { Alert, Checkbox, Form, Input, List, Modal, Typography } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { ApiError } from '../../../../shared/api/client';
import { formatDate } from '../../../../shared/ui/dates';
import { useNotify } from '../../../../shared/ui/useNotify';
import { useCloseTimesheet, useReopenTimesheet } from '../../api/useTimesheet';
import { ErrorAlert } from '../ErrorAlert';

interface PendingRequest {
  requestId: string;
  submitterName: string;
  typeName: string;
  fromDate: string;
  toDate: string;
}

/** Requests still waiting on days of the month, from a refused close (AC34). */
export function pendingOf(error: Error | null): PendingRequest[] {
  if (!(error instanceof ApiError) || error.code !== 'ATT_TIMESHEET_PENDING_REQUESTS') {
    return [];
  }
  const listed = error.properties.pendingRequests;
  return Array.isArray(listed) ? (listed as PendingRequest[]) : [];
}

interface MonthModalProps {
  companyId: string;
  month: string;
  /** e.g. 11/2026 */
  label: string;
  onClose: () => void;
}

function dates(item: PendingRequest): string {
  const from = formatDate(item.fromDate);
  return item.toDate === item.fromDate ? from : `${from} – ${formatDate(item.toDate)}`;
}

function ForceReason({
  reason,
  onReason,
}: {
  reason: string;
  onReason: (value: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Form.Item
      className="mt-3 mb-0"
      label={t('attendance.timesheet.close.reason')}
      required
      layout="vertical"
    >
      <Input.TextArea
        rows={2}
        maxLength={500}
        value={reason}
        onChange={(event) => {
          onReason(event.target.value);
        }}
      />
    </Form.Item>
  );
}

/** The waiting requests and the "close anyway" choice with its reason (AC34). */
function PendingList({
  pending,
  force,
  reason,
  onForce,
  onReason,
}: {
  pending: PendingRequest[];
  force: boolean;
  reason: string;
  onForce: (value: boolean) => void;
  onReason: (value: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Alert
        className="mb-3"
        type="warning"
        showIcon
        title={t('attendance.errors.pendingRequests', { count: pending.length })}
      />
      <List
        size="small"
        bordered
        className="mb-3"
        dataSource={pending}
        renderItem={(item) => (
          <List.Item key={item.requestId}>
            {item.submitterName} — {item.typeName} ({dates(item)})
          </List.Item>
        )}
      />
      <Checkbox
        checked={force}
        onChange={(event) => {
          onForce(event.target.checked);
        }}
      >
        {t('attendance.timesheet.close.force')}
      </Checkbox>
      {force && <ForceReason reason={reason} onReason={onReason} />}
    </>
  );
}

/**
 * Closes the month (AC34): the backend computes it a last time and takes the ticked leave; while requests still wait it
 * lists them, and HR may close anyway with a reason.
 */
export function CloseModal({ companyId, month, label, onClose }: MonthModalProps): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const close = useCloseTimesheet();
  const [force, setForce] = useState(false);
  const [reason, setReason] = useState('');
  const pending = pendingOf(close.error);
  const blocked = force && reason.trim() === '';

  const submit = (): void => {
    if (close.isPending || blocked) {
      return;
    }
    const input = force
      ? { companyId, month, force: true, reason: reason.trim() }
      : { companyId, month };
    close.mutate(input, {
      onSuccess: () => {
        notify.success('attendance.timesheet.done.closed', { month: label });
        onClose();
      },
    });
  };

  return (
    <Modal
      open
      title={t('attendance.timesheet.close.title', { month: label })}
      okText={t('attendance.timesheet.close.confirm')}
      cancelText={t('attendance.timesheet.cancel')}
      okButtonProps={{ loading: close.isPending, disabled: blocked }}
      onOk={submit}
      onCancel={onClose}
    >
      <Typography.Paragraph>{t('attendance.timesheet.close.description')}</Typography.Paragraph>
      {pending.length > 0 ? (
        <PendingList
          pending={pending}
          force={force}
          reason={reason}
          onForce={setForce}
          onReason={setReason}
        />
      ) : (
        <ErrorAlert error={close.error} />
      )}
    </Modal>
  );
}

/** Reopens a closed month with a reason (AC3); the leave taken at close goes back. */
export function ReopenModal({ companyId, month, label, onClose }: MonthModalProps): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const reopen = useReopenTimesheet();
  const [form] = Form.useForm<{ reason: string }>();

  const submit = (values: { reason: string }): void => {
    if (reopen.isPending) {
      return;
    }
    reopen.mutate(
      { companyId, month, reason: values.reason.trim() },
      {
        onSuccess: () => {
          notify.success('attendance.timesheet.done.reopened', { month: label });
          onClose();
        },
      },
    );
  };

  return (
    <Modal
      open
      title={t('attendance.timesheet.reopen.title', { month: label })}
      okText={t('attendance.timesheet.reopen.confirm')}
      cancelText={t('attendance.timesheet.cancel')}
      okButtonProps={{ loading: reopen.isPending, danger: true }}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
    >
      <ErrorAlert error={reopen.error} />
      <Typography.Paragraph>{t('attendance.timesheet.reopen.description')}</Typography.Paragraph>
      <Form form={form} layout="vertical" onFinish={submit}>
        <Form.Item
          name="reason"
          label={t('attendance.timesheet.reopen.reason')}
          rules={[{ required: true, whitespace: true }, { max: 500 }]}
        >
          <Input.TextArea rows={3} maxLength={500} />
        </Form.Item>
      </Form>
    </Modal>
  );
}
