import 'dayjs/locale/vi';
import dayjs from 'dayjs';
import i18n, { type BackendModule } from 'i18next';
import { initReactI18next } from 'react-i18next';
import { vi } from './vi';

export type AppLanguage = 'vi' | 'en';

const lazyLocaleBackend: BackendModule = {
  type: 'backend',
  callbackApi: true,
  init: () => undefined,
  read: (language, _namespace, callback) => {
    if (language !== 'en') {
      callback(null, {});
      return;
    }
    void import('./en').then(
      (mod) => {
        callback(null, mod.en);
      },
      (err: unknown) => {
        callback(err instanceof Error ? err : new Error(String(err)), null);
      },
    );
  },
};

dayjs.locale('vi');
i18n.on('languageChanged', (lng) => {
  dayjs.locale(lng === 'en' ? 'en' : 'vi');
});

void i18n
  .use(lazyLocaleBackend)
  .use(initReactI18next)
  .init({
    lng: 'vi',
    fallbackLng: 'vi',
    partialBundledLanguages: true,
    resources: { vi: { translation: vi } },
    interpolation: { escapeValue: false },
    react: { useSuspense: false },
  });

/** Switches the UI language, loading the English message catalog dynamically on first use. */
export async function setLanguage(lng: AppLanguage): Promise<void> {
  await i18n.changeLanguage(lng);
}

export { i18n };
