import { useMemo, type ReactElement } from 'react';
import { EChart, useChartTheme } from '../../../shared/ui/charts';
import { buildDonutOption, formatViCount, type DonutSlice } from './dashboardChartOptions';

export interface StructureDonutCardProps {
  title: string;
  ariaLabel: string;
  totalLabel: string;
  emptyLabel: string;
  slices: readonly DonutSlice[];
}

/** Interactive Donut card for mutually exclusive structure breakdowns with screen-reader summary table. */
export function StructureDonutCard({
  title,
  ariaLabel,
  totalLabel,
  emptyLabel,
  slices,
}: StructureDonutCardProps): ReactElement {
  const chartTheme = useChartTheme();
  const total = slices.reduce((sum, s) => sum + s.count, 0);

  const option = useMemo(
    () => buildDonutOption({ slices, total, totalLabel, theme: chartTheme }),
    [slices, total, totalLabel, chartTheme],
  );

  return (
    <div className="min-w-0 rounded-md border border-border bg-surface p-4">
      <h2 className="mb-2 text-base font-semibold text-text">{title}</h2>
      {total === 0 ? (
        <p className="text-sm text-text-muted">{emptyLabel}</p>
      ) : (
        <>
          <EChart option={option} ariaLabel={ariaLabel} className="h-56 w-full" />
          <div className="sr-only">
            <table>
              <caption>{title}</caption>
              <tbody>
                {slices.map((s) => {
                  const pct = total > 0 ? Math.round((s.count / total) * 100) : 0;
                  return (
                    <tr key={s.key}>
                      <th scope="row">{s.label}</th>
                      <td>
                        {formatViCount(s.count)} ({pct}%)
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </>
      )}
    </div>
  );
}
