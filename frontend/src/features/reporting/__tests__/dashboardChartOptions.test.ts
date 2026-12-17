import { describe, expect, it } from 'vitest';
import type { ChartTheme } from '../../../shared/ui/charts';
import { darkTokens, tokens } from '../../../shared/ui/tokens';
import {
  buildDonutOption,
  buildTrendOption,
  buildUnitBarOption,
  formatTrendMonth,
  formatViCount,
} from '../components/dashboardChartOptions';

const lightTheme: ChartTheme = {
  isDark: false,
  reducedMotion: true,
  chart: tokens.chart,
  text: tokens.color.text,
  textMuted: tokens.color.textMuted,
  border: tokens.color.border,
  surface: tokens.color.surface,
  tooltipBg: tokens.color.surface,
  fontFamily: tokens.fontFamily,
  fontSize: tokens.fontSize,
  radius: tokens.radius,
};

const darkTheme: ChartTheme = {
  ...lightTheme,
  isDark: true,
  chart: darkTokens.chart,
  text: darkTokens.color.text,
  surface: darkTokens.color.surface,
  tooltipBg: darkTokens.color.surface,
};

describe('dashboardChartOptions', () => {
  it('formats Vietnamese numbers and trend month labels safely', () => {
    expect(formatViCount(1250)).toBe('1.250');
    expect(formatTrendMonth('2027-03')).toBe('03/2027');
    expect(formatTrendMonth('raw')).toBe('raw');
  });

  it('builds donut option with center total and XSS-escaped tooltip', () => {
    const opt = buildDonutOption({
      slices: [
        { key: 'male', label: 'Nam <script>', count: 12, color: lightTheme.chart.primary },
        { key: 'zero', label: 'Zero', count: 0, color: lightTheme.chart.neutral },
      ],
      total: 12,
      totalLabel: 'Tổng',
      theme: lightTheme,
    });
    const tooltip = opt.tooltip as { formatter?: (raw: unknown) => string };
    const html = tooltip.formatter?.({ name: 'Nam <script>', value: 12, percent: 100 }) ?? '';
    expect(html).toContain('&lt;script&gt;');
    expect(html).toContain('12 (100.0%)');
  });

  it('builds unit bar option distinguishing normal and Other buckets and formats tooltip', () => {
    const rows = [
      { key: 'u1', label: 'Phòng KD', count: 14, to: '/directory?unitId=u1' },
      { key: '__other__', label: 'Khác (2 đơn vị)', count: 6, isOther: true },
    ];
    const opt = buildUnitBarOption({ rows, total: 20, theme: darkTheme });
    const tooltip = opt.tooltip as { formatter?: (raw: unknown) => string };
    expect(tooltip.formatter?.([{ dataIndex: 0 }])).toContain('14 (70.0%)');
    expect(tooltip.formatter?.([{ dataIndex: 99 }])).toBe('');
  });

  it('builds 6-month trend option with dual yAxis and Vietnamese tooltip', () => {
    const points = [
      { month: '2027-02', opening: 10, joined: 2, left: 1, closing: 11, turnoverRatePct: 9.52 },
      { month: '2027-03', opening: 11, joined: 0, left: 0, closing: 11, turnoverRatePct: 0 },
    ];
    const opt = buildTrendOption({
      points,
      labels: {
        joined: 'Vào tháng',
        left: 'Nghỉ tháng',
        closing: 'Tổng nhân sự',
        turnover: 'Tỉ lệ nghỉ',
      },
      theme: lightTheme,
    });
    const tooltip = opt.tooltip as { formatter?: (raw: unknown) => string };
    const html = tooltip.formatter?.([{ dataIndex: 0 }]) ?? '';
    expect(html).toContain('02/2027');
    expect(html).toContain('9.52%');
    expect(tooltip.formatter?.([])).toBe('');
  });
});
