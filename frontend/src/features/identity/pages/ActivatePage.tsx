import { Alert, Button, Card, Form, Input, Result } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router';
import { useActivate } from '../api/useAuth';

interface ActivateForm {
  password: string;
  confirm: string;
}

function Activated(): ReactElement {
  const { t } = useTranslation();
  return (
    <main className="flex min-h-screen items-center justify-center bg-bg p-4">
      <Result
        status="success"
        title={t('identity.activate.done')}
        extra={<Link to="/dang-nhap">{t('identity.activate.toLogin')}</Link>}
      />
    </main>
  );
}

/** Public page of the activation link (US-09 AC1): the invited person chooses a password. */
export function ActivatePage(): ReactElement {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const activate = useActivate();

  if (activate.isSuccess) {
    return <Activated />;
  }
  return (
    <main className="flex min-h-screen items-center justify-center bg-bg p-4">
      <Card className="w-full max-w-sm">
        <h1 className="mb-6 text-center text-2xl font-semibold text-text">
          {t('identity.activate.title')}
        </h1>
        {(activate.isError || !token) && (
          <Alert className="mb-4" type="error" showIcon title={t('identity.activate.invalid')} />
        )}
        <Form<ActivateForm>
          layout="vertical"
          requiredMark={false}
          onFinish={({ password }) => {
            activate.mutate({ token, password });
          }}
        >
          <Form.Item
            label={t('identity.activate.password')}
            name="password"
            rules={[{ required: true, min: 10, max: 128, message: t('identity.activate.length') }]}
          >
            <Input.Password autoComplete="new-password" autoFocus />
          </Form.Item>
          <Form.Item
            label={t('identity.activate.confirm')}
            name="confirm"
            dependencies={['password']}
            rules={[
              ({ getFieldValue }) => ({
                validator: (_, value) =>
                  value === getFieldValue('password')
                    ? Promise.resolve()
                    : Promise.reject(new Error(t('identity.activate.mismatch'))),
              }),
            ]}
          >
            <Input.Password autoComplete="new-password" />
          </Form.Item>
          <Button
            type="primary"
            htmlType="submit"
            block
            disabled={!token}
            loading={activate.isPending}
          >
            {t('identity.activate.submit')}
          </Button>
        </Form>
      </Card>
    </main>
  );
}
