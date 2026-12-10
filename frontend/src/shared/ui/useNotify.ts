import { App } from 'antd';
import { useMemo } from 'react';
import { useTranslation } from 'react-i18next';

type Values = Record<string, string | number>;

export interface Notify {
  success: (key: string, values?: Values) => void;
  error: (key: string, values?: Values) => void;
  info: (key: string, values?: Values) => void;
}

/** Short toasts with translated text (i18n key + values); the one way features show a toast (TASK-051 AC9). */
export function useNotify(): Notify {
  const { message } = App.useApp();
  const { t } = useTranslation();
  return useMemo(
    () => ({
      success: (key, values) => {
        void message.success(t(key, values ?? {}));
      },
      error: (key, values) => {
        void message.error(t(key, values ?? {}));
      },
      info: (key, values) => {
        void message.info(t(key, values ?? {}));
      },
    }),
    [message, t],
  );
}
