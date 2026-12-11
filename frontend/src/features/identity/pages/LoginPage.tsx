import { Alert, Button, Card, Form, Input } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { useLogin, type LoginError } from '../api/useAuth';
import { paths } from '../../../shared/paths';

interface LoginForm {
  email: string;
  password: string;
}

const ERROR_KEYS: Partial<Record<string, string>> = {
  IDENTITY_BAD_CREDENTIALS: 'identity.login.badCredentials',
  IDENTITY_ACCOUNT_LOCKED: 'identity.login.locked',
};

function errorKey(error: LoginError): string {
  return (error.code && ERROR_KEYS[error.code]) ?? 'identity.login.failed';
}

/** Login screen (US-10): e-mail + password; same message for wrong e-mail or password (AC2). */
export function LoginPage(): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const login = useLogin();

  const onFinish = (values: LoginForm): void => {
    login.mutate(values, {
      onSuccess: () => {
        void navigate(paths.home, { replace: true });
      },
    });
  };

  return (
    <main className="flex min-h-screen items-center justify-center bg-bg p-4">
      <Card className="w-full max-w-sm">
        <h1 className="mb-6 text-center text-2xl font-semibold text-text">
          {t('identity.login.title')}
        </h1>
        {login.error && (
          <Alert className="mb-4" type="error" showIcon title={t(errorKey(login.error))} />
        )}
        <Form<LoginForm> layout="vertical" requiredMark={false} onFinish={onFinish}>
          <Form.Item
            label={t('identity.login.email')}
            name="email"
            rules={[
              { required: true, message: t('identity.login.emailRequired') },
              { type: 'email', message: t('identity.login.emailInvalid') },
            ]}
          >
            <Input type="email" autoComplete="username" autoFocus />
          </Form.Item>
          <Form.Item
            label={t('identity.login.password')}
            name="password"
            rules={[{ required: true, message: t('identity.login.passwordRequired') }]}
          >
            <Input.Password autoComplete="current-password" />
          </Form.Item>
          <Button type="primary" htmlType="submit" block loading={login.isPending}>
            {t('identity.login.submit')}
          </Button>
        </Form>
        <div className="mt-4 text-center">
          {/* Password reset arrives with TASK-023. */}
          <Button type="link" disabled>
            {t('identity.login.forgot')}
          </Button>
        </div>
      </Card>
    </main>
  );
}
