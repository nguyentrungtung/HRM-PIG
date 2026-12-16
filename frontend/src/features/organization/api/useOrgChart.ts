import { useQuery, type UseQueryResult } from '@tanstack/react-query';
import { api, ApiError } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type OrgChartResponse = components['schemas']['OrgChartResponse'];
export type OrgChartCompany = components['schemas']['OrgChartCompany'];
export type OrgChartUnit = components['schemas']['OrgChartUnit'];

export interface OrgChartTreeNode {
  unit: OrgChartUnit;
  children: OrgChartTreeNode[];
}

export interface CompanyOrgTree {
  company: OrgChartCompany;
  roots: OrgChartTreeNode[];
}

export const orgChartKeys = {
  all: ['orgChart'] as const,
  chart: (companyId?: string) => [...orgChartKeys.all, companyId ?? 'all'] as const,
};

function fail(response: Response, error: components['schemas']['Problem'] | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Loads the group-wide organization chart (optionally filtered to one company). */
export function useOrgChart(companyId?: string): UseQueryResult<OrgChartResponse> {
  return useQuery({
    queryKey: orgChartKeys.chart(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/org-chart', {
        params: { query: companyId ? { companyId } : {} },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Normalizes Vietnamese text for case- and accent-insensitive client-side unit search. */
export function normalizeVi(text: string): string {
  return text
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[đĐ]/g, 'd')
    .toLowerCase()
    .trim();
}

/** Groups flat units by company and links parent -> children trees. */
export function buildOrgChartTrees(data: OrgChartResponse): CompanyOrgTree[] {
  const nodes = new Map<string, OrgChartTreeNode>();
  for (const unit of data.units) {
    nodes.set(unit.id, { unit, children: [] });
  }
  const rootsByCompany = new Map<string, OrgChartTreeNode[]>();
  for (const node of nodes.values()) {
    const parent = node.unit.parentId ? nodes.get(node.unit.parentId) : undefined;
    if (parent) {
      parent.children.push(node);
    } else {
      const list = rootsByCompany.get(node.unit.companyId) ?? [];
      list.push(node);
      rootsByCompany.set(node.unit.companyId, list);
    }
  }
  return data.companies.map((company) => ({
    company,
    roots: rootsByCompany.get(company.id) ?? [],
  }));
}

/** Collects ids of units matching `query` and all of their ancestor unit ids so branches auto-open. */
export function findMatchedAndAncestors(
  units: readonly OrgChartUnit[],
  query: string,
): { matchedIds: Set<string>; ancestorIds: Set<string> } {
  const normalized = normalizeVi(query);
  if (!normalized) {
    return { matchedIds: new Set(), ancestorIds: new Set() };
  }
  const byId = new Map<string, OrgChartUnit>();
  for (const unit of units) {
    byId.set(unit.id, unit);
  }
  const matchedIds = new Set<string>();
  const ancestorIds = new Set<string>();
  for (const unit of units) {
    if (matchesUnitQuery(unit, normalized)) {
      matchedIds.add(unit.id);
      collectAncestors(byId, unit.parentId, ancestorIds);
    }
  }
  return { matchedIds, ancestorIds };
}

function matchesUnitQuery(unit: OrgChartUnit, normalizedQuery: string): boolean {
  return (
    normalizeVi(unit.name).includes(normalizedQuery) ||
    normalizeVi(unit.code).includes(normalizedQuery)
  );
}

function collectAncestors(
  byId: ReadonlyMap<string, OrgChartUnit>,
  startParentId: string | null | undefined,
  ancestorIds: Set<string>,
): void {
  let currentParentId = startParentId;
  while (currentParentId) {
    if (ancestorIds.has(currentParentId)) break;
    ancestorIds.add(currentParentId);
    currentParentId = byId.get(currentParentId)?.parentId ?? null;
  }
}

/** Collects ids of `unitId` and all descendant units in `units`. */
export function unitSubtreeIds(units: readonly OrgChartUnit[], rootId: string): Set<string> {
  const ids = new Set([rootId]);
  let grew = true;
  while (grew) {
    grew = addDirectChildren(units, ids);
  }
  return ids;
}

function addDirectChildren(units: readonly OrgChartUnit[], ids: Set<string>): boolean {
  let grew = false;
  for (const unit of units) {
    if (unit.parentId && ids.has(unit.parentId) && !ids.has(unit.id)) {
      ids.add(unit.id);
      grew = true;
    }
  }
  return grew;
}
