import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type ReidentifyRequest = components['schemas']['ReidentifyRequest'];
export type ReidentifyResponse = components['schemas']['ReidentifyResponse'];
export type PrivacySettingsRequest = components['schemas']['PrivacySettingsRequest'];
export type PrivacySettingsResponse = components['schemas']['PrivacySettingsResponse'];
type Problem = components['schemas']['Problem'];

export const privacyKeys = {
  settings: (companyId: string | undefined) => ['privacy', 'settings', companyId] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Look up the decrypted identity of a pseudonymized employee (POST /employees/reidentify). */
export function useReidentifyEmployee(): UseMutationResult<
  ReidentifyResponse,
  Error,
  ReidentifyRequest
> {
  return useMutation({
    mutationFn: async (body: ReidentifyRequest) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/employees/reidentify', {
        body,
      });
      return data ?? fail(response, error);
    },
  });
}

/** Read the company pseudonymization retention threshold (GET /companies/{companyId}/privacy-settings). */
export function usePrivacySettings(
  companyId: string | undefined,
  enabled = true,
): UseQueryResult<PrivacySettingsResponse> {
  return useQuery({
    queryKey: privacyKeys.settings(companyId),
    enabled: Boolean(companyId) && enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/privacy-settings', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Update the company pseudonymization retention threshold (PUT /companies/{companyId}/privacy-settings). */
export function useUpdatePrivacySettings(
  companyId: string,
): UseMutationResult<PrivacySettingsResponse, Error, PrivacySettingsRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body: PrivacySettingsRequest) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/companies/{companyId}/privacy-settings', {
        params: { path: { companyId } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: (saved) => {
      qc.setQueryData(privacyKeys.settings(companyId), saved);
    },
  });
}
