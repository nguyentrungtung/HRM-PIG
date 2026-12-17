import { Alert, Button, Card, Empty, Select, Skeleton, Typography } from 'antd';
import { useRef, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import {
  downloadMyPayslipPdf,
  useMyPayslip,
  useMyPayslips,
  type MyPayslipSummary,
} from '../api/useMyPayslips';
import { PayrollErrorAlert } from '../components/PayrollErrorAlert';
import { PayslipBreakdownView } from '../components/PayslipBreakdownView';

function ErrorRetry({ onRetry }: { onRetry: () => void }): ReactElement {
  const { t } = useTranslation();
  return (
    <Alert
      type="error"
      showIcon
      title={t('payroll.errors.failed')}
      action={
        <Button size="small" onClick={onRetry}>
          {t('common.retry')}
        </Button>
      }
    />
  );
}

function PayslipDetailCard({ payslipId }: { payslipId: string }): ReactElement {
  const detail = useMyPayslip(payslipId);
  const [busy, setBusy] = useState(false);
  const [pdfErr, setPdfErr] = useState<Error | null>(null);
  const lock = useRef(false);
  if (detail.isLoading) return <Skeleton active paragraph={{ rows: 6 }} />;
  if (detail.isError || !detail.data) {
    return (
      <ErrorRetry
        onRetry={() => {
          void detail.refetch();
        }}
      />
    );
  }
  const slip = detail.data;
  const onDownload = (): void => {
    if (lock.current) return;
    lock.current = true;
    setBusy(true);
    setPdfErr(null);
    void downloadMyPayslipPdf(slip.id, slip.month)
      .catch((e: unknown) => {
        setPdfErr(e instanceof Error ? e : new Error(String(e)));
      })
      .finally(() => {
        lock.current = false;
        setBusy(false);
      });
  };
  return (
    <Card>
      <PayrollErrorAlert error={pdfErr} />
      <PayslipBreakdownView payslip={slip} downloadingPdf={busy} onDownloadPdf={onDownload} />
    </Card>
  );
}

function pickId(
  list: readonly MyPayslipSummary[],
  chosen: string | undefined,
  monthParam: string | null,
) {
  if (chosen && list.some((x) => x.id === chosen)) return chosen;
  if (monthParam) {
    const byMonth = list.find((x) => x.month === monthParam);
    if (byMonth) return byMonth.id;
  }
  return list[0]?.id;
}

/** Employee self-service closed payslips viewer and Vietnamese PDF download (US-36, AC8-AC9). */
export function MyPayslipsPage(): ReactElement {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const listQ = useMyPayslips();
  const [chosenId, setChosenId] = useState<string | undefined>(undefined);
  const list = listQ.data ?? [];
  const activeId = pickId(list, chosenId, params.get('month'));
  const onPick = (id: string): void => {
    setChosenId(id);
    const hit = list.find((x) => x.id === id);
    if (hit) setParams({ month: hit.month }, { replace: true });
  };
  return (
    <div className="min-w-0 max-w-full space-y-4 overflow-x-hidden">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <Typography.Title level={3} className="m-0!">
            {t('payroll.myPayslips.title')}
          </Typography.Title>
          <Typography.Text type="secondary">{t('payroll.myPayslips.subtitle')}</Typography.Text>
        </div>
        {list.length > 0 ? (
          <Select
            className="w-48"
            aria-label={t('payroll.myPayslips.selectMonth')}
            value={activeId}
            onChange={onPick}
            options={list.map((s) => ({ value: s.id, label: s.month }))}
          />
        ) : null}
      </div>
      {listQ.isLoading ? (
        <Skeleton active paragraph={{ rows: 5 }} />
      ) : listQ.isError ? (
        <ErrorRetry
          onRetry={() => {
            void listQ.refetch();
          }}
        />
      ) : !activeId ? (
        <Empty description={t('payroll.myPayslips.empty')} />
      ) : (
        <PayslipDetailCard payslipId={activeId} />
      )}
    </div>
  );
}
