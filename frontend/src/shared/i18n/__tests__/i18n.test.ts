import dayjs from 'dayjs';
import { afterEach, describe, expect, it } from 'vitest';
import { i18n, setLanguage } from '../index';

describe('lazy i18n locale loading', () => {
  afterEach(async () => {
    await setLanguage('vi');
  });

  it('loads English translations lazily on language switch and keeps Vietnamese synchronous', async () => {
    expect(i18n.language).toBe('vi');
    expect(i18n.hasResourceBundle('vi', 'translation')).toBe(true);
    expect(i18n.hasResourceBundle('en', 'translation')).toBe(false);
    expect(i18n.t('layout.home')).toBe('Trang chủ');
    expect(dayjs.locale()).toBe('vi');

    await setLanguage('en');

    expect(i18n.hasResourceBundle('en', 'translation')).toBe(true);
    expect(i18n.t('layout.home')).toBe('Home');
    expect(dayjs.locale()).toBe('en');

    // Calling again uses the already-loaded bundle cleanly.
    await setLanguage('en');
    expect(i18n.t('layout.home')).toBe('Home');

    await setLanguage('vi');
    expect(i18n.t('layout.home')).toBe('Trang chủ');
    expect(dayjs.locale()).toBe('vi');

    // Unsupported language falls back safely to Vietnamese.
    await i18n.changeLanguage('fr');
    expect(i18n.t('layout.home')).toBe('Trang chủ');
  });
});
