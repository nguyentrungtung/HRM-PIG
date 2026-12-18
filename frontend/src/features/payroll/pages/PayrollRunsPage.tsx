import { EyeOutlined, PlusOutlined } from '@ant-design/icons';
import { Alert, Button, DatePicker, Empty, Form, Modal, Skeleton, Table, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import dayjs, { type Dayjs } from 'dayjs';
import type { TFunction } from 'i18next';
import { useEffect, useRef, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { formatVnd } from '../../../shared/ui/money';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { useCreatePayrollRun, usePayrollRuns, type PayrollRunSummary } from '../api/usePayrollRuns';
import { PayrollErrorAlert } from '../components/PayrollErrorAlert';
import { PayrollCalcTag, PayrollStatusTag } from '../components/PayslipBreakdownView';

const vnd = (v: number): ReactElement => <span className="font-mono">{formatVnd(v)}</span>;

function runColumns(t: TFunction, onView: (id: string) => void): ColumnsType<PayrollRunSummary> {
  return [
    {
      title: t('payroll.runs.month'),
      dataIndex: 'month',
      render: (m: string) => <strong>{m}</strong>,
    },
    {
      title: t('payroll.runs.status'),
      dataIndex: 'status',
      render: (s: PayrollRunSummary['status']) => <PayrollStatusTag status={s} />,
    },
    {
      title: t('payroll.runs.calcStatus'),
      dataIndex: 'calcStatus',
      render: (c: PayrollRunSummary['calcStatus']) => <PayrollCalcTag status={c} />,
    },
    { title: t('payroll.runs.employees'), dataIndex: 'totalEmployees', align: 'right' },
    { title: t('payroll.runs.totalGross'), dataIndex: 'totalGross', align: 'right', render: vnd },
    { title: t('payroll.runs.totalPit'), dataIndex: 'totalPit', align: 'right', render: vnd },
    {
      title: t('payroll.runs.totalNet'),
      dataIndex: 'totalNet',
      align: 'right',
      render: (v: number) => <strong className="font-mono">{formatVnd(v)}</strong>,
    },
    {
      title: t('payroll.runs.cols.actions'),
      render: (_, r) => (
        <Button
          size="small"
          icon={<EyeOutlined />}
          onClick={() => {
            onView(r.id);
          }}
        >
          {t('payroll.runs.viewDetail')}
        </Button>
      ),
    },
  ];
}

function CreateRunModal(props: {
  open: boolean;
  companyId: string | undefined;
  onClose: () => void;
  onCreated: (id: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const createRun = useCreatePayrollRun(props.companyId);
  const [form] = Form.useForm<{ month: Dayjs }>();
  const lock = useRef(false);
  const { reset } = createRun;

  useEffect(() => {
    if (!props.open) return;
    reset();
    form.setFieldsValue({ month: dayjs() });
  }, [props.open, form, reset]);

  const submit = async (): Promise<void> => {
    if (lock.current) return;
    lock.current = true;
    try {
      const { month } = await form.validateFields();
      const monthStr = month.format('YYYY-MM');
      const created = await createRun.mutateAsync(monthStr);
      notify.success(t('payroll.runs.done.created', { month: monthStr }));
      props.onClose();
      props.onCreated(created.id);
    } catch {
      /* handled inline */
    } finally {
      lock.current = false;
    }
  };

  return (
    <Modal
      open={props.open}
      destroyOnHidden
      title={t('payroll.runs.createTitle')}
      okText={t('payroll.runs.create')}
      cancelText={t('common.cancel')}
      confirmLoading={createRun.isPending}
      onOk={() => {
        void submit();
      }}
      onCancel={props.onClose}
    >
      <PayrollErrorAlert error={createRun.error} />
      <Form form={form} layout="vertical">
        <Form.Item
          name="month"
          label={t('payroll.runs.month')}
          rules={[{ required: true, message: t('payroll.runs.monthRequired') }]}
        >
          <DatePicker picker="month" format="MM/YYYY" className="w-full" />
        </Form.Item>
      </Form>
    </Modal>
  );
}

function RunsListBody(props: {
  q: ReturnType<typeof usePayrollRuns>;
  canCreate: boolean;
  onCreate: () => void;
  onOpen: (id: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  const { q } = props;
  if (q.isLoading) return <Skeleton active paragraph={{ rows: 5 }} />;
  if (q.isError) {
    return (
      <Alert
        type="error"
        showIcon
        title={t('payroll.errors.failed')}
        action={
          <Button
            size="small"
            onClick={() => {
              void q.refetch();
            }}
          >
            {t('common.retry')}
          </Button>
        }
      />
    );
  }
  if (!q.data?.length) {
    return (
      <Empty description={t('payroll.runs.empty')}>
        {props.canCreate ? (
          <Button type="primary" icon={<PlusOutlined />} onClick={props.onCreate}>
            {t('payroll.runs.create')}
          </Button>
        ) : null}
      </Empty>
    );
  }
  return (
    <Table<PayrollRunSummary>
      rowKey="id"
      scroll={{ x: 'max-content' }}
      dataSource={q.data}
      columns={runColumns(t, props.onOpen)}
      pagination={false}
    />
  );
}

function PayrollRunsContent({
  companyId,
  canCreate,
}: {
  companyId: string;
  canCreate: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const q = usePayrollRuns(companyId);
  const [open, setOpen] = useState(false);
  const openRun = (id: string): void => {
    void navigate(paths.payrollRun(id));
  };

  return (
    <div className="min-w-0 max-w-full space-y-4 overflow-x-hidden">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <Typography.Title level={3} className="m-0!">
            {t('payroll.runs.title')}
          </Typography.Title>
          <Typography.Text type="secondary">{t('payroll.runs.subtitle')}</Typography.Text>
        </div>
        {canCreate ? (
          <Button
            type="primary"
            icon={<PlusOutlined />}
            onClick={() => {
              setOpen(true);
            }}
          >
            {t('payroll.runs.create')}
          </Button>
        ) : null}
      </div>
      <RunsListBody
        q={q}
        canCreate={canCreate}
        onCreate={() => {
          setOpen(true);
        }}
        onOpen={openRun}
      />
      <CreateRunModal
        open={open}
        companyId={companyId}
        onClose={() => {
          setOpen(false);
        }}
        onCreated={openRun}
      />
    </div>
  );
}

/** Company monthly payroll runs list and creation entry (US-34, AC1, AC2). */
export function PayrollRunsPage(): ReactElement | null {
  const { t } = useTranslation();
  const me = useMe();
  const { companyId } = useWorkingCompany();
  if (!companyId) return null;
  if (me.isLoading) return <Skeleton active paragraph={{ rows: 4 }} />;
  const sens = can(me.data, companyId, 'SENSITIVE:VIEW');
  if (!can(me.data, companyId, 'PAYROLL:VIEW') || !sens) {
    return <Alert type="error" showIcon title={t('payroll.errors.forbidden')} />;
  }
  const canCreate = can(me.data, companyId, 'PAYROLL:CREATE');
  return <PayrollRunsContent key={companyId} companyId={companyId} canCreate={canCreate} />;
}
