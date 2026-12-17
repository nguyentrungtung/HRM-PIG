import { useMemo, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { EChart, useChartTheme } from '../../../shared/ui/charts';
import type { MonthlyHeadcountTrendPoint } from '../api/useReporting';
import {
  buildTrendOption,
  formatTrendMonth,
  formatViCount,
  type TrendLabels,
} from './dashboardChartOptions';

const EMPTY_POINTS: readonly MonthlyHeadcountTrendPoint[] = [];

export interface DashboardTrendChartProps {
  points: readonly MonthlyHeadcountTrendPoint[] | undefined;
}

function TrendDataTable({
  title,
  monthCol,
  labels,
  points,
}: {
  title: string;
  monthCol: string;
  labels: TrendLabels;
  points: readonly MonthlyHeadcountTrendPoint[];
}): ReactElement {
  return (
    <div className="sr-only">
      <table>
        <caption>{title}</caption>
        <thead>
          <tr>
            <th scope="col">{monthCol}</th>
            <th scope="col">{labels.closing}</th>
            <th scope="col">{labels.joined}</th>
            <th scope="col">{labels.left}</th>
            <th scope="col">{labels.turnover}</th>
          </tr>
        </thead>
        <tbody>
          {points.map((p) => (
            <tr key={p.month}>
              <th scope="row">{formatTrendMonth(p.month)}</th>
              <td>{formatViCount(p.closing)}</td>
              <td>{formatViCount(p.joined)}</td>
              <td>{formatViCount(p.left)}</td>
              <td>{p.turnoverRatePct.toFixed(2)}%</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/** Six-month headcount combo chart: grouped bars (joined/left) + line (closing headcount). */
export function DashboardTrendChart({ points }: DashboardTrendChartProps): ReactElement {
  const { t } = useTranslation();
  const chartTheme = useChartTheme();
  const safePoints = points ?? EMPTY_POINTS;
  const hasActivity = safePoints.some(
    (p) => p.opening > 0 || p.joined > 0 || p.left > 0 || p.closing > 0,
  );

  const labels = useMemo<TrendLabels>(
    () => ({
      joined: t('reporting.dashboard.trend.joined'),
      left: t('reporting.dashboard.trend.left'),
      closing: t('reporting.dashboard.trend.closing'),
      turnover: t('reporting.dashboard.trend.turnover'),
    }),
    [t],
  );

  const option = useMemo(
    () => buildTrendOption({ points: safePoints, labels, theme: chartTheme }),
    [safePoints, labels, chartTheme],
  );

  const title = t('reporting.dashboard.trend.title');

  return (
    <section className="mb-4 min-w-0 rounded-md border border-border bg-surface p-4">
      <h2 className="mb-2 text-base font-semibold text-text">{title}</h2>
      {!hasActivity ? (
        <p className="text-sm text-text-muted">{t('reporting.dashboard.trend.empty')}</p>
      ) : (
        <>
          <EChart
            option={option}
            ariaLabel={t('reporting.dashboard.trend.chartAria')}
            className="h-64 w-full"
          />
          <TrendDataTable
            title={title}
            monthCol={t('reporting.dashboard.trend.monthCol')}
            labels={labels}
            points={safePoints}
          />
        </>
      )}
    </section>
  );
}
