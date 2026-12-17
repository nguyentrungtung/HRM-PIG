import { ConfigProvider } from 'antd';
import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { buildTheme } from '../../theme';
import { darkTokens, tokens } from '../../tokens';
import { echarts } from '../echarts';
import { EChart, useChartTheme, type ECOption } from '../index';

function Probe({ onTheme }: { onTheme: (dark: boolean, reduced: boolean) => void }) {
  const ct = useChartTheme();
  onTheme(ct.isDark, ct.reducedMotion);
  return <span data-testid="chart-primary">{ct.chart.primary}</span>;
}

describe('EChart (ADR-0025)', () => {
  it('rendersSvgWithJsdomFallbackRespectsReducedMotionAndDisposes', () => {
    const option: ECOption = {
      xAxis: { type: 'category', data: ['KD', 'KT'] },
      yAxis: { type: 'value' },
      series: [{ type: 'bar', data: [14, 8] }],
    };

    const { container, rerender, unmount } = render(
      <ConfigProvider theme={buildTheme(tokens, { reducedMotion: true })}>
        <EChart option={option} ariaLabel="Biểu đồ thử nghiệm" className="h-56 w-full" />
      </ConfigProvider>,
    );

    const chartBox = screen.getByRole('img', { name: 'Biểu đồ thử nghiệm' });
    expect(chartBox).toBeInTheDocument();
    const svg = container.querySelector('svg');
    expect(svg).toBeInTheDocument();

    // Update to dark theme & new data without duplicating SVG roots
    rerender(
      <ConfigProvider theme={buildTheme(darkTokens, { dark: true, reducedMotion: true })}>
        <EChart
          option={{
            ...option,
            series: [{ type: 'bar', data: [20, 10] }],
          }}
          ariaLabel="Biểu đồ thử nghiệm tối"
          className="h-56 w-full"
        />
      </ConfigProvider>,
    );

    expect(screen.getByRole('img', { name: 'Biểu đồ thử nghiệm tối' })).toBeInTheDocument();
    expect(container.querySelectorAll('svg')).toHaveLength(1);

    // Unmount disposes cleanly without throwing
    expect(() => {
      unmount();
    }).not.toThrow();
  });

  it('resolvesLightAndDarkChartTokensAndReducedMotionFromAntdTheme', () => {
    const seen: { dark: boolean; reduced: boolean }[] = [];
    const onTheme = vi.fn((dark: boolean, reduced: boolean) => {
      seen.push({ dark, reduced });
    });

    const { rerender } = render(
      <ConfigProvider theme={buildTheme(tokens, { dark: false, reducedMotion: true })}>
        <Probe onTheme={onTheme} />
      </ConfigProvider>,
    );
    expect(screen.getByTestId('chart-primary')).toHaveTextContent(tokens.chart.primary);
    expect(seen.at(-1)).toEqual({ dark: false, reduced: true });

    rerender(
      <ConfigProvider theme={buildTheme(darkTokens, { dark: true, reducedMotion: false })}>
        <Probe onTheme={onTheme} />
      </ConfigProvider>,
    );
    expect(screen.getByTestId('chart-primary')).toHaveTextContent(darkTokens.chart.primary);
    expect(seen.at(-1)).toEqual({ dark: true, reduced: false });
  });

  it('keepsSingleInstanceAcrossCallbackUpdatesEnforcesReducedMotionAndDisposesOnUnmount', () => {
    const onItemClick = vi.fn();
    const option: ECOption = {
      xAxis: { type: 'category', data: ['KD'] },
      yAxis: { type: 'value' },
      series: [{ type: 'bar', data: [14] }],
    };

    const { rerender, unmount } = render(
      <ConfigProvider theme={buildTheme(tokens, { reducedMotion: true })}>
        <EChart option={option} ariaLabel="Click test" onItemClick={onItemClick} />
      </ConfigProvider>,
    );

    const chartBox = screen.getByRole('img', { name: 'Click test' });
    const firstInstance = echarts.getInstanceByDom(chartBox);
    expect(firstInstance).toBeDefined();
    expect(firstInstance?.getOption().animation).toBe(false);

    // Update callback without recreating chart instance
    const onItemClickNext = vi.fn();
    rerender(
      <ConfigProvider theme={buildTheme(tokens, { reducedMotion: true })}>
        <EChart option={option} ariaLabel="Click test" onItemClick={onItemClickNext} />
      </ConfigProvider>,
    );
    expect(echarts.getInstanceByDom(chartBox)).toBe(firstInstance);

    unmount();
    expect(echarts.getInstanceByDom(chartBox)).toBeUndefined();
  });
});
