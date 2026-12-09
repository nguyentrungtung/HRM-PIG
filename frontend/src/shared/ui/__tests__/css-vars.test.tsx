import { render } from '@testing-library/react';
import { Button } from 'antd';
import { describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { tokens } from '../tokens';

describe('AppProviders', () => {
  it('emits ant css variables from tokens', () => {
    const { container } = render(
      <AppProviders>
        <Button type="primary">OK</Button>
      </AppProviders>,
    );
    const css = Array.from(document.querySelectorAll('style'))
      .map((s) => s.textContent)
      .join('\n')
      .toLowerCase();

    // the whole page sits inside Ant's App root, so Tailwind classes anywhere can read the variables
    expect(container.firstElementChild?.className).toMatch(/css-var-/);
    expect(css).toContain(`--ant-color-primary:${tokens.color.primary.toLowerCase()}`);
  });
});
