import { StyleProvider } from '@ant-design/cssinjs';
import { App as AntApp, ConfigProvider } from 'antd';
import viVN from 'antd/locale/vi_VN';
import type { ReactElement, ReactNode } from 'react';
import '../shared/i18n';
import { buildTheme } from '../shared/ui/theme';
import { tokens } from '../shared/ui/tokens';

const theme = buildTheme(tokens);

/** Theme (tokens → Ant Design + CSS variables for Tailwind), Vietnamese locale and i18n. */
export function AppProviders({ children }: { children: ReactNode }): ReactElement {
  return (
    <StyleProvider layer>
      <ConfigProvider theme={theme} locale={viVN}>
        <AntApp>{children}</AntApp>
      </ConfigProvider>
    </StyleProvider>
  );
}
