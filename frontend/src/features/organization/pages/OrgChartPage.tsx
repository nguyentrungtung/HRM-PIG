import { Button, Empty, Input, Select, Skeleton } from 'antd';
import { useMemo, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import {
  buildOrgChartTrees,
  findMatchedAndAncestors,
  useOrgChart,
  type CompanyOrgTree,
  type OrgChartResponse,
  type OrgChartUnit,
} from '../api/useOrgChart';
import { OrgChartTree } from '../components/OrgChartTree';
import { QueryError } from '../components/QueryError';
import { UnitMembersDrawer } from '../components/UnitMembersDrawer';

function useOrgChartTreeState(data: OrgChartResponse | undefined, searchQuery: string) {
  const [collapsedIds, setCollapsedIds] = useState<Set<string>>(() => new Set());
  const trees = useMemo(() => (data ? buildOrgChartTrees(data) : []), [data]);
  const allUnitIds = useMemo(() => (data?.units ?? []).map((u) => u.id), [data]);
  const { matchedIds, ancestorIds } = useMemo(
    () => findMatchedAndAncestors(data?.units ?? [], searchQuery),
    [data, searchQuery],
  );
  const expandedIds = useMemo(() => {
    const next = new Set<string>();
    for (const id of allUnitIds) {
      if (!collapsedIds.has(id) || ancestorIds.has(id)) next.add(id);
    }
    return next;
  }, [allUnitIds, collapsedIds, ancestorIds]);

  const toggleExpand = (unitId: string): void => {
    setCollapsedIds((prev) => {
      const next = new Set(prev);
      if (expandedIds.has(unitId)) next.add(unitId);
      else next.delete(unitId);
      return next;
    });
  };
  const expandAll = (): void => {
    setCollapsedIds(new Set());
  };
  const collapseAll = (): void => {
    setCollapsedIds(new Set(allUnitIds));
  };

  return { trees, expandedIds, matchedIds, toggleExpand, expandAll, collapseAll };
}

/** Group-wide interactive organization chart (US-29, BR-25). */
export function OrgChartPage(): ReactElement {
  const { t } = useTranslation();
  const [companyId, setCompanyId] = useState<string | undefined>();
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedUnit, setSelectedUnit] = useState<OrgChartUnit | null>(null);

  const chart = useOrgChart(companyId);
  const allChart = useOrgChart();
  const { trees, expandedIds, matchedIds, toggleExpand, expandAll, collapseAll } =
    useOrgChartTreeState(chart.data, searchQuery);

  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-xl font-semibold text-text">{t('organization.orgChart.title')}</h1>

      <OrgChartToolbar
        companyId={companyId}
        searchQuery={searchQuery}
        companyOptions={[
          { value: '', label: t('organization.orgChart.allCompanies') },
          ...(allChart.data?.companies ?? []).map((c) => ({
            value: c.id,
            label: c.name,
          })),
        ]}
        onCompanyChange={(value) => {
          setCompanyId(value || undefined);
        }}
        onSearchChange={setSearchQuery}
        onExpandAll={expandAll}
        onCollapseAll={collapseAll}
      />

      <OrgChartBody
        isLoading={chart.isLoading}
        isError={chart.isError}
        hasData={Boolean(chart.data)}
        trees={trees}
        expandedIds={expandedIds}
        highlightedIds={matchedIds}
        onRetry={() => {
          void chart.refetch();
        }}
        onToggleExpand={toggleExpand}
        onSelectUnit={setSelectedUnit}
      />

      <UnitMembersDrawer
        unit={selectedUnit}
        allUnits={chart.data?.units ?? []}
        onClose={() => {
          setSelectedUnit(null);
        }}
      />
    </section>
  );
}

function OrgChartToolbar({
  companyId,
  searchQuery,
  companyOptions,
  onCompanyChange,
  onSearchChange,
  onExpandAll,
  onCollapseAll,
}: {
  companyId: string | undefined;
  searchQuery: string;
  companyOptions: { value: string; label: string }[];
  onCompanyChange: (value: string) => void;
  onSearchChange: (value: string) => void;
  onExpandAll: () => void;
  onCollapseAll: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="flex flex-wrap items-center gap-3 rounded-md border border-border bg-surface p-3">
      <Select
        value={companyId ?? ''}
        aria-label={t('organization.orgChart.allCompanies')}
        options={companyOptions}
        onChange={onCompanyChange}
        className="min-w-52"
      />
      <Input.Search
        allowClear
        value={searchQuery}
        placeholder={t('organization.orgChart.searchPlaceholder')}
        aria-label={t('organization.orgChart.searchPlaceholder')}
        onChange={(e) => {
          onSearchChange(e.target.value);
        }}
        className="min-w-52 flex-1"
      />
      <div className="flex flex-wrap gap-2">
        <Button onClick={onExpandAll}>{t('organization.orgChart.expandAll')}</Button>
        <Button onClick={onCollapseAll}>{t('organization.orgChart.collapseAll')}</Button>
      </div>
    </div>
  );
}

function OrgChartBody({
  isLoading,
  isError,
  hasData,
  trees,
  expandedIds,
  highlightedIds,
  onRetry,
  onToggleExpand,
  onSelectUnit,
}: {
  isLoading: boolean;
  isError: boolean;
  hasData: boolean;
  trees: readonly CompanyOrgTree[];
  expandedIds: ReadonlySet<string>;
  highlightedIds: ReadonlySet<string>;
  onRetry: () => void;
  onToggleExpand: (unitId: string) => void;
  onSelectUnit: (unit: OrgChartUnit) => void;
}): ReactElement | null {
  const { t } = useTranslation();
  if (isLoading) {
    return (
      <div className="rounded-md border border-border bg-surface p-6">
        <Skeleton active paragraph={{ rows: 6 }} />
      </div>
    );
  }
  if (isError) return <QueryError onRetry={onRetry} />;
  if (!hasData) return null;
  if (trees.length === 0) {
    return (
      <div className="rounded-md border border-border bg-surface p-8">
        <Empty description={t('organization.orgChart.empty')} />
      </div>
    );
  }
  return (
    <OrgChartTree
      trees={trees}
      expandedIds={expandedIds}
      highlightedIds={highlightedIds}
      onToggleExpand={onToggleExpand}
      onSelectUnit={onSelectUnit}
    />
  );
}
