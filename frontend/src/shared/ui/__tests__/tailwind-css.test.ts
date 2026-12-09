import { describe, expect, it } from 'vitest';
import css from '../tailwind.css?raw';

describe('tailwind.css', () => {
  it('maps colours to ant variables', () => {
    expect(css).toContain('@layer theme, base, antd, components, utilities;');
    expect(css).toContain('--color-primary: var(--ant-color-primary);');
    expect(css).toContain('--color-danger: var(--ant-color-error);');
    expect(css).not.toMatch(/#[0-9a-fA-F]{3,8}\b/);
  });
});
