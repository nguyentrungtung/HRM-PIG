import { PlayCircleOutlined } from '@ant-design/icons';
import {
  Alert,
  Button,
  Card,
  Collapse,
  DatePicker,
  Empty,
  Form,
  InputNumber,
  Skeleton,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import dayjs, { type Dayjs } from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { MoneyInput } from '../../../shared/ui/MoneyInput';
import { formatVnd } from '../../../shared/ui/money';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import {
  useDryRunFormula,
  usePayrollVariables,
  type DryRunItem,
  type DryRunResponse,
  type PayrollVariable,
} from '../api/usePayroll';
import { PayrollEmployeeSelect } from '../components/PayrollEmployeeSelect';
import { PayrollErrorAlert } from '../components/PayrollErrorAlert';

function dryRunColumns(t: TFunction): ColumnsType<DryRunItem> {
  return [
    { title: t('payroll.dryRun.columns.name'), dataIndex: 'name', width: 200 },
    {
      title: t('payroll.dryRun.columns.expression'),
      dataIndex: 'expression',
      render: (expr: string) => <code className="font-mono text-xs">{expr}</code>,
    },
    {
      title: t('payroll.dryRun.columns.inputs'),
      dataIndex: 'inputsUsed',
      render: (inputs: Record<string, number>) => (
        <Space wrap size={4}>
          {Object.entries(inputs).map(([k, val]) => (
            <Tag key={k}>
              {k} = {new Intl.NumberFormat('vi-VN').format(val)}
            </Tag>
          ))}
        </Space>
      ),
    },
    {
      title: t('payroll.dryRun.columns.amount'),
      dataIndex: 'amount',
      align: 'right',
      width: 160,
      render: (val: number) => <span className="font-semibold">{formatVnd(val)}</span>,
    },
  ];
}

function OverridesPanel({
  variables,
  overrides,
  onChange,
}: {
  variables: readonly PayrollVariable[];
  overrides: Record<string, number | null>;
  onChange: (code: string, value: number | null) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Collapse
      className="mt-4"
      items={[
        {
          key: 'overrides',
          label: t('payroll.dryRun.overridesTitle'),
          children: (
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
              {variables.map((v) => (
                <Form.Item key={v.code} label={`${v.label} (${v.code})`} className="mb-0">
                  {v.valueKind === 'MONEY' ? (
                    <MoneyInput
                      value={overrides[v.code] ?? undefined}
                      onChange={(next) => {
                        onChange(v.code, next);
                      }}
                    />
                  ) : (
                    <InputNumber<number>
                      className="w-full"
                      min={0}
                      value={overrides[v.code] ?? undefined}
                      onChange={(next) => {
                        onChange(v.code, next);
                      }}
                    />
                  )}
                </Form.Item>
              ))}
            </div>
          ),
        },
      ]}
    />
  );
}

function DryRunResultCard({ result }: { result: DryRunResponse | null }): ReactElement {
  const { t } = useTranslation();
  if (!result) {
    return (
      <Card>
        <Empty description={t('payroll.dryRun.empty')} />
      </Card>
    );
  }
  const statusLabel = t(`payroll.dryRun.timesheetStatuses.${result.timesheetStatus}`, {
    defaultValue: result.timesheetStatus,
  });
  return (
    <Card
      title={`${t('payroll.dryRun.resultsTitle')} — ${result.employeeName} (${result.employeeCode})`}
      extra={
        <Tag color={result.timesheetStatus === 'CLOSED' ? 'green' : 'gold'}>
          {t('payroll.dryRun.timesheetSource', { status: statusLabel })}
        </Tag>
      }
    >
      <Table
        rowKey="code"
        dataSource={result.items}
        pagination={false}
        scroll={{ x: 'max-content' }}
        columns={dryRunColumns(t)}
      />
    </Card>
  );
}

function sanitizeOverrides(overrides: Record<string, number | null>): Record<string, number> {
  const clean: Record<string, number> = {};
  for (const [k, v] of Object.entries(overrides)) {
    if (typeof v === 'number' && Number.isFinite(v)) {
      clean[k] = v;
    }
  }
  return clean;
}

interface DryRunControlsProps {
  companyId: string;
  employeeId: string | null;
  month: Dayjs;
  empError: string | null;
  running: boolean;
  variables: readonly PayrollVariable[];
  overrides: Record<string, number | null>;
  onEmployeeChange: (next: string | null) => void;
  onMonthChange: (next: Dayjs) => void;
  onOverrideChange: (code: string, value: number | null) => void;
  onRun: () => void;
}

function DryRunControlsCard({
  companyId,
  employeeId,
  month,
  empError,
  running,
  variables,
  overrides,
  onEmployeeChange,
  onMonthChange,
  onOverrideChange,
  onRun,
}: DryRunControlsProps): ReactElement {
  const { t } = useTranslation();
  return (
    <Card className="mb-4">
      <Form layout="vertical" component="div">
        <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
          <Form.Item
            htmlFor="dry-run-employee"
            label={t('payroll.dryRun.employee')}
            required
            validateStatus={empError ? 'error' : undefined}
            help={empError}
            className="mb-0"
          >
            <PayrollEmployeeSelect
              id="dry-run-employee"
              companyId={companyId}
              value={employeeId}
              onChange={onEmployeeChange}
            />
          </Form.Item>
          <Form.Item htmlFor="dry-run-month" label={t('payroll.dryRun.month')} className="mb-0">
            <DatePicker
              id="dry-run-month"
              picker="month"
              format="MM/YYYY"
              allowClear={false}
              className="w-full"
              value={month}
              onChange={(next) => {
                if (next) onMonthChange(next);
              }}
            />
          </Form.Item>
          <div className="flex items-end">
            <Button type="primary" icon={<PlayCircleOutlined />} loading={running} onClick={onRun}>
              {t('payroll.dryRun.run')}
            </Button>
          </div>
        </div>
        <OverridesPanel variables={variables} overrides={overrides} onChange={onOverrideChange} />
      </Form>
    </Card>
  );
}

function FormulaDryRunContent({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const variablesQuery = usePayrollVariables(companyId);
  const dryRunMutation = useDryRunFormula(companyId);
  const [employeeId, setEmployeeId] = useState<string | null>(null);
  const [month, setMonth] = useState<Dayjs>(() => dayjs());
  const [overrides, setOverrides] = useState<Record<string, number | null>>({});
  const [empError, setEmpError] = useState<string | null>(null);
  const [result, setResult] = useState<DryRunResponse | null>(null);

  const handleRun = (): void => {
    if (!employeeId) {
      setEmpError(t('payroll.dryRun.employeeRequired'));
      return;
    }
    setEmpError(null);
    dryRunMutation.mutate(
      {
        employeeId,
        month: month.format('YYYY-MM'),
        variableOverrides: sanitizeOverrides(overrides),
      },
      {
        onSuccess: (res) => {
          setResult(res);
        },
      },
    );
  };

  return (
    <div className="min-w-0 max-w-full">
      <Typography.Title level={3} className="mb-4">
        {t('payroll.dryRun.title')}
      </Typography.Title>
      <Alert className="mb-4" type="info" showIcon title={t('payroll.dryRun.notice')} />
      <PayrollErrorAlert error={dryRunMutation.error} />
      <DryRunControlsCard
        companyId={companyId}
        employeeId={employeeId}
        month={month}
        empError={empError}
        running={dryRunMutation.isPending}
        variables={(variablesQuery.data ?? []).filter((v) => v.group !== 'CONFIG')}
        overrides={overrides}
        onEmployeeChange={(next) => {
          setEmployeeId(next);
          if (next) setEmpError(null);
        }}
        onMonthChange={setMonth}
        onOverrideChange={(code, value) => {
          setOverrides((prev) => ({ ...prev, [code]: value }));
        }}
        onRun={handleRun}
      />
      <DryRunResultCard result={result} />
    </div>
  );
}

/** Read-only dry-run evaluator for one employee and month (US-31, AC4, AC5). */
export function FormulaDryRunPage(): ReactElement | null {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const me = useMe();
  if (!companyId) return null;
  if (me.isLoading) return <Skeleton active paragraph={{ rows: 3 }} />;
  if (!can(me.data, companyId, 'PAYROLL:VIEW')) {
    return <Alert type="error" showIcon title={t('payroll.errors.forbidden')} />;
  }
  return <FormulaDryRunContent key={companyId} companyId={companyId} />;
}
