import { Alert, Button, Card, Descriptions, Empty, Form, Input, Skeleton } from 'antd';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import { useEffect, useRef, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { errorKey } from '../api/errors';
import { useReidentifyEmployee, type ReidentifyResponse } from '../api/useReidentify';

interface LookupValues {
  pseudonym: string;
  reason: string;
}

interface RevealedIdentity {
  record: ReidentifyResponse;
  expiresAtMs: number;
}

function formatCountdown(remainingSeconds: number): string {
  const safe = Math.max(0, remainingSeconds);
  const mins = String(Math.floor(safe / 60)).padStart(2, '0');
  const secs = String(safe % 60).padStart(2, '0');
  return `${mins}:${secs}`;
}

function renderEmergencyContact(record: ReidentifyResponse): string {
  const ec = record.emergencyContact;
  if (!ec) {
    return '—';
  }
  const parts = [ec.name, ec.relation, ec.phone].filter((part): part is string => Boolean(part));
  return parts.length > 0 ? parts.join(' · ') : '—';
}

function buildIdentityItems(t: TFunction, record: ReidentifyResponse) {
  const birth = record.dateOfBirth ? dayjs(record.dateOfBirth).format('DD/MM/YYYY') : '—';
  const dependentsText =
    record.dependents.length > 0
      ? record.dependents.map((d) => `${d.fullName} (${d.relation})`).join(', ')
      : '—';
  return [
    { key: 'fullName', label: t('employee.fields.fullName'), children: record.fullName },
    { key: 'code', label: t('employee.fields.code'), children: record.code },
    { key: 'pseudonym', label: t('employee.reidentify.pseudonym'), children: record.pseudonym },
    { key: 'dateOfBirth', label: t('employee.fields.dateOfBirth'), children: birth },
    { key: 'nationalId', label: t('employee.fields.nationalId'), children: record.nationalId },
    { key: 'phone', label: t('employee.fields.phone'), children: record.phone },
    { key: 'email', label: t('employee.fields.email'), children: record.email },
    { key: 'address', label: t('employee.fields.address'), children: record.address ?? '—' },
    { key: 'taxCode', label: t('employee.fields.taxCode'), children: record.taxCode ?? '—' },
    {
      key: 'socialInsuranceNo',
      label: t('employee.fields.socialInsuranceNo'),
      children: record.socialInsuranceNo ?? '—',
    },
    {
      key: 'bankAccount',
      label: t('employee.fields.bankAccount'),
      children: record.bankAccount ? `${record.bankAccount} (${record.bankName ?? ''})` : '—',
    },
    {
      key: 'emergencyContact',
      label: t('employee.reidentify.emergencyContact'),
      children: renderEmergencyContact(record),
    },
    { key: 'dependents', label: t('employee.reidentify.dependents'), children: dependentsText },
  ];
}

function ReidentifyFormCard({
  loading,
  onSubmit,
}: {
  loading: boolean;
  onSubmit: (values: LookupValues) => Promise<void>;
}): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<LookupValues>();
  return (
    <Card>
      <Form
        form={form}
        layout="vertical"
        onFinish={(values) => {
          void onSubmit(values);
        }}
      >
        <Form.Item
          name="pseudonym"
          label={t('employee.reidentify.pseudonym')}
          rules={[
            {
              required: true,
              whitespace: true,
              message: t('employee.reidentify.pseudonymRequired'),
            },
          ]}
        >
          <Input
            aria-label={t('employee.reidentify.pseudonym')}
            placeholder="PSN-A1B2C3D4E5F6"
            maxLength={64}
          />
        </Form.Item>
        <Form.Item
          name="reason"
          label={t('employee.reidentify.reason')}
          rules={[
            {
              validator: (_, value: unknown) => {
                const trimmed = typeof value === 'string' ? value.trim() : '';
                if (trimmed.length < 10) {
                  return Promise.reject(new Error(t('employee.reidentify.reasonTooShort')));
                }
                return Promise.resolve();
              },
            },
          ]}
        >
          <Input.TextArea aria-label={t('employee.reidentify.reason')} rows={3} maxLength={500} />
        </Form.Item>
        <Button type="primary" htmlType="submit" loading={loading}>
          {t('employee.reidentify.submit')}
        </Button>
      </Form>
    </Card>
  );
}

function RevealedIdentityCard({
  record,
  remainingSeconds,
  onClear,
}: {
  record: ReidentifyResponse;
  remainingSeconds: number;
  onClear: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Card
      title={t('employee.reidentify.resultTitle')}
      extra={
        <div className="flex items-center gap-3">
          <span className="font-mono text-sm font-semibold text-amber-700">
            {t('employee.reidentify.countdown', { time: formatCountdown(remainingSeconds) })}
          </span>
          <Button size="small" onClick={onClear}>
            {t('employee.reidentify.clear')}
          </Button>
        </div>
      }
    >
      <Descriptions bordered column={{ xs: 1, md: 2 }} items={buildIdentityItems(t, record)} />
    </Card>
  );
}

function useAutoClearCountdown() {
  const [revealed, setRevealed] = useState<RevealedIdentity | null>(null);
  const [remainingSeconds, setRemainingSeconds] = useState(0);
  const [expiredNotice, setExpiredNotice] = useState(false);

  useEffect(() => {
    if (!revealed) {
      return undefined;
    }
    const tick = (): void => {
      const left = Math.ceil((revealed.expiresAtMs - Date.now()) / 1000);
      if (left <= 0) {
        setRevealed(null);
        setRemainingSeconds(0);
        setExpiredNotice(true);
        return;
      }
      setRemainingSeconds(left);
    };
    tick();
    const timer = window.setInterval(tick, 1000);
    return () => {
      window.clearInterval(timer);
    };
  }, [revealed]);

  const show = (record: ReidentifyResponse): void => {
    const ttl = record.ttlSeconds > 0 ? record.ttlSeconds : 300;
    setExpiredNotice(false);
    setRemainingSeconds(ttl);
    setRevealed({ record, expiresAtMs: Date.now() + ttl * 1000 });
  };

  const clear = (): void => {
    setRevealed(null);
    setRemainingSeconds(0);
  };

  return { revealed, remainingSeconds, expiredNotice, show, clear };
}

function ReidentifyContent({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const reidentify = useReidentifyEmployee();
  const inFlightRef = useRef(false);
  const timer = useAutoClearCountdown();

  if (!can(me.data, companyId, 'PRIVACY:VIEW')) {
    return <Alert type="error" showIcon title={t('employee.errors.forbidden')} />;
  }

  const submit = async (values: LookupValues): Promise<void> => {
    if (inFlightRef.current) {
      return;
    }
    inFlightRef.current = true;
    try {
      const data = await reidentify.mutateAsync({
        pseudonym: values.pseudonym.trim(),
        reason: values.reason.trim(),
      });
      timer.show(data);
    } catch {
      // handled via reidentify.error Alert
    } finally {
      inFlightRef.current = false;
    }
  };

  return (
    <section className="max-w-3xl space-y-4">
      <h1 className="text-xl font-semibold">{t('employee.reidentify.title')}</h1>
      <Alert type="info" showIcon title={t('employee.reidentify.notice')} />
      {reidentify.error && <Alert type="error" showIcon title={t(errorKey(reidentify.error))} />}
      {timer.expiredNotice && !timer.revealed && (
        <Alert type="warning" showIcon title={t('employee.reidentify.expired')} />
      )}
      <ReidentifyFormCard loading={reidentify.isPending} onSubmit={submit} />
      {timer.revealed && (
        <RevealedIdentityCard
          record={timer.revealed.record}
          remainingSeconds={timer.remainingSeconds}
          onClear={timer.clear}
        />
      )}
    </section>
  );
}

/**
 * Data Admin lookup of a pseudonymized employee's original PII (TASK-073, FR-66).
 * Strictly blocked for SYSTEM_ADMIN, displays for at most 5 minutes with auto-clear, and offers no export.
 */
export function ReidentifyPage(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const { companyId, isPending } = useWorkingCompany();

  if (me.isPending || isPending) {
    return <Skeleton active />;
  }
  if (me.data?.systemAdmin) {
    return <Alert type="error" showIcon title={t('employee.reidentify.sysAdminBlocked')} />;
  }
  if (!companyId) {
    return <Empty />;
  }
  return <ReidentifyContent companyId={companyId} />;
}
