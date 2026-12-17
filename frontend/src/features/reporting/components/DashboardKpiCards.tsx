import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import type { HrDashboardResponse } from '../api/useReporting';
import { formatViCount } from './dashboardChartOptions';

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
  subtitle?: string;
  subtitleClass?: string;
}

function buildOpeningDelta(
  kpis: HrDashboardResponse['kpis'],
  t: TFunction,
): Pick<KpiCardItem, 'subtitle' | 'subtitleClass'> {
  const delta = kpis.closing - kpis.opening;
  const opening = formatViCount(kpis.opening);
  if (delta > 0) {
    return {
      subtitle: t('reporting.dashboard.kpis.deltaPositive', {
        delta: formatViCount(delta),
        opening,
      }),
      subtitleClass: 'text-success',
    };
  }
  if (delta < 0) {
    return {
      subtitle: t('reporting.dashboard.kpis.deltaNegative', {
        delta: formatViCount(delta),
        opening,
      }),
      subtitleClass: 'text-danger',
    };
  }
  return {
    subtitle: t('reporting.dashboard.kpis.deltaZero', { opening }),
    subtitleClass: 'text-text-muted',
  };
}

/** Four monthly headcount KPI cards with permission-gated drill-down links and opening delta. */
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
      value: formatViCount(kpis.closing),
      to: canViewEmployees ? paths.employees : undefined,
      ...buildOpeningDelta(kpis, t),
    },
    {
      key: 'joined',
      label: t('reporting.dashboard.kpis.joined'),
      value: formatViCount(kpis.joined),
      to: canViewReports ? paths.headcountReport : undefined,
    },
    {
      key: 'left',
      label: t('reporting.dashboard.kpis.left'),
      value: formatViCount(kpis.left),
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
          {card.subtitle ? (
            <div className={`mt-1 text-xs font-medium ${card.subtitleClass ?? 'text-text-muted'}`}>
              {card.subtitle}
            </div>
          ) : null}
        </div>
      ))}
    </section>
  );
}
