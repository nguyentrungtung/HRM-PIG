import type { ThemeConfig } from 'antd';
import type { DesignTokens } from './tokens';

/**
 * Ant Design theme generated from the design tokens; CSS variables (prefix `ant`) are reused by Tailwind.
 * `reducedMotion` (the OS "reduce motion" setting) turns Ant's animations off (TASK-052 AC7).
 */
export function buildTheme(t: DesignTokens, reducedMotion = false): ThemeConfig {
  return {
    cssVar: { prefix: 'ant' },
    token: {
      motion: !reducedMotion,
      colorPrimary: t.color.primary,
      colorError: t.color.danger,
      colorSuccess: t.color.success,
      colorWarning: t.color.warning,
      colorInfo: t.color.info,
      colorBgLayout: t.color.bg,
      colorBgContainer: t.color.surface,
      colorBorder: t.color.border,
      colorText: t.color.text,
      colorTextSecondary: t.color.textMuted,
      fontFamily: t.fontFamily,
      fontSize: t.fontSize,
      borderRadius: t.radius,
    },
    components: {
      // Ant's default breadcrumb grey fails WCAG AA contrast on the page background (TASK-051 AC12)
      Breadcrumb: {
        itemColor: t.color.textMuted,
        linkColor: t.color.textMuted,
        separatorColor: t.color.textMuted,
        linkHoverColor: t.color.primary,
        lastItemColor: t.color.text,
      },
      // primary text on Ant's light-blue selected background is 4.26:1 — below AA; the background still marks the item
      Menu: {
        itemSelectedColor: t.color.text,
      },
    },
  };
}
