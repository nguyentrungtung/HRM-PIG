import { Alert, Button, Card, Empty, Form, Input, Skeleton, Table, Tag } from 'antd';
import type { TableColumnsType } from 'antd';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT, TIME_FORMAT } from '../../../shared/ui/dates';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useChangePassword,
  useEndSession,
  useMySessions,
  type SecurityError,
  type Session,
} from '../api/useSecurity';

interface PasswordForm {
  currentPassword: string;
  newPassword: string;
  confirm: string;
}

const WHEN = `${DATE_FORMAT} ${TIME_FORMAT}`;

/** The field a refusal belongs to and its message key (BR-39). */
function refusal(error: SecurityError | null): { field: keyof PasswordForm; key: string } | null {
  if (!error) {
    return null;
  }
  if (error.code === 'IDENTITY_WRONG_PASSWORD') {
    return { field: 'currentPassword', key: 'identity.security.wrongPassword' };
  }
  if (error.code === 'IDENTITY_WEAK_PASSWORD') {
    return { field: 'newPassword', key: `identity.security.weak.${error.reason ?? 'COMMON'}` };
  }
  if (error.code === 'IDENTITY_ACCOUNT_LOCKED') {
    return { field: 'currentPassword', key: 'identity.login.locked' };
  }
  return null;
}

type FieldError = (field: keyof PasswordForm) => { validateStatus?: 'error'; help?: string };

/** Current, new and repeated password, each showing the server's refusal when it is about it. */
function PasswordFields({ fieldError }: { fieldError: FieldError }): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        label={t('identity.security.current')}
        name="currentPassword"
        rules={[{ required: true, message: t('identity.login.passwordRequired') }]}
        {...fieldError('currentPassword')}
      >
        <Input.Password autoComplete="current-password" />
      </Form.Item>
      <Form.Item
        label={t('identity.activate.password')}
        name="newPassword"
        extra={t('identity.security.rule')}
        rules={[{ required: true, min: 10, max: 128, message: t('identity.activate.length') }]}
        {...fieldError('newPassword')}
      >
        <Input.Password autoComplete="new-password" />
      </Form.Item>
      <Form.Item
        label={t('identity.activate.confirm')}
        name="confirm"
        dependencies={['newPassword']}
        rules={[
          ({ getFieldValue }) => ({
            validator: (_, value) =>
              value === getFieldValue('newPassword')
                ? Promise.resolve()
                : Promise.reject(new Error(t('identity.activate.mismatch'))),
          }),
        ]}
      >
        <Input.Password autoComplete="new-password" />
      </Form.Item>
    </>
  );
}

/** Change my password: current, new, again (BR-39, TASK-023 AC1, AC2, AC9). */
function ChangePasswordCard(): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const change = useChangePassword();
  const [form] = Form.useForm<PasswordForm>();
  const refused = refusal(change.error);
  const fieldError: FieldError = (field) =>
    refused?.field === field ? { validateStatus: 'error', help: t(refused.key) } : {};
  return (
    <Card title={t('identity.security.password')} className="mb-4">
      {change.isError && !refused && (
        <Alert className="mb-4" type="error" showIcon title={t('identity.security.failed')} />
      )}
      <Form<PasswordForm>
        form={form}
        layout="vertical"
        requiredMark={false}
        className="max-w-sm"
        onValuesChange={() => {
          if (change.isError) change.reset();
        }}
        onFinish={({ currentPassword, newPassword }) => {
          change.mutate(
            { currentPassword, newPassword },
            {
              onSuccess: () => {
                form.resetFields();
                notify.success('identity.security.changed');
              },
            },
          );
        }}
      >
        <PasswordFields fieldError={fieldError} />
        <Button type="primary" htmlType="submit" loading={change.isPending}>
          {t('identity.security.save')}
        </Button>
      </Form>
    </Card>
  );
}

function sessionColumns(
  t: TFunction,
  end: (session: Session) => void,
  ending: string | undefined,
): TableColumnsType<Session> {
  return [
    {
      title: t('identity.security.browser'),
      key: 'browser',
      render: (_: unknown, s: Session) => (
        <span>
          {t('identity.security.browserOn', { browser: s.browser, os: s.os })}
          {s.current && (
            <Tag color="blue" className="ml-2">
              {t('identity.security.thisSession')}
            </Tag>
          )}
        </span>
      ),
    },
    { title: 'IP', dataIndex: 'ip' },
    {
      title: t('identity.security.signedIn'),
      dataIndex: 'createdAt',
      render: (value: string) => dayjs(value).format(WHEN),
    },
    {
      title: t('identity.security.lastActive'),
      dataIndex: 'lastAccessedAt',
      render: (value: string) => dayjs(value).format(WHEN),
    },
    {
      title: t('access.actions.title'),
      key: 'actions',
      render: (_: unknown, s: Session) =>
        s.current ? null : (
          <Button
            size="small"
            danger
            loading={ending === s.handle}
            onClick={() => {
              end(s);
            }}
          >
            {t('identity.logout')}
          </Button>
        ),
    },
  ];
}

/** My open sessions; log out any but this one (BR-40, TASK-023 AC4, AC13). */
function SessionsCard(): ReactElement {
  const { t } = useTranslation();
  const confirm = useConfirm();
  const notify = useNotify();
  const sessions = useMySessions();
  const endSession = useEndSession();
  const end = (session: Session): void => {
    confirm({
      title: t('identity.security.endConfirm', { browser: session.browser, ip: session.ip }),
      description: t('identity.security.endDescription'),
      confirmText: t('identity.logout'),
      onConfirm: async () => {
        await endSession.mutateAsync(session.handle);
        notify.success('identity.security.ended');
      },
    });
  };
  let body: ReactElement;
  if (sessions.isLoading) {
    body = <Skeleton active paragraph={{ rows: 3 }} />;
  } else if (sessions.isError) {
    body = (
      <Alert
        type="error"
        showIcon
        title={t('identity.security.loadFailed')}
        action={
          <Button size="small" onClick={() => void sessions.refetch()}>
            {t('identity.security.retry')}
          </Button>
        }
      />
    );
  } else if (!sessions.data?.length) {
    body = <Empty description={t('identity.security.noSessions')} />;
  } else {
    body = (
      <Table<Session>
        rowKey="handle"
        size="small"
        pagination={false}
        dataSource={sessions.data}
        columns={sessionColumns(t, end, endSession.isPending ? endSession.variables : undefined)}
        scroll={{ x: 'max-content' }}
      />
    );
  }
  return (
    <Card title={t('identity.security.sessions')}>
      <p className="mb-4 text-text-muted">{t('identity.security.sessionsHint')}</p>
      {endSession.isError && (
        <Alert className="mb-4" type="error" showIcon title={t('identity.security.endFailed')} />
      )}
      {body}
    </Card>
  );
}

/** "Bảo mật tài khoản": change my password and manage my sessions (US-49, TASK-023). */
export function SecurityPage(): ReactElement {
  const { t } = useTranslation();
  return (
    <section>
      <h1 className="mb-4 text-xl font-semibold">{t('identity.security.title')}</h1>
      <ChangePasswordCard />
      <SessionsCard />
    </section>
  );
}
