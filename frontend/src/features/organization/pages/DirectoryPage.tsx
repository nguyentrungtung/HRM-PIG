import { Button, Empty, Input, Pagination, Select, Skeleton } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { useDirectory, type DirectoryPageResponse } from '../api/useDirectory';
import { useOrgChart, type OrgChartResponse } from '../api/useOrgChart';
import { DirectoryCard } from '../components/DirectoryCard';
import { QueryError } from '../components/QueryError';

const DEFAULT_PAGE_SIZE = 20;

function parsePaging(searchParams: URLSearchParams): { page: number; size: number } {
  const pageParam = Number.parseInt(searchParams.get('page') ?? '0', 10);
  const sizeParam = Number.parseInt(searchParams.get('size') ?? String(DEFAULT_PAGE_SIZE), 10);
  return {
    page: Number.isFinite(pageParam) && pageParam >= 0 ? pageParam : 0,
    size:
      Number.isFinite(sizeParam) && sizeParam >= 1 && sizeParam <= 100
        ? sizeParam
        : DEFAULT_PAGE_SIZE,
  };
}

function useDirectoryParams() {
  const [searchParams, setSearchParams] = useSearchParams();
  const q = searchParams.get('q') ?? '';
  const companyId = searchParams.get('companyId') ?? undefined;
  const unitId = searchParams.get('unitId') ?? undefined;
  const { page, size } = parsePaging(searchParams);

  const updateParams = (updates: Record<string, string | undefined>): void => {
    const next = new URLSearchParams(searchParams);
    for (const [key, value] of Object.entries(updates)) {
      if (value === undefined || value === '') next.delete(key);
      else next.set(key, value);
    }
    setSearchParams(next, { replace: true });
  };

  const clearFilters = (): void => {
    setSearchParams(new URLSearchParams(), { replace: true });
  };

  const hasFilters = q.trim() !== '' || companyId !== undefined || unitId !== undefined;
  return { q, companyId, unitId, page, size, hasFilters, updateParams, clearFilters };
}

/** Group-wide searchable employee directory (US-28, BR-25). */
export function DirectoryPage(): ReactElement {
  const { t } = useTranslation();
  const { q, companyId, unitId, page, size, hasFilters, updateParams, clearFilters } =
    useDirectoryParams();

  const chart = useOrgChart();
  const directory = useDirectory({
    q: q.trim() || undefined,
    companyId,
    unitId,
    includeSubunits: true,
    page,
    size,
  });

  return (
    <section className="flex flex-col gap-4">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h1 className="text-xl font-semibold text-text">{t('organization.directory.title')}</h1>
        {directory.data && (
          <span className="text-sm text-text-muted">
            {t('organization.directory.totalCount', { count: directory.data.totalElements })}
          </span>
        )}
      </div>

      <DirectoryFilters
        q={q}
        companyId={companyId}
        unitId={unitId}
        hasFilters={hasFilters}
        chart={chart.data}
        onUpdate={updateParams}
        onClear={clearFilters}
      />

      <DirectoryBody
        isLoading={directory.isLoading}
        isError={directory.isError}
        data={directory.data}
        unitId={unitId}
        hasFilters={hasFilters}
        page={page}
        size={size}
        onRetry={() => {
          void directory.refetch();
        }}
        onClear={clearFilters}
        onPageChange={(nextPage, nextSize) => {
          updateParams({ page: String(nextPage - 1), size: String(nextSize) });
        }}
      />
    </section>
  );
}

function companyFilterOptions(
  chart: OrgChartResponse | undefined,
  allLabel: string,
): { value: string; label: string }[] {
  return [
    { value: '', label: allLabel },
    ...(chart?.companies ?? []).map((c) => ({ value: c.id, label: c.name })),
  ];
}

function unitFilterOptions(
  chart: OrgChartResponse | undefined,
  companyId: string | undefined,
  allLabel: string,
): { value: string; label: string }[] {
  const units = chart?.units ?? [];
  const filtered = companyId ? units.filter((u) => u.companyId === companyId) : units;
  return [
    { value: '', label: allLabel },
    ...filtered.map((u) => ({
      value: u.id,
      label: companyId ? u.name : `${u.name} (${u.code})`,
    })),
  ];
}

function DirectoryFilters({
  q,
  companyId,
  unitId,
  hasFilters,
  chart,
  onUpdate,
  onClear,
}: {
  q: string;
  companyId: string | undefined;
  unitId: string | undefined;
  hasFilters: boolean;
  chart?: OrgChartResponse;
  onUpdate: (updates: Record<string, string | undefined>) => void;
  onClear: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const companyOptions = companyFilterOptions(chart, t('organization.directory.allCompanies'));
  const unitOptions = unitFilterOptions(chart, companyId, t('organization.directory.allUnits'));

  return (
    <div className="grid gap-3 rounded-md border border-border bg-surface p-3 sm:grid-cols-2 lg:grid-cols-[2fr_1fr_1fr_auto]">
      <Input.Search
        allowClear
        value={q}
        placeholder={t('organization.directory.searchPlaceholder')}
        aria-label={t('organization.directory.searchPlaceholder')}
        onChange={(e) => {
          onUpdate({ q: e.target.value, page: '0' });
        }}
        onSearch={(value) => {
          onUpdate({ q: value, page: '0' });
        }}
      />
      <Select
        value={companyId ?? ''}
        aria-label={t('organization.directory.allCompanies')}
        options={companyOptions}
        onChange={(value: string) => {
          onUpdate({ companyId: value || undefined, unitId: undefined, page: '0' });
        }}
      />
      <Select
        showSearch={{ optionFilterProp: 'label' }}
        value={unitId ?? ''}
        aria-label={t('organization.directory.allUnits')}
        options={unitOptions}
        onChange={(value: string) => {
          onUpdate({ unitId: value || undefined, page: '0' });
        }}
      />
      {hasFilters && <Button onClick={onClear}>{t('organization.directory.clearFilters')}</Button>}
    </div>
  );
}

function DirectorySkeleton(): ReactElement {
  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      {[1, 2, 3].map((k) => (
        <div key={k} className="rounded-md border border-border bg-surface p-4">
          <Skeleton active avatar paragraph={{ rows: 3 }} />
        </div>
      ))}
    </div>
  );
}

function DirectoryEmpty({
  hasFilters,
  onClear,
}: {
  hasFilters: boolean;
  onClear: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="rounded-md border border-border bg-surface p-8">
      <Empty description={t('organization.directory.empty')}>
        {hasFilters && (
          <Button onClick={onClear}>{t('organization.directory.clearFilters')}</Button>
        )}
      </Empty>
    </div>
  );
}

function DirectoryBody({
  isLoading,
  isError,
  data,
  unitId,
  hasFilters,
  page,
  size,
  onRetry,
  onClear,
  onPageChange,
}: {
  isLoading: boolean;
  isError: boolean;
  data?: DirectoryPageResponse;
  unitId: string | undefined;
  hasFilters: boolean;
  page: number;
  size: number;
  onRetry: () => void;
  onClear: () => void;
  onPageChange: (nextPage: number, nextSize: number) => void;
}): ReactElement | null {
  if (isLoading) return <DirectorySkeleton />;
  if (isError) return <QueryError onRetry={onRetry} />;
  if (!data) return null;
  if (data.content.length === 0)
    return <DirectoryEmpty hasFilters={hasFilters} onClear={onClear} />;

  const highlightedUnitIds = unitId ? new Set([unitId]) : undefined;
  return (
    <>
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {data.content.map((entry) => (
          <DirectoryCard key={entry.id} entry={entry} highlightedUnitIds={highlightedUnitIds} />
        ))}
      </div>
      {data.totalElements > size && (
        <div className="flex justify-end">
          <Pagination
            current={page + 1}
            pageSize={size}
            total={data.totalElements}
            showSizeChanger
            pageSizeOptions={[20, 50, 100]}
            onChange={onPageChange}
          />
        </div>
      )}
    </>
  );
}
