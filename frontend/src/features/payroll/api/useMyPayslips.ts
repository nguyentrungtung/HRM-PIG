import { useQuery, type UseQueryResult } from '@tanstack/react-query';
import { ApiError, api } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';
import { useMe } from '../../identity';
import { downloadPayrollBinary, type PayslipDetail } from './usePayrollRuns';

export type MyPayslipSummary = components['schemas']['MyPayslipSummaryResponse'];

type Problem = components['schemas']['Problem'];

export const myPayslipKeys = {
  list: (accountId: string | undefined) => ['payroll', accountId, 'myPayslips'] as const,
  detail: (accountId: string | undefined, payslipId: string | undefined) =>
    ['payroll', accountId, 'myPayslip', payslipId] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

export function useMyPayslips(): UseQueryResult<MyPayslipSummary[]> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: myPayslipKeys.list(accountId),
    enabled: Boolean(accountId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/my-payslips');
      return data ?? fail(response, error);
    },
  });
}

export function useMyPayslip(payslipId: string | undefined): UseQueryResult<PayslipDetail> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: myPayslipKeys.detail(accountId, payslipId),
    enabled: Boolean(accountId) && Boolean(payslipId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/my-payslips/{payslipId}', {
        params: { path: { payslipId: payslipId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function downloadMyPayslipPdf(payslipId: string, month: string): Promise<void> {
  return downloadPayrollBinary(`/my-payslips/${payslipId}/pdf`, `phieu-luong-${month}.pdf`);
}
