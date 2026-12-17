import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf, withCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';
import { rolesQueryOptions, type Role } from '../../access';
import { buildTree, unitsQueryOptions, type Unit } from '../../organization';
import type { DownloadUrl } from './useDocuments';

export type FolderTree = components['schemas']['FolderTreeResponse'];
export type FolderRequest = components['schemas']['FolderRequest'];
export type FolderAclEntry = components['schemas']['FolderAclDto'];
export type FolderPermissions = components['schemas']['FolderPermissionsResponse'];
export type FolderPermissionsRequest = components['schemas']['FolderPermissionsRequest'];
export type LibraryDocument = components['schemas']['LibraryDocumentResponse'];
export type LibraryVersion = components['schemas']['LibraryVersionResponse'];
interface RoleOption {
  id: string;
  name: string;
}
interface UnitOption {
  id: string;
  name: string;
}
type Problem = components['schemas']['Problem'];

export const libraryKeys = {
  folders: (companyId: string | undefined) =>
    ['document', 'library', 'folders', companyId] as const,
  permissions: (folderId: string | undefined) =>
    ['document', 'library', 'permissions', folderId] as const,
  docs: (folderId: string | undefined, query: string) =>
    ['document', 'library', 'docs', folderId, query] as const,
  search: (companyId: string | undefined, query: string) =>
    ['document', 'library', 'search', companyId, query] as const,
  trash: (companyId: string | undefined) => ['document', 'library', 'trash', companyId] as const,
  versions: (documentId: string | undefined) =>
    ['document', 'library', 'versions', documentId] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

export function useFolderTree(companyId: string | undefined): UseQueryResult<FolderTree[]> {
  return useQuery({
    queryKey: libraryKeys.folders(companyId),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/document-folders', {
        params: { query: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useFolderPermissions(
  folderId: string | undefined,
): UseQueryResult<FolderPermissions> {
  return useQuery({
    queryKey: libraryKeys.permissions(folderId),
    enabled: Boolean(folderId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/document-folders/{folderId}/permissions', {
        params: { path: { folderId: folderId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useFolderDocuments(
  folderId: string | undefined,
  query: string,
): UseQueryResult<LibraryDocument[]> {
  return useQuery({
    queryKey: libraryKeys.docs(folderId, query),
    enabled: Boolean(folderId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/document-folders/{folderId}/documents', {
        params: { path: { folderId: folderId ?? '' }, query: query ? { q: query } : undefined },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useSearchLibrary(
  companyId: string | undefined,
  query: string,
  enabled: boolean,
): UseQueryResult<LibraryDocument[]> {
  return useQuery({
    queryKey: libraryKeys.search(companyId, query),
    enabled: Boolean(companyId) && enabled && query.trim().length > 0,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/library-documents/search', {
        params: { query: { companyId: companyId ?? '', q: query.trim() } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useLibraryTrash(
  companyId: string | undefined,
  enabled: boolean,
): UseQueryResult<LibraryDocument[]> {
  return useQuery({
    queryKey: libraryKeys.trash(companyId),
    enabled: Boolean(companyId) && enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/library-documents/trash', {
        params: { query: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useDocumentVersions(
  documentId: string | undefined,
): UseQueryResult<LibraryVersion[]> {
  return useQuery({
    queryKey: libraryKeys.versions(documentId),
    enabled: Boolean(documentId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/library-documents/{documentId}/versions', {
        params: { path: { documentId: documentId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

function toRoleOptions(roles: readonly Role[]): RoleOption[] {
  return roles.map((r) => ({ id: r.id, name: r.name }));
}

export function useCompanyRolesForAcl(
  companyId: string | undefined,
  enabled: boolean,
): UseQueryResult<RoleOption[]> {
  return useQuery({
    ...rolesQueryOptions(companyId),
    enabled: Boolean(companyId) && enabled,
    select: toRoleOptions,
  });
}

interface OrgTreeNode {
  id: string;
  name: string;
  children?: readonly OrgTreeNode[];
}

function flattenNestedUnits(nodes: readonly OrgTreeNode[], prefix = ''): UnitOption[] {
  const result: UnitOption[] = [];
  for (const n of nodes) {
    const label = prefix ? `${prefix} / ${n.name}` : n.name;
    result.push({ id: n.id, name: label });
    if (n.children && n.children.length > 0) {
      result.push(...flattenNestedUnits(n.children, label));
    }
  }
  return result;
}

function toAclUnitOptions(units: readonly Unit[]): UnitOption[] {
  const maybeNested = units as readonly OrgTreeNode[];
  if (maybeNested.some((node) => Array.isArray(node.children) && node.children.length > 0)) {
    return flattenNestedUnits(maybeNested);
  }
  const flattenTree = (nodes: ReturnType<typeof buildTree>, prefix = ''): UnitOption[] => {
    const out: UnitOption[] = [];
    for (const node of nodes) {
      const label = prefix ? `${prefix} / ${node.unit.name}` : node.unit.name;
      out.push({ id: node.unit.id, name: label });
      if (node.children.length > 0) {
        out.push(...flattenTree(node.children, label));
      }
    }
    return out;
  };
  return flattenTree(buildTree(units));
}

export function useCompanyUnitsForAcl(
  companyId: string | undefined,
  enabled: boolean,
): UseQueryResult<UnitOption[]> {
  return useQuery({
    ...unitsQueryOptions(companyId),
    enabled: Boolean(companyId) && enabled,
    select: toAclUnitOptions,
  });
}

export function useSaveFolder(
  companyId: string | undefined,
): UseMutationResult<FolderTree, Error, { id?: string; body: FolderRequest }> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      if (id) {
        const { data, error, response } = await api.PUT('/document-folders/{folderId}', {
          params: { path: { folderId: id } },
          body,
        });
        return data ?? fail(response, error);
      }
      const { data, error, response } = await api.POST('/document-folders', { body });
      return data ?? fail(response, error);
    },
    onSuccess: async () => {
      await qc.invalidateQueries({ queryKey: libraryKeys.folders(companyId) });
    },
  });
}

export function useDeleteFolder(
  companyId: string | undefined,
): UseMutationResult<void, Error, string> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (folderId) => {
      const { error, response } = await api.DELETE('/document-folders/{folderId}', {
        params: { path: { folderId } },
      });
      if (!response.ok) {
        fail(response, error);
      }
    },
    onSuccess: async () => {
      await qc.invalidateQueries({ queryKey: libraryKeys.folders(companyId) });
    },
  });
}

export function useSaveFolderPermissions(
  companyId: string | undefined,
): UseMutationResult<
  FolderPermissions,
  Error,
  { folderId: string; body: FolderPermissionsRequest }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ folderId, body }) => {
      const { data, error, response } = await api.PUT('/document-folders/{folderId}/permissions', {
        params: { path: { folderId } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: async (_, vars) => {
      await Promise.all([
        qc.invalidateQueries({ queryKey: libraryKeys.folders(companyId) }),
        qc.invalidateQueries({ queryKey: libraryKeys.permissions(vars.folderId) }),
      ]);
    },
  });
}

export function useUploadLibraryDocument(): UseMutationResult<
  LibraryDocument,
  Error,
  { folderId: string; file: File }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ folderId, file }) => {
      await ensureCsrf();
      const form = new FormData();
      form.append('file', file);
      const request = withCsrf(
        new Request(`/api/v1/document-folders/${folderId}/documents`, {
          method: 'POST',
          credentials: 'same-origin',
          body: form,
        }),
        document.cookie,
      );
      const response = await fetch(request);
      if (!response.ok) {
        const body = (await response.json().catch(() => undefined)) as Problem | undefined;
        fail(response, body);
      }
      return (await response.json()) as LibraryDocument;
    },
    onSuccess: async () => {
      await qc.invalidateQueries({ queryKey: ['document', 'library'] });
    },
  });
}

export function useRestoreLibraryVersion(): UseMutationResult<
  LibraryDocument,
  Error,
  { documentId: string; versionNumber: number }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ documentId, versionNumber }) => {
      const { data, error, response } = await api.POST(
        '/library-documents/{documentId}/versions/{versionNumber}/restore',
        { params: { path: { documentId, versionNumber } } },
      );
      return data ?? fail(response, error);
    },
    onSuccess: async () => {
      await qc.invalidateQueries({ queryKey: ['document', 'library'] });
    },
  });
}

export function useTrashAction(): UseMutationResult<
  void,
  Error,
  { action: 'trash' | 'restore' | 'purge'; documentId: string }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ action, documentId }) => {
      if (action === 'trash') {
        const { error, response } = await api.DELETE('/library-documents/{documentId}', {
          params: { path: { documentId } },
        });
        if (!response.ok) {
          fail(response, error);
        }
        return;
      }
      if (action === 'restore') {
        const { error, response } = await api.POST('/library-documents/{documentId}/restore', {
          params: { path: { documentId } },
        });
        if (!response.ok) {
          fail(response, error);
        }
        return;
      }
      const { error, response } = await api.DELETE('/library-documents/{documentId}/permanent', {
        params: { path: { documentId } },
      });
      if (!response.ok) {
        fail(response, error);
      }
    },
    onSuccess: async () => {
      await qc.invalidateQueries({ queryKey: ['document', 'library'] });
    },
  });
}

export async function fetchLibraryDownloadUrl(
  documentId: string,
  version?: number,
): Promise<DownloadUrl> {
  const { data, error, response } = await api.GET('/library-documents/{documentId}/download-url', {
    params: { path: { documentId }, query: version === undefined ? undefined : { version } },
  });
  return data ?? fail(response, error);
}
