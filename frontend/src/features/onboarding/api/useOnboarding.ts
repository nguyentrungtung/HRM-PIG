import {
  keepPreviousData,
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { ApiError, api, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type ChecklistKind = components['schemas']['ChecklistKind'];
export type ChecklistStatus = components['schemas']['ChecklistStatus'];
export type AssigneeKind = components['schemas']['AssigneeKind'];
export type ReturnCondition = components['schemas']['ReturnCondition'];
export type AssigneeOptions = components['schemas']['AssigneeOptionsResponse'];
export type TemplateResponse = components['schemas']['TemplateResponse'];
export type TemplateRequest = components['schemas']['TemplateRequest'];
export type ChecklistSummary = components['schemas']['ChecklistSummaryResponse'];
export type ChecklistPage = components['schemas']['ChecklistPage'];
export type ChecklistDetail = components['schemas']['ChecklistDetailResponse'];
export type ChecklistItem = components['schemas']['ChecklistItemResponse'];
export type AssignedItem = components['schemas']['AssignedItemResponse'];
export type CompleteItemRequest = components['schemas']['CompleteChecklistItemRequest'];
export type AddItemRequest = components['schemas']['AddChecklistItemRequest'];
type Problem = components['schemas']['Problem'];

export const onboardingKeys = {
  all: ['onboarding'] as const,
  assignees: (companyId: string | undefined) => ['onboarding', 'assignees', companyId] as const,
  templates: (companyId: string | undefined, kind?: ChecklistKind) =>
    ['onboarding', 'templates', companyId, kind ?? 'ALL'] as const,
  checklists: (
    companyId: string | undefined,
    kind?: ChecklistKind,
    status?: ChecklistStatus,
    page = 0,
  ) => ['onboarding', 'checklists', companyId, kind ?? 'ALL', status ?? 'ALL', page] as const,
  mine: (companyId: string | undefined) => ['onboarding', 'mine', companyId] as const,
  employee: (employeeId: string | undefined) => ['onboarding', 'employee', employeeId] as const,
  one: (id: string | undefined) => ['onboarding', 'one', id] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

export function useOnboardingAssignees(
  companyId: string | undefined,
): UseQueryResult<AssigneeOptions> {
  return useQuery({
    queryKey: onboardingKeys.assignees(companyId),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/onboarding-assignees',
        {
          params: { path: { companyId: companyId ?? '' } },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useOnboardingTemplates(
  companyId: string | undefined,
  kind?: ChecklistKind,
): UseQueryResult<TemplateResponse[]> {
  return useQuery({
    queryKey: onboardingKeys.templates(companyId, kind),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/onboarding-templates',
        {
          params: { path: { companyId: companyId ?? '' }, query: { kind, includeInactive: true } },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useSaveTemplate(
  companyId: string,
): UseMutationResult<TemplateResponse, Error, { id?: string; body: TemplateRequest }> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { data, error, response } = id
        ? await api.PUT('/onboarding-templates/{id}', { params: { path: { id } }, body })
        : await api.POST('/companies/{companyId}/onboarding-templates', {
            params: { path: { companyId } },
            body,
          });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: onboardingKeys.all }),
  });
}

export function useChecklists(
  companyId: string | undefined,
  kind?: ChecklistKind,
  status?: ChecklistStatus,
  page = 0,
): UseQueryResult<ChecklistPage> {
  return useQuery({
    queryKey: onboardingKeys.checklists(companyId, kind, status, page),
    enabled: Boolean(companyId),
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/checklists', {
        params: { path: { companyId: companyId ?? '' }, query: { kind, status, page, size: 20 } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useMyChecklistItems(companyId: string | undefined): UseQueryResult<AssignedItem[]> {
  return useQuery({
    queryKey: onboardingKeys.mine(companyId),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/onboarding-items/mine',
        {
          params: { path: { companyId: companyId ?? '' } },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useEmployeeChecklists(
  employeeId: string | undefined,
): UseQueryResult<ChecklistDetail[]> {
  return useQuery({
    queryKey: onboardingKeys.employee(employeeId),
    enabled: Boolean(employeeId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/employees/{employeeId}/checklists', {
        params: { path: { employeeId: employeeId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useChecklist(id: string | undefined): UseQueryResult<ChecklistDetail> {
  return useQuery({
    queryKey: onboardingKeys.one(id),
    enabled: Boolean(id),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/checklists/{id}', {
        params: { path: { id: id ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export type ChecklistAction =
  | { kind: 'complete'; itemId: string; body?: CompleteItemRequest }
  | { kind: 'skip'; itemId: string; reason: string }
  | { kind: 'close' }
  | { kind: 'syncAssets' }
  | { kind: 'addItem'; body: AddItemRequest };

export function useChecklistAction(
  checklistId: string,
): UseMutationResult<ChecklistDetail, Error, ChecklistAction> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (action) => {
      await ensureCsrf();
      const { data, error, response } =
        action.kind === 'complete'
          ? await api.POST('/checklists/{id}/items/{itemId}/complete', {
              params: { path: { id: checklistId, itemId: action.itemId } },
              body: action.body,
            })
          : action.kind === 'skip'
            ? await api.POST('/checklists/{id}/items/{itemId}/skip', {
                params: { path: { id: checklistId, itemId: action.itemId } },
                body: { reason: action.reason },
              })
            : action.kind === 'close'
              ? await api.POST('/checklists/{id}/close', { params: { path: { id: checklistId } } })
              : action.kind === 'syncAssets'
                ? await api.POST('/checklists/{id}/sync-assets', {
                    params: { path: { id: checklistId } },
                  })
                : await api.POST('/checklists/{id}/items', {
                    params: { path: { id: checklistId } },
                    body: action.body,
                  });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: onboardingKeys.all }),
  });
}
