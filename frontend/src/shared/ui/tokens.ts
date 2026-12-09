/**
 * Design tokens — the ONLY source of colours, type, spacing and radius (ADR-0012, ui-design-system.md §2).
 * Ant Design reads them through buildTheme(); Tailwind reads the CSS variables Ant Design emits from them.
 */
export interface DesignTokens {
  color: {
    primary: string;
    danger: string;
    success: string;
    warning: string;
    info: string;
    bg: string;
    surface: string;
    border: string;
    text: string;
    textMuted: string;
  };
  fontFamily: string;
  fontSize: number;
  radius: number;
}

export const tokens: DesignTokens = {
  color: {
    primary: '#1F6FEB',
    danger: '#D1242F',
    success: '#1A7F37',
    warning: '#9A6700',
    info: '#0969DA',
    bg: '#F6F8FA',
    surface: '#FFFFFF',
    border: '#D0D7DE',
    text: '#1F2328',
    textMuted: '#59636E',
  },
  fontFamily: '"Be Vietnam Pro", system-ui, -apple-system, "Segoe UI", Roboto, sans-serif',
  fontSize: 14,
  radius: 6,
};
