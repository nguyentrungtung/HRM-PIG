import { MoonOutlined, SunOutlined } from '@ant-design/icons';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../shared/ui/IconButton';
import { useColorMode } from './colorMode';

/** Header switch between light and dark mode; announced as a toggle (`aria-pressed`) (TASK-053 AC12). */
export function ColorModeButton(): ReactElement {
  const { t } = useTranslation();
  const { mode, toggle } = useColorMode();
  const dark = mode === 'dark';
  return (
    <IconButton
      label={t('layout.darkMode')}
      icon={dark ? <SunOutlined /> : <MoonOutlined />}
      pressed={dark}
      onClick={toggle}
    />
  );
}
