import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type RequestType = components['schemas']['RequestType'];
export type RequestTypeRequest = components['schemas']['RequestTypeRequest'];
export type RequestTypeField = components['schemas']['RequestTypeField'];
export type FieldType = components['schemas']['FieldType'];
export type RouteStep = components['schemas']['RouteStep'];
export type ApproverKind = components['schemas']['ApproverKind'];
export type ConditionOperator = components['schemas']['ConditionOperator'];
export type RoutePreview = components['schemas']['RoutePreview'];
export type PreviewStep = components['schemas']['PreviewStep'];
export type RoutePreviewRequest = components['schemas']['RoutePreviewRequest'];
type Problem = components['schemas']['Problem'];

export const FIELD_TYPES: readonly FieldType[] = [
  'TEXT',
  'NUMBER',
  'DATE',
  'DATE_RANGE',
  'SELECT',
  'FILE',
];
export const APPROVER_KINDS: readonly ApproverKind[] = [
  'DIRECT_MANAGER',
  'UNIT_HEAD',
  'PARENT_UNIT_HEAD',
  'COMPANY_HR',
  'EMPLOYEE',
];
const ALL_OPERATORS: readonly ConditionOperator[] = ['EQ', 'NE', 'GT', 'GE', 'LT', 'LE'];

/** Operators a condition on a field of this type may use (TASK-026 Q4): all six on numbers, = / ≠ on choices. */
export function operatorsFor(type: FieldType | undefined): readonly ConditionOperator[] {
  if (type === 'NUMBER') {
    return ALL_OPERATORS;
  }
  return type === 'SELECT' ? ['EQ', 'NE'] : [];
}

/** Fields a step condition may test: saved number and select fields. */
export function conditionFields(fields: readonly RequestTypeField[]): RequestTypeField[] {
  return fields.filter((field) => field.type === 'NUMBER' || field.type === 'SELECT');
}

export const workflowKeys = {
  all: ['workflow'] as const,
  types: (companyId: string) => [...workflowKeys.all, 'types', companyId] as const,
  type: (id: string) => [...workflowKeys.all, 'type', id] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Request types of a company, templates first (US-11). */
export function useRequestTypes(companyId: string | undefined): UseQueryResult<RequestType[]> {
  return useQuery({
    queryKey: workflowKeys.types(companyId ?? ''),
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/request-types', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useRequestType(id: string | undefined): UseQueryResult<RequestType> {
  return useQuery({
    queryKey: workflowKeys.type(id ?? ''),
    enabled: id !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/request-types/{id}', {
        params: { path: { id: id ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export type RequestTypeChange =
  | { kind: 'create'; companyId: string; body: RequestTypeRequest }
  | { kind: 'update'; id: string; body: RequestTypeRequest }
  | { kind: 'activate' | 'deactivate' | 'delete'; id: string };

interface Answer {
  data?: RequestType;
  error?: Problem;
  response: Response;
}

function request(change: RequestTypeChange): Promise<Answer> {
  if (change.kind === 'create') {
    return api.POST('/companies/{companyId}/request-types', {
      params: { path: { companyId: change.companyId } },
      body: change.body,
    });
  }
  const path = { params: { path: { id: change.id } } };
  switch (change.kind) {
    case 'update':
      return api.PUT('/request-types/{id}', { ...path, body: change.body });
    case 'activate':
      return api.POST('/request-types/{id}/activate', path);
    case 'deactivate':
      return api.POST('/request-types/{id}/deactivate', path);
    case 'delete':
      return api.DELETE('/request-types/{id}', path);
  }
}

async function send(change: RequestTypeChange): Promise<RequestType | null> {
  const { data, error, response } = await request(change);
  if (!response.ok) {
    fail(response, error);
  }
  return data ?? null;
}

/** Every change of a request type (US-11, US-12); lists and details reload afterwards, also after errors. */
export function useChangeRequestType(): UseMutationResult<
  RequestType | null,
  Error,
  RequestTypeChange
> {
  const queryClient = useQueryClient();
  const refresh = (): Promise<void> =>
    queryClient.invalidateQueries({ queryKey: workflowKeys.all });
  return useMutation({
    mutationFn: async (change) => {
      await ensureCsrf();
      return send(change);
    },
    onSuccess: refresh,
    onError: () => {
      void refresh();
    },
  });
}

/** Who would approve a request of an employee (AC4–AC8); stores nothing. */
export function usePreviewRoute(
  id: string,
): UseMutationResult<RoutePreview, Error, RoutePreviewRequest> {
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/request-types/{id}/route-preview', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
  });
}
