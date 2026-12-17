import { theme as antTheme } from 'antd';
import { describe, expect, it } from 'vitest';
import { buildTheme } from '../theme';
import { darkTokens, tokens } from '../tokens';

/** WCAG 2.1 contrast ratio of two #RRGGBB colours. */
function contrast(a: string, b: string): number {
  const luminance = (hex: string): number => {
    const [r = 0, g = 0, bl = 0] = [1, 3, 5].map((i) => {
      const c = Number.parseInt(hex.slice(i, i + 2), 16) / 255;
      return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
    });
    return 0.2126 * r + 0.7152 * g + 0.0722 * bl;
  };
  const [light, dark] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return ((light ?? 0) + 0.05) / ((dark ?? 0) + 0.05);
}

describe('buildTheme', () => {
  it('uses token colours', () => {
    const theme = buildTheme(tokens);

    expect(theme.token?.colorPrimary).toBe(tokens.color.primary);
    expect(theme.token?.colorError).toBe(tokens.color.danger);
    expect(theme.token?.borderRadius).toBe(tokens.radius);
    expect(theme.cssVar).toEqual({ prefix: 'ant' });
  });

  it('follows a changed primary colour', () => {
    const theme = buildTheme({ ...tokens, color: { ...tokens.color, primary: '#123456' } });

    expect(theme.token?.colorPrimary).toBe('#123456');
  });

  it('turns animations off when the OS asks for reduced motion', () => {
    expect(buildTheme(tokens).token?.motion).toBe(true);
    expect(buildTheme(tokens, { reducedMotion: true }).token?.motion).toBe(false);
  });

  it('uses the dark algorithm and dark tokens in dark mode', () => {
    const dark = buildTheme(darkTokens, { dark: true });

    expect(dark.algorithm).toBe(antTheme.darkAlgorithm);
    expect(dark.token?.colorBgContainer).toBe('#161B22');
    expect(buildTheme(tokens).algorithm).toBe(antTheme.defaultAlgorithm);
  });

  it('the selected menu item is white on primary in both modes', () => {
    for (const theme of [buildTheme(tokens), buildTheme(darkTokens, { dark: true })]) {
      expect(theme.components?.Menu?.itemSelectedBg).toBe('#1F6FEB');
      expect(theme.components?.Menu?.itemSelectedColor).toBe('#FFFFFF');
      // the group of the selected item keeps readable text on the menu background
      expect(theme.components?.Menu?.subMenuItemSelectedColor).toBe(theme.token?.colorText);
    }
  });

  it('the active page number and the selected tab are readable text in both modes', () => {
    for (const [t, dark] of [
      [tokens, false],
      [darkTokens, true],
    ] as const) {
      const components = buildTheme(t, { dark }).components;
      for (const color of [
        components?.Pagination?.itemActiveColor,
        components?.Tabs?.itemSelectedColor,
      ]) {
        expect(color).toBe(t.color.link);
        expect(contrast(color ?? '', t.color.surface)).toBeGreaterThanOrEqual(4.5);
      }
    }
  });

  it('chart palette colours pass WCAG AA contrast on surface in both light and dark modes', () => {
    for (const t of [tokens, darkTokens]) {
      const swatches = [
        t.chart.primary,
        t.chart.info,
        t.chart.success,
        t.chart.warning,
        t.chart.danger,
        t.chart.accent,
        t.chart.teal,
        t.chart.neutral,
        ...t.chart.series,
      ];
      for (const hex of swatches) {
        expect(contrast(hex, t.color.surface)).toBeGreaterThanOrEqual(4.5);
      }
    }
  });
});
