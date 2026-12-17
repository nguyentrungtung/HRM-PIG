import type { TFunction } from 'i18next';
import { useMemo, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useChartTheme } from '../../../shared/ui/charts';
import type { ChartTokens } from '../../../shared/ui/tokens';
import type { HrDashboardResponse } from '../api/useReporting';
import type { DonutSlice } from './dashboardChartOptions';
import { StructureDonutCard } from './StructureDonutCard';
import { UnitBreakdownChart } from './UnitBreakdownChart';

interface DashboardStructureSectionProps {
  data: HrDashboardResponse;
  companyId: string | undefined;
}

function buildGenderSlices(
  gender: HrDashboardResponse['genderBreakdown'],
  chart: ChartTokens,
  t: TFunction,
): DonutSlice[] {
  return [
    {
      key: 'male',
      label: t('reporting.dashboard.structure.genderMale'),
      count: gender.male,
      color: chart.primary,
    },
    {
      key: 'female',
      label: t('reporting.dashboard.structure.genderFemale'),
      count: gender.female,
      color: chart.accent,
    },
    {
      key: 'other',
      label: t('reporting.dashboard.structure.genderOther'),
      count: gender.other,
      color: chart.neutral,
    },
  ];
}

function buildContractSlices(
  contract: HrDashboardResponse['contractBreakdown'],
  chart: ChartTokens,
  t: TFunction,
): DonutSlice[] {
  return [
    {
      key: 'indefinite',
      label: t('reporting.headcount.columns.indefinite'),
      count: contract.indefinite,
      color: chart.success,
    },
    {
      key: 'fixedTerm',
      label: t('reporting.headcount.columns.fixedTerm'),
      count: contract.fixedTerm,
      color: chart.info,
    },
    {
      key: 'probation',
      label: t('reporting.headcount.columns.probation'),
      count: contract.probation,
      color: chart.warning,
    },
    {
      key: 'noContract',
      label: t('reporting.headcount.columns.noContract'),
      count: contract.noContract,
      color: chart.danger,
    },
  ];
}

/** Three interactive structure charts (unit horizontal bar, gender donut, contract type donut). */
export function DashboardStructureSection({
  data,
  companyId,
}: DashboardStructureSectionProps): ReactElement {
  const { t } = useTranslation();
  const { chart } = useChartTheme();
  const emptyLabel = t('reporting.dashboard.structure.empty');
  const totalLabel = t('reporting.dashboard.structure.total');
  const effectiveCompany = companyId ?? data.companyId ?? undefined;

  const genderSlices = useMemo(
    () => buildGenderSlices(data.genderBreakdown, chart, t),
    [data.genderBreakdown, chart, t],
  );
  const contractSlices = useMemo(
    () => buildContractSlices(data.contractBreakdown, chart, t),
    [data.contractBreakdown, chart, t],
  );

  return (
    <section className="mb-4 grid grid-cols-1 gap-3 lg:grid-cols-3">
      <UnitBreakdownChart units={data.unitBreakdown} effectiveCompany={effectiveCompany} />
      <StructureDonutCard
        title={t('reporting.dashboard.structure.byGender')}
        ariaLabel={t('reporting.dashboard.structure.genderChartAria')}
        totalLabel={totalLabel}
        emptyLabel={emptyLabel}
        slices={genderSlices}
      />
      <StructureDonutCard
        title={t('reporting.dashboard.structure.byContract')}
        ariaLabel={t('reporting.dashboard.structure.contractChartAria')}
        totalLabel={totalLabel}
        emptyLabel={emptyLabel}
        slices={contractSlices}
      />
    </section>
  );
}
