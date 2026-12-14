import {
  keepPreviousData,
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { ApiError, api, ensureCsrf, withCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type AssetType = components['schemas']['AssetTypeResponse'];
export type AssetTypeRequest = components['schemas']['AssetTypeRequest'];
export type Asset = components['schemas']['AssetResponse'];
export type AssetRequest = components['schemas']['AssetRequest'];
export type AssetPage = components['schemas']['AssetPage'];
export type AssetStatus = components['schemas']['AssetStatus'];
export type AssetCondition = components['schemas']['AssetCondition'];
export type AssetStatusChange = components['schemas']['AssetStatusChange'];
export type AssetEvent = components['schemas']['AssetEventResponse'];
export type AssetAssignRequest = components['schemas']['AssetAssignRequest'];
export type AssetReturnRequest = components['schemas']['AssetReturnRequest'];
export type AssetStatusRequest = components['schemas']['AssetStatusRequest'];
type Problem = components['schemas']['Problem'];

export const ASSET_STATUSES: readonly AssetStatus[] = [
  'IN_STOCK',
  'IN_USE',
  'BROKEN',
  'LOST',
  'DISPOSED',
];
/** Most labels printed at once: 10 A4 sheets of 24 (TASK-060). */
export const MAX_LABELS = 240;
export const MAX_PHOTO_BYTES = 5 * 1024 * 1024;

export interface AssetFilter {
  typeId?: string;
  status?: AssetStatus;
  unitId?: string;
  q?: string;
}

export const assetKeys = {
  all: ['asset'] as const,
  types: (companyId: string | undefined, includeInactive: boolean) =>
    ['asset', 'types', companyId, includeInactive] as const,
  list: (companyId: string | undefined, filter: AssetFilter, page: number, size: number) =>
    ['asset', 'list', companyId, filter, page, size] as const,
  byIds: (companyId: string | undefined, ids: readonly string[]) =>
    ['asset', 'ids', companyId, ids] as const,
  one: (id: string | undefined) => ['asset', 'one', id] as const,
  events: (id: string | undefined) => ['asset', 'events', id] as const,
  mine: ['asset', 'mine'] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** URL of an asset's photo (the backend streams it after the permission check). */
export function assetPhotoUrl(id: string, version: number): string {
  return `${window.location.origin}/api/v1/assets/${encodeURIComponent(id)}/photo?v=${String(version)}`;
}

export function useAssetTypes(
  companyId: string | undefined,
  includeInactive = false,
): UseQueryResult<AssetType[]> {
  return useQuery({
    queryKey: assetKeys.types(companyId, includeInactive),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/asset-types', {
        params: { query: { companyId: companyId ?? '', includeInactive } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useSaveAssetType(
  companyId: string,
): UseMutationResult<AssetType, Error, { id?: string; body: AssetTypeRequest }> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { data, error, response } = id
        ? await api.PUT('/asset-types/{id}', { params: { path: { id } }, body })
        : await api.POST('/asset-types', { params: { query: { companyId } }, body });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: assetKeys.all }),
  });
}

export function useAssets(
  companyId: string | undefined,
  filter: AssetFilter,
  page: number,
  size: number,
): UseQueryResult<AssetPage> {
  return useQuery({
    queryKey: assetKeys.list(companyId, filter, page, size),
    enabled: Boolean(companyId),
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/assets', {
        params: {
          query: {
            companyId: companyId ?? '',
            typeId: filter.typeId,
            status: filter.status,
            unitId: filter.unitId,
            q: filter.q?.trim() ? filter.q.trim() : undefined,
            page,
            size,
          },
        },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Ids sent per request: keeps the query string far below the server's 8 KB header limit. */
const IDS_PER_REQUEST = 50;

/** Exactly these assets, in the order given, for the label sheet. */
export function useAssetsByIds(
  companyId: string | undefined,
  ids: readonly string[],
): UseQueryResult<Asset[]> {
  return useQuery({
    queryKey: assetKeys.byIds(companyId, ids),
    enabled: Boolean(companyId) && ids.length > 0,
    queryFn: async () => {
      const chunks: string[][] = [];
      for (let i = 0; i < ids.length; i += IDS_PER_REQUEST) {
        chunks.push(ids.slice(i, i + IDS_PER_REQUEST));
      }
      const pages = await Promise.all(
        chunks.map(async (chunk) => {
          const { data, error, response } = await api.GET('/assets', {
            params: {
              query: { companyId: companyId ?? '', ids: chunk, page: 0, size: chunk.length },
            },
          });
          return data ? data.content : fail(response, error);
        }),
      );
      const byId = new Map(pages.flat().map((a) => [a.id, a]));
      return ids.flatMap((id) => {
        const found = byId.get(id);
        return found ? [found] : [];
      });
    },
  });
}

export function useAsset(id: string | undefined): UseQueryResult<Asset> {
  return useQuery({
    queryKey: assetKeys.one(id),
    enabled: Boolean(id),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/assets/{id}', {
        params: { path: { id: id ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useAssetEvents(
  id: string | undefined,
  enabled = true,
): UseQueryResult<AssetEvent[]> {
  return useQuery({
    queryKey: assetKeys.events(id),
    enabled: Boolean(id) && enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/assets/{id}/events', {
        params: { path: { id: id ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useMyAssets(): UseQueryResult<Asset[]> {
  return useQuery({
    queryKey: assetKeys.mine,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/assets/mine');
      return data ?? fail(response, error);
    },
  });
}

export function useSaveAsset(
  companyId: string,
): UseMutationResult<Asset, Error, { id?: string; body: AssetRequest }> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { data, error, response } = id
        ? await api.PUT('/assets/{id}', { params: { path: { id } }, body })
        : await api.POST('/assets', { params: { query: { companyId } }, body });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: assetKeys.all }),
  });
}

export type AssetAction =
  | { kind: 'assign'; body: AssetAssignRequest }
  | { kind: 'return'; body: AssetReturnRequest }
  | { kind: 'status'; body: AssetStatusRequest };

/** Assign, take back or change the status of one asset. */
export function useAssetAction(id: string): UseMutationResult<Asset, Error, AssetAction> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (action: AssetAction) => {
      await ensureCsrf();
      const path = { params: { path: { id } } };
      const { data, error, response } =
        action.kind === 'assign'
          ? await api.POST('/assets/{id}/assignment', { ...path, body: action.body })
          : action.kind === 'return'
            ? await api.POST('/assets/{id}/return', { ...path, body: action.body })
            : await api.POST('/assets/{id}/status', { ...path, body: action.body });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: assetKeys.all }),
  });
}

export function useUploadAssetPhoto(id: string): UseMutationResult<Asset, Error, File> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (file: File) => {
      await ensureCsrf();
      const form = new FormData();
      form.append('file', file);
      const url = `${window.location.origin}/api/v1/assets/${encodeURIComponent(id)}/photo`;
      const req = withCsrf(
        new Request(url, { method: 'POST', credentials: 'include', body: form }),
        document.cookie,
      );
      const res = await globalThis.fetch(req);
      if (!res.ok) {
        const problem = (await res.json().catch(() => undefined)) as Problem | undefined;
        fail(res, problem);
      }
      return (await res.json()) as Asset;
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: assetKeys.all }),
  });
}
