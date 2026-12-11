import {
  createContext,
  useContext,
  useEffect,
  useMemo,
  useState,
  useSyncExternalStore,
} from 'react';

export type ColorMode = 'light' | 'dark';

/** Kept in localStorage like the sidebar state (`layout:sider-collapsed`). */
const KEY = 'layout:color-mode';
const OS_DARK = '(prefers-color-scheme: dark)';

function watchOsScheme(onChange: () => void): () => void {
  const query = window.matchMedia(OS_DARK);
  query.addEventListener('change', onChange);
  return () => {
    query.removeEventListener('change', onChange);
  };
}

function stored(): ColorMode | undefined {
  try {
    const value = window.localStorage.getItem(KEY);
    return value === 'light' || value === 'dark' ? value : undefined;
  } catch {
    return undefined; // storage blocked: follow the OS
  }
}

function remember(mode: ColorMode): void {
  try {
    window.localStorage.setItem(KEY, mode);
  } catch {
    // storage blocked: the choice lasts until the page is reloaded
  }
}

export interface ColorModeState {
  mode: ColorMode;
  toggle: () => void;
}

/**
 * The colour mode (TASK-053 AC12): the user's last choice, otherwise the OS setting, followed live until the user chooses.
 * Also sets `color-scheme` on <html> so scrollbars and form controls match.
 */
export function useColorModeState(): ColorModeState {
  const osDark = useSyncExternalStore(watchOsScheme, () => window.matchMedia(OS_DARK).matches);
  const [chosen, setChosen] = useState(stored);
  const mode: ColorMode = chosen ?? (osDark ? 'dark' : 'light');
  useEffect(() => {
    document.documentElement.style.colorScheme = mode;
  }, [mode]);
  // one object per mode: the whole app reads it through context
  return useMemo(
    () => ({
      mode,
      toggle: () => {
        const next = mode === 'dark' ? 'light' : 'dark';
        remember(next);
        setChosen(next);
      },
    }),
    [mode],
  );
}

export const ColorModeContext = createContext<ColorModeState>({
  mode: 'light',
  toggle: () => undefined,
});

export function useColorMode(): ColorModeState {
  return useContext(ColorModeContext);
}
