import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type CustomField = components['schemas']['CustomField'];
export type CustomFieldRequest = components['schemas']['CustomFieldRequest'];
export type CustomFieldType = components['schemas']['CustomFieldType'];
type Problem = components['schemas']['Problem'];

export const CUSTOM_FIELD_TYPES: readonly CustomFieldType[] = ['TEXT', 'NUMBER', 'DATE', 'SELECT'];

export const customFieldKeys = {
  all: ['customFields'] as const,
  ofCompany: (companyId: string | undefined) => ['customFields', 'company', companyId] as const,
  mine: () => ['customFields', 'mine'] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Active custom fields of a company in display order (US-03); `mine` reads those of the caller's own company. */
export function useCustomFields(
  companyId: string | undefined,
  mine = false,
): UseQueryResult<CustomField[]> {
  return useQuery({
    queryKey: mine ? customFieldKeys.mine() : customFieldKeys.ofCompany(companyId),
    enabled: mine || Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = mine
        ? await api.GET('/employees/me/custom-fields')
        : await api.GET('/employees/custom-fields', {
            params: { query: { companyId: companyId ?? '' } },
          });
      return data ?? fail(response, error);
    },
  });
}

/** Adds (no id) or changes (with id) a custom field. */
export function useSaveCustomField(): UseMutationResult<
  CustomField,
  Error,
  { id?: string; body: CustomFieldRequest }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { data, error, response } = id
        ? await api.PUT('/employees/custom-fields/{id}', { params: { path: { id } }, body })
        : await api.POST('/employees/custom-fields', { body });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: customFieldKeys.all }),
  });
}

/** Hides a custom field; stored values are kept. */
export function useHideCustomField(): UseMutationResult<void, Error, string> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (id) => {
      await ensureCsrf();
      const { error, response } = await api.DELETE('/employees/custom-fields/{id}', {
        params: { path: { id } },
      });
      if (!response.ok) {
        fail(response, error);
      }
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: customFieldKeys.all }),
  });
}
