import { StyleProvider } from '@ant-design/cssinjs';
import { type QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntApp, ConfigProvider } from 'antd';
import viVN from 'antd/locale/vi_VN';
import { useMemo, useSyncExternalStore, type ReactElement, type ReactNode } from 'react';
import { createAppQueryClient } from '../shared/api/queryDefaults';
import '../shared/i18n';
import { buildTheme } from '../shared/ui/theme';
import { darkTokens, tokens } from '../shared/ui/tokens';
import { ColorModeContext, useColorModeState } from './colorMode';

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
const defaultQueryClient = createAppQueryClient();

interface AppProvidersProps {
  children: ReactNode;
  /** Tests pass their own client (e.g. without retries). */
  queryClient?: QueryClient;
}

/**
 * Theme (tokens → Ant Design + CSS variables for Tailwind) in the user's colour mode, Vietnamese locale, i18n and
 * server state.
 */
export function AppProviders({
  children,
  queryClient = defaultQueryClient,
}: AppProvidersProps): ReactElement {
  const reducedMotion = useReducedMotion();
  const colorMode = useColorModeState();
  const dark = colorMode.mode === 'dark';
  const theme = useMemo(
    () => buildTheme(dark ? darkTokens : tokens, { dark, reducedMotion }),
    [dark, reducedMotion],
  );
  return (
    <ColorModeContext value={colorMode}>
      <StyleProvider layer>
        <ConfigProvider theme={theme} locale={viVN}>
          <AntApp>
            <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
          </AntApp>
        </ConfigProvider>
      </StyleProvider>
    </ColorModeContext>
  );
}
