import type { ThemeConfig } from 'antd';
import type { DesignTokens } from './tokens';

/** Ant Design theme generated from the design tokens; CSS variables (prefix `ant`) are reused by Tailwind. */
export function buildTheme(t: DesignTokens): ThemeConfig {
  return {
    cssVar: { prefix: 'ant' },
    token: {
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
  };
}
