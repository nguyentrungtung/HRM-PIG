import { StyleProvider } from '@ant-design/cssinjs';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntApp, ConfigProvider } from 'antd';
import viVN from 'antd/locale/vi_VN';
import type { ReactElement, ReactNode } from 'react';
import '../shared/i18n';
import { buildTheme } from '../shared/ui/theme';
import { tokens } from '../shared/ui/tokens';

const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
const theme = buildTheme(tokens, reducedMotion);
const defaultQueryClient = new QueryClient();

interface AppProvidersProps {
  children: ReactNode;
  /** Tests pass their own client (e.g. without retries). */
  queryClient?: QueryClient;
}

/** Theme (tokens → Ant Design + CSS variables for Tailwind), Vietnamese locale, i18n and server state. */
export function AppProviders({
  children,
  queryClient = defaultQueryClient,
}: AppProvidersProps): ReactElement {
  return (
    <StyleProvider layer>
      <ConfigProvider theme={theme} locale={viVN}>
        <AntApp>
          <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
        </AntApp>
      </ConfigProvider>
    </StyleProvider>
  );
}
