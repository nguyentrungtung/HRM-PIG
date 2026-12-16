import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import type { TFunction } from 'i18next';
import { paths } from '../../../shared/paths';
import type { HrDashboardResponse } from '../api/useReporting';

interface DashboardStructureSectionProps {
  data: HrDashboardResponse;
  companyId: string | undefined;
}

interface BarRow {
  key: string;
  label: string;
  count: number;
  to?: string;
}

function BreakdownCard({
  title,
  rows,
  barFillClass,
  emptyLabel,
}: {
  title: string;
  rows: BarRow[];
  barFillClass: string;
  emptyLabel: string;
}): ReactElement {
  const total = rows.reduce((sum, row) => sum + row.count, 0);

  return (
    <div className="rounded-md border border-border bg-surface p-4">
      <h2 className="mb-3 text-base font-semibold text-text">{title}</h2>
      {rows.length === 0 || total === 0 ? (
        <p className="text-sm text-text-muted">{emptyLabel}</p>
      ) : (
        <ul className="space-y-3">
          {rows.map((row) => {
            const pct = total > 0 ? Math.round((row.count / total) * 100) : 0;
            return (
              <li key={row.key}>
                <div className="mb-1 flex items-center justify-between gap-2 text-sm">
                  {row.to ? (
                    <Link to={row.to} className="truncate text-link hover:underline">
                      {row.label}
                    </Link>
                  ) : (
                    <span className="truncate text-text">{row.label}</span>
                  )}
                  <span className="shrink-0 font-medium text-text">
                    {row.count} ({pct}%)
                  </span>
                </div>
                <svg
                  className="h-2.5 w-full overflow-hidden rounded-full bg-bg"
                  viewBox="0 0 100 8"
                  preserveAspectRatio="none"
                  role="img"
                  aria-label={`${row.label}: ${String(row.count)} (${String(pct)}%)`}
                >
                  <rect x="0" y="0" width={pct} height="8" rx="4" className={barFillClass} />
                </svg>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}

function buildUnitRows(data: HrDashboardResponse, effectiveCompany: string | undefined): BarRow[] {
  return data.unitBreakdown.map((u) => ({
    key: u.unitId,
    label: u.unitCode ? `${u.unitName} (${u.unitCode})` : u.unitName,
    count: u.count,
    to: paths.directoryForUnit(u.unitId, effectiveCompany),
  }));
}

function buildGenderRows(data: HrDashboardResponse, t: TFunction): BarRow[] {
  return [
    {
      key: 'male',
      label: t('reporting.dashboard.structure.genderMale'),
      count: data.genderBreakdown.male,
    },
    {
      key: 'female',
      label: t('reporting.dashboard.structure.genderFemale'),
      count: data.genderBreakdown.female,
    },
    {
      key: 'other',
      label: t('reporting.dashboard.structure.genderOther'),
      count: data.genderBreakdown.other,
    },
  ];
}

function buildContractRows(data: HrDashboardResponse, t: TFunction): BarRow[] {
  return [
    {
      key: 'probation',
      label: t('reporting.headcount.columns.probation'),
      count: data.contractBreakdown.probation,
    },
    {
      key: 'fixedTerm',
      label: t('reporting.headcount.columns.fixedTerm'),
      count: data.contractBreakdown.fixedTerm,
    },
    {
      key: 'indefinite',
      label: t('reporting.headcount.columns.indefinite'),
      count: data.contractBreakdown.indefinite,
    },
    {
      key: 'noContract',
      label: t('reporting.headcount.columns.noContract'),
      count: data.contractBreakdown.noContract,
    },
  ];
}

/** Three distribution breakdowns (unit, gender, contract type) rendered with Tailwind + token-backed SVG bars. */
export function DashboardStructureSection({
  data,
  companyId,
}: DashboardStructureSectionProps): ReactElement {
  const { t } = useTranslation();
  const emptyLabel = t('reporting.dashboard.structure.empty');
  const effectiveCompany = companyId ?? data.companyId ?? undefined;

  return (
    <section className="mb-4 grid grid-cols-1 gap-3 lg:grid-cols-3">
      <BreakdownCard
        title={t('reporting.dashboard.structure.byUnit')}
        rows={buildUnitRows(data, effectiveCompany)}
        barFillClass="fill-primary"
        emptyLabel={emptyLabel}
      />
      <BreakdownCard
        title={t('reporting.dashboard.structure.byGender')}
        rows={buildGenderRows(data, t)}
        barFillClass="fill-info"
        emptyLabel={emptyLabel}
      />
      <BreakdownCard
        title={t('reporting.dashboard.structure.byContract')}
        rows={buildContractRows(data, t)}
        barFillClass="fill-success"
        emptyLabel={emptyLabel}
      />
    </section>
  );
}
