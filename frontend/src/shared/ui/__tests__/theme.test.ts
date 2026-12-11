import { theme as antTheme } from 'antd';
import { describe, expect, it } from 'vitest';
import { buildTheme } from '../theme';
import { darkTokens, tokens } from '../tokens';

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
});
