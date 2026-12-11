import { describe, expect, it } from 'vitest';
import { buildTheme } from '../theme';
import { tokens } from '../tokens';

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
    expect(buildTheme(tokens, true).token?.motion).toBe(false);
  });
});
