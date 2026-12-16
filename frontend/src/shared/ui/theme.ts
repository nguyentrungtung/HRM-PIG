import { theme, type ThemeConfig } from 'antd';
import type { DesignTokens } from './tokens';

export interface ThemeOptions {
  /** Dark mode: pass the dark tokens too (TASK-053 AC12). */
  dark?: boolean;
  /** The OS "reduce motion" setting: turns Ant's animations off (TASK-052 AC7). */
  reducedMotion?: boolean;
}

/** Ant Design theme generated from the design tokens; CSS variables (prefix `ant`) are reused by Tailwind. */
export function buildTheme(
  t: DesignTokens,
  { dark = false, reducedMotion = false }: ThemeOptions = {},
): ThemeConfig {
  return {
    cssVar: { prefix: 'ant' },
    algorithm: dark ? theme.darkAlgorithm : theme.defaultAlgorithm,
    token: {
      motion: !reducedMotion,
      colorPrimary: t.color.primary,
      colorError: t.color.danger,
      colorSuccess: t.color.success,
      colorWarning: t.color.warning,
      colorInfo: t.color.info,
      colorLink: t.color.link,
      colorBgLayout: t.color.bg,
      colorBgContainer: t.color.surface,
      colorBorder: t.color.border,
      colorText: t.color.text,
      colorTextSecondary: t.color.textMuted,
      colorTextDescription: t.color.textMuted,
      colorTextPlaceholder: t.color.textMuted,
      fontFamily: t.fontFamily,
      fontSize: t.fontSize,
      borderRadius: t.radius,
    },
    components: {
      Button: {
        dangerColor: t.color.onDanger,
      },
      // Ant's default description label grey is #7f8285 (4.47:1 on #161B22) in dark mode
      Descriptions: {
        labelColor: t.color.textMuted,
      },
      // Ant's default breadcrumb grey fails WCAG AA contrast on the page background (TASK-051 AC12)
      Breadcrumb: {
        itemColor: t.color.textMuted,
        linkColor: t.color.textMuted,
        separatorColor: t.color.textMuted,
        linkHoverColor: t.color.primary,
        lastItemColor: t.color.text,
      },
      // as text, Ant's derived dark primary is too dim on the surface (3.65:1): the active page number and the selected
      // tab use the link colour, which passes WCAG AA in both modes; fills keep the primary
      Pagination: {
        itemActiveColor: t.color.link,
        itemActiveColorHover: t.color.link,
      },
      Tabs: {
        itemSelectedColor: t.color.link,
        itemActiveColor: t.color.link,
      },
      // the selected item must stand out (TASK-053 AC14): white on the light primary (4.6:1) in both modes, plus a bar
      // on its left (tailwind.css); its group title keeps the normal text colour
      Menu: {
        itemSelectedBg: t.color.selected,
        itemSelectedColor: t.color.onPrimary,
        subMenuItemSelectedColor: t.color.text,
      },
    },
  };
}
