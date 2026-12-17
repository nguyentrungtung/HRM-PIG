/**
 * Design tokens — the ONLY source of colours, type, spacing and radius (ADR-0012, ui-design-system.md §2).
 * Ant Design reads them through buildTheme(); Tailwind reads the CSS variables Ant Design emits from them.
 */
export interface ChartTokens {
  primary: string;
  info: string;
  success: string;
  warning: string;
  danger: string;
  accent: string;
  teal: string;
  neutral: string;
  series: readonly string[];
}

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
    /** Background of the selected menu item: the light primary in both modes (white on it = 4.6:1, TASK-053 AC14). */
    selected: string;
    /** Text in the brand colour (links, app name): readable on bg and surface (≥ 4.5:1) in each mode. */
    link: string;
    /** Text on `selected` / on primary buttons. */
    onPrimary: string;
    /** Text on filled danger buttons (e.g. the confirm "Xoá"). */
    onDanger: string;
  };
  /** Accessible data-visualisation palette (ADR-0025, ≥ 4.5:1 on surface in both light and dark modes). */
  chart: ChartTokens;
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
    selected: '#1F6FEB',
    link: '#0969DA',
    onPrimary: '#FFFFFF',
    onDanger: '#FFFFFF',
  },
  chart: {
    primary: '#1F6FEB',
    info: '#0969DA',
    success: '#1A7F37',
    warning: '#9A6700',
    danger: '#D1242F',
    accent: '#8250DF',
    teal: '#0E7C7B',
    neutral: '#59636E',
    series: ['#1F6FEB', '#8250DF', '#0E7C7B', '#9A6700', '#1A7F37', '#D1242F', '#59636E'],
  },
  fontFamily: '"Be Vietnam Pro", system-ui, -apple-system, "Segoe UI", Roboto, sans-serif',
  fontSize: 14,
  radius: 6,
};

/** Dark mode (ui-design-system.md §2, TASK-053 AC12): same type, spacing and radius; dark colours. */
export const darkTokens: DesignTokens = {
  ...tokens,
  color: {
    // a seed: Ant's dark algorithm turns it into #2B71D5 — white text on it 4.75:1 (#4C8DFF gave 4.1:1)
    primary: '#2F81F7',
    danger: '#FF6B6B',
    success: '#3FB950',
    warning: '#D29922',
    info: '#58A6FF',
    bg: '#0D1117',
    surface: '#161B22',
    border: '#30363D',
    text: '#E6EDF3',
    textMuted: '#9198A1',
    // #4C8DFF with white text is only 3.2:1 — the selected item keeps the light primary
    selected: '#1F6FEB',
    // as text the primary is too dark on the dark surface; Ant turns this into #4E90DC — 5.2:1 on surface
    link: '#58A6FF',
    onPrimary: '#FFFFFF',
    // Ant uses the same red for text and filled buttons in dark mode (#DC5E5E): readable as text on the surface (4.8:1),
    // so the filled button gets dark text (5.2:1) instead of white (3.6:1)
    onDanger: '#0D1117',
  },
  chart: {
    primary: '#58A6FF',
    info: '#38BDF8',
    success: '#3FB950',
    warning: '#D29922',
    danger: '#FF6B6B',
    accent: '#BC8CFF',
    teal: '#39C5CF',
    neutral: '#9198A1',
    series: ['#58A6FF', '#BC8CFF', '#39C5CF', '#D29922', '#3FB950', '#FF6B6B', '#9198A1'],
  },
};
