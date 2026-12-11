import { StyleProvider } from '@ant-design/cssinjs';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntApp, ConfigProvider } from 'antd';
import viVN from 'antd/locale/vi_VN';
import { useMemo, useSyncExternalStore, type ReactElement, type ReactNode } from 'react';
import '../shared/i18n';
import { buildTheme } from '../shared/ui/theme';
import { tokens } from '../shared/ui/tokens';

const REDUCED_MOTION = '(prefers-reduced-motion: reduce)';

function watchReducedMotion(onChange: () => void): () => void {
  const query = window.matchMedia(REDUCED_MOTION);
  query.addEventListener('change', onChange);
  return () => {
    query.removeEventListener('change', onChange);
  };
}

/** The OS "reduce motion" setting, followed live (TASK-052 AC7). */
function useReducedMotion(): boolean {
  return useSyncExternalStore(watchReducedMotion, () => window.matchMedia(REDUCED_MOTION).matches);
}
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
  const reducedMotion = useReducedMotion();
  const theme = useMemo(() => buildTheme(tokens, reducedMotion), [reducedMotion]);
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
