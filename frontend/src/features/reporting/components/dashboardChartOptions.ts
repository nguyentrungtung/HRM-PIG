import type { ChartTheme, ECOption } from '../../../shared/ui/charts';
import type { MonthlyHeadcountTrendPoint } from '../api/useReporting';

const viNumber = new Intl.NumberFormat('vi-VN');

export function formatViCount(value: number): string {
  return viNumber.format(value);
}

export function formatTrendMonth(ym: string): string {
  const [year, month] = ym.split('-');
  return year && month ? `${month}/${year}` : ym;
}

export interface DonutSlice {
  key: string;
  label: string;
  count: number;
  color: string;
}

export interface UnitBarDatum {
  key: string;
  label: string;
  count: number;
  to?: string;
  isOther?: boolean;
}

export interface TrendLabels {
  joined: string;
  left: string;
  closing: string;
  turnover: string;
}

function tooltipStyle(theme: ChartTheme) {
  return {
    confine: true,
    backgroundColor: theme.tooltipBg,
    borderColor: theme.border,
    borderWidth: 1,
    textStyle: { color: theme.text, fontFamily: theme.fontFamily, fontSize: 12 },
  };
}

function escapeHtml(text: string): string {
  return text
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;');
}

function formatDonutTooltip(raw: unknown): string {
  const item = raw as { name?: string; value?: number; percent?: number };
  const count = typeof item.value === 'number' ? formatViCount(item.value) : '0';
  const pct = typeof item.percent === 'number' ? item.percent.toFixed(1) : '0.0';
  return `<strong>${escapeHtml(item.name ?? '')}</strong><br/>${count} (${pct}%)`;
}

/** Builds a token-themed interactive Donut chart option with center total and vi-VN tooltips. */
export function buildDonutOption(params: {
  slices: readonly DonutSlice[];
  total: number;
  totalLabel: string;
  theme: ChartTheme;
}): ECOption {
  const { slices, total, totalLabel, theme } = params;
  const visible = slices.filter((s) => s.count > 0);

  return {
    tooltip: { ...tooltipStyle(theme), trigger: 'item', formatter: formatDonutTooltip },
    legend: {
      bottom: 0,
      type: 'scroll',
      itemWidth: 10,
      itemHeight: 10,
      textStyle: { color: theme.text, fontFamily: theme.fontFamily, fontSize: 12 },
      pageTextStyle: { color: theme.textMuted },
    },
    title: {
      text: formatViCount(total),
      subtext: totalLabel,
      left: 'center',
      top: '34%',
      itemGap: 2,
      textStyle: { color: theme.text, fontFamily: theme.fontFamily, fontSize: 20, fontWeight: 600 },
      subtextStyle: { color: theme.textMuted, fontFamily: theme.fontFamily, fontSize: 12 },
    },
    series: [
      {
        type: 'pie',
        radius: ['52%', '76%'],
        center: ['50%', '43%'],
        padAngle: 2,
        avoidLabelOverlap: true,
        label: { show: false },
        itemStyle: { borderRadius: 4, borderColor: theme.surface, borderWidth: 2 },
        data: visible.map((s) => ({
          name: s.label,
          value: s.count,
          itemStyle: { color: s.color },
        })),
      },
    ],
  };
}

function formatUnitTooltip(rows: readonly UnitBarDatum[], total: number, raw: unknown): string {
  const first = Array.isArray(raw) ? (raw[0] as { dataIndex?: number } | undefined) : undefined;
  const row = first?.dataIndex !== undefined ? rows[first.dataIndex] : undefined;
  if (!row) return '';
  const pct = total > 0 ? ((row.count / total) * 100).toFixed(1) : '0.0';
  return `<strong>${escapeHtml(row.label)}</strong><br/>${formatViCount(row.count)} (${pct}%)`;
}

function buildUnitBarSeries(rows: readonly UnitBarDatum[], theme: ChartTheme): ECOption['series'] {
  return [
    {
      type: 'bar',
      barMaxWidth: 20,
      cursor: 'pointer',
      label: {
        show: true,
        position: 'right',
        color: theme.text,
        fontFamily: theme.fontFamily,
        fontSize: 11,
        formatter: (raw: unknown) => {
          const p = raw as { value?: number };
          return typeof p.value === 'number' ? formatViCount(p.value) : '';
        },
      },
      data: rows.map((r) => ({
        value: r.count,
        itemStyle: {
          color: r.isOther ? theme.chart.neutral : theme.chart.primary,
          borderRadius: [0, 4, 4, 0],
        },
      })),
    },
  ];
}

/** Builds a horizontal bar chart option for organizational unit headcount breakdown. */
export function buildUnitBarOption(params: {
  rows: readonly UnitBarDatum[];
  total: number;
  theme: ChartTheme;
}): ECOption {
  const { rows, total, theme } = params;
  return {
    tooltip: {
      ...tooltipStyle(theme),
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (raw: unknown) => formatUnitTooltip(rows, total, raw),
    },
    grid: {
      top: 8,
      right: 44,
      bottom: 8,
      left: 8,
      outerBoundsMode: 'same',
      outerBoundsContain: 'axisLabel',
    },
    xAxis: {
      type: 'value',
      minInterval: 1,
      axisLabel: { color: theme.textMuted, fontFamily: theme.fontFamily, fontSize: 11 },
      splitLine: { lineStyle: { color: theme.border, type: 'dashed' } },
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: rows.map((r) => r.label),
      axisLine: { lineStyle: { color: theme.border } },
      axisTick: { show: false },
      axisLabel: {
        color: theme.text,
        fontFamily: theme.fontFamily,
        fontSize: 12,
        width: 124,
        overflow: 'truncate',
      },
    },
    series: buildUnitBarSeries(rows, theme),
  };
}

function formatTrendTooltip(
  points: readonly MonthlyHeadcountTrendPoint[],
  labels: TrendLabels,
  raw: unknown,
): string {
  const first = Array.isArray(raw) ? (raw[0] as { dataIndex?: number } | undefined) : undefined;
  const pt = first?.dataIndex !== undefined ? points[first.dataIndex] : undefined;
  if (!pt) return '';
  return [
    `<strong>${escapeHtml(formatTrendMonth(pt.month))}</strong>`,
    `${escapeHtml(labels.closing)}: <strong>${formatViCount(pt.closing)}</strong>`,
    `${escapeHtml(labels.joined)}: ${formatViCount(pt.joined)}`,
    `${escapeHtml(labels.left)}: ${formatViCount(pt.left)}`,
    `${escapeHtml(labels.turnover)}: ${pt.turnoverRatePct.toFixed(2)}%`,
  ].join('<br/>');
}

function buildTrendSeries(
  points: readonly MonthlyHeadcountTrendPoint[],
  labels: TrendLabels,
  theme: ChartTheme,
): ECOption['series'] {
  return [
    {
      name: labels.joined,
      type: 'bar',
      yAxisIndex: 1,
      barMaxWidth: 20,
      itemStyle: { color: theme.chart.success, borderRadius: [4, 4, 0, 0] },
      data: points.map((p) => p.joined),
    },
    {
      name: labels.left,
      type: 'bar',
      yAxisIndex: 1,
      barMaxWidth: 20,
      itemStyle: { color: theme.chart.danger, borderRadius: [4, 4, 0, 0] },
      data: points.map((p) => p.left),
    },
    {
      name: labels.closing,
      type: 'line',
      yAxisIndex: 0,
      smooth: true,
      symbolSize: 7,
      lineStyle: { color: theme.chart.primary, width: 2.5 },
      itemStyle: { color: theme.chart.primary },
      data: points.map((p) => p.closing),
    },
  ];
}

/** Builds a 6-month combo chart (grouped bars for joined/left + line for closing headcount). */
export function buildTrendOption(params: {
  points: readonly MonthlyHeadcountTrendPoint[];
  labels: TrendLabels;
  theme: ChartTheme;
}): ECOption {
  const { points, labels, theme } = params;
  const axisFont = { color: theme.textMuted, fontFamily: theme.fontFamily, fontSize: 11 };

  return {
    tooltip: {
      ...tooltipStyle(theme),
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (raw: unknown) => formatTrendTooltip(points, labels, raw),
    },
    legend: {
      top: 0,
      textStyle: { color: theme.text, fontFamily: theme.fontFamily, fontSize: 12 },
    },
    grid: {
      top: 38,
      right: 44,
      bottom: 24,
      left: 44,
      outerBoundsMode: 'same',
      outerBoundsContain: 'axisLabel',
    },
    xAxis: {
      type: 'category',
      data: points.map((p) => formatTrendMonth(p.month)),
      axisLine: { lineStyle: { color: theme.border } },
      axisLabel: { color: theme.text, fontFamily: theme.fontFamily, fontSize: 12 },
    },
    yAxis: [
      {
        type: 'value',
        minInterval: 1,
        axisLabel: axisFont,
        splitLine: { lineStyle: { color: theme.border, type: 'dashed' } },
      },
      {
        type: 'value',
        minInterval: 1,
        axisLabel: axisFont,
        splitLine: { show: false },
      },
    ],
    series: buildTrendSeries(points, labels, theme),
  };
}
