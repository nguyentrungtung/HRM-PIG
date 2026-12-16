import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import type { HrDashboardResponse } from '../api/useReporting';

interface DashboardKpiCardsProps {
  kpis: HrDashboardResponse['kpis'];
  canViewEmployees: boolean;
  canViewReports: boolean;
}

interface KpiCardItem {
  key: string;
  label: string;
  value: string;
  to?: string;
}

/** Four monthly headcount KPI cards with permission-gated drill-down links. */
export function DashboardKpiCards({
  kpis,
  canViewEmployees,
  canViewReports,
}: DashboardKpiCardsProps): ReactElement {
  const { t } = useTranslation();

  const cards: KpiCardItem[] = [
    {
      key: 'closing',
      label: t('reporting.dashboard.kpis.closing'),
      value: String(kpis.closing),
      to: canViewEmployees ? paths.employees : undefined,
    },
    {
      key: 'joined',
      label: t('reporting.dashboard.kpis.joined'),
      value: String(kpis.joined),
      to: canViewReports ? paths.headcountReport : undefined,
    },
    {
      key: 'left',
      label: t('reporting.dashboard.kpis.left'),
      value: String(kpis.left),
      to: canViewReports ? paths.headcountReport : undefined,
    },
    {
      key: 'turnover',
      label: t('reporting.dashboard.kpis.turnoverRate'),
      value: `${kpis.turnoverRatePct.toFixed(2)}%`,
      to: canViewReports ? paths.headcountReport : undefined,
    },
  ];

  return (
    <section
      aria-label={t('reporting.dashboard.title')}
      className="mb-4 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4"
    >
      {cards.map((card) => (
        <div key={card.key} className="rounded-md border border-border bg-surface p-4">
          <div className="text-sm text-text-muted">
            {card.to ? (
              <Link to={card.to} className="text-link hover:underline">
                {card.label}
              </Link>
            ) : (
              <span>{card.label}</span>
            )}
          </div>
          <div className="mt-2 text-2xl font-semibold text-text">{card.value}</div>
        </div>
      ))}
    </section>
  );
}
