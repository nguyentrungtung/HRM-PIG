import { useCallback, useState } from 'react';
import type { Viewport } from './useViewport';

const KEY = 'layout:sider-collapsed';

function stored(): boolean | null {
  try {
    const value = window.localStorage.getItem(KEY);
    return value === 'true' ? true : value === 'false' ? false : null;
  } catch {
    return null; // storage blocked: fall back to the viewport default
  }
}

/**
 * Whether the sidebar is collapsed: the user's last choice (kept in localStorage), otherwise collapsed on
 * tablets and open on desktops (TASK-051 AC2, AC3).
 */
export function useSiderCollapsed(viewport: Viewport): [boolean, (collapsed: boolean) => void] {
  const [choice, setChoice] = useState<boolean | null>(stored);
  const choose = useCallback((collapsed: boolean) => {
    try {
      window.localStorage.setItem(KEY, String(collapsed));
    } catch {
      // storage blocked: the choice lasts until the page is reloaded
    }
    setChoice(collapsed);
  }, []);
  return [choice ?? viewport === 'tablet', choose];
}
