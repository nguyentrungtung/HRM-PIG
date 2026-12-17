import { Button } from 'antd';
import { useCallback, useMemo, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { EChart, useChartTheme, type ChartClickParams } from '../../../shared/ui/charts';
import type { UnitStructureItem } from '../api/useReporting';
import { buildUnitBarOption, formatViCount, type UnitBarDatum } from './dashboardChartOptions';

const TOP_UNIT_LIMIT = 8;

export interface UnitBreakdownChartProps {
  units: readonly UnitStructureItem[];
  effectiveCompany: string | undefined;
}

function buildDisplayRows(
  units: readonly UnitStructureItem[],
  effectiveCompany: string | undefined,
  showAll: boolean,
  otherLabel: string,
): UnitBarDatum[] {
  const allRows: UnitBarDatum[] = units.map((u) => ({
    key: u.unitId,
    label: u.unitCode ? `${u.unitName} (${u.unitCode})` : u.unitName,
    count: u.count,
    to: paths.directoryForUnit(u.unitId, effectiveCompany),
  }));
  if (showAll || allRows.length <= TOP_UNIT_LIMIT) {
    return allRows;
  }
  const top = allRows.slice(0, TOP_UNIT_LIMIT);
  const restCount = allRows.slice(TOP_UNIT_LIMIT).reduce((sum, r) => sum + r.count, 0);
  return [...top, { key: '__other__', label: otherLabel, count: restCount, isOther: true }];
}

function UnitCardHeader({
  title,
  totalUnits,
  showAll,
  onToggle,
}: {
  title: string;
  totalUnits: number;
  showAll: boolean;
  onToggle: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-2 flex items-center justify-between gap-2">
      <h2 className="text-base font-semibold text-text">{title}</h2>
      {totalUnits > TOP_UNIT_LIMIT ? (
        <Button type="link" size="small" className="px-0" onClick={onToggle}>
          {showAll
            ? t('reporting.dashboard.structure.collapseUnits')
            : t('reporting.dashboard.structure.showAllUnits', { count: totalUnits })}
        </Button>
      ) : null}
    </div>
  );
}

function UnitDrillDownLinks({ rows }: { rows: readonly UnitBarDatum[] }): ReactElement {
  return (
    <ul className="mt-2 flex flex-wrap gap-x-3 gap-y-1 text-xs">
      {rows.map((row) => (
        <li key={row.key}>
          {row.to ? (
            <Link to={row.to} className="text-link hover:underline">
              {row.label} ({formatViCount(row.count)})
            </Link>
          ) : (
            <span className="text-text-muted">
              {row.label} ({formatViCount(row.count)})
            </span>
          )}
        </li>
      ))}
    </ul>
  );
}

/**
 * Interactive Horizontal Bar Chart for unit headcount (Top 8 + "Other" toggle)
 * with both bar-click and keyboard-accessible `<Link>` drill-down to `/directory`.
 */
export function UnitBreakdownChart({
  units,
  effectiveCompany,
}: UnitBreakdownChartProps): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const chartTheme = useChartTheme();
  const [showAll, setShowAll] = useState(false);

  const total = units.reduce((sum, u) => sum + u.count, 0);
  const hiddenCount = Math.max(0, units.length - TOP_UNIT_LIMIT);
  const otherLabel = t('reporting.dashboard.structure.otherUnits', { count: hiddenCount });

  const displayRows = useMemo(
    () => buildDisplayRows(units, effectiveCompany, showAll, otherLabel),
    [units, effectiveCompany, showAll, otherLabel],
  );
  const option = useMemo(
    () => buildUnitBarOption({ rows: displayRows, total, theme: chartTheme }),
    [displayRows, total, chartTheme],
  );

  const handleBarClick = useCallback(
    (params: ChartClickParams) => {
      const target = displayRows[params.dataIndex];
      if (!target) return;
      if (target.isOther) {
        setShowAll(true);
        return;
      }
      if (target.to) void navigate(target.to);
    },
    [displayRows, navigate],
  );

  const chartHeightClass = showAll && units.length > TOP_UNIT_LIMIT ? 'h-80 w-full' : 'h-56 w-full';

  return (
    <div className="min-w-0 rounded-md border border-border bg-surface p-4">
      <UnitCardHeader
        title={t('reporting.dashboard.structure.byUnit')}
        totalUnits={units.length}
        showAll={showAll}
        onToggle={() => {
          setShowAll((prev) => !prev);
        }}
      />
      {total === 0 ? (
        <p className="text-sm text-text-muted">{t('reporting.dashboard.structure.empty')}</p>
      ) : (
        <>
          <EChart
            option={option}
            ariaLabel={t('reporting.dashboard.structure.unitChartAria')}
            className={chartHeightClass}
            onItemClick={handleBarClick}
          />
          <UnitDrillDownLinks rows={displayRows} />
        </>
      )}
    </div>
  );
}
