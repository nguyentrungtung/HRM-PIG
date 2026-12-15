import { DatePicker, Form, Input, Modal, TreeSelect } from 'antd';
import type { Dayjs } from 'dayjs';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { rangeStartRequired } from '../../../shared/ui/formRules';
import { useNotify } from '../../../shared/ui/useNotify';
import { buildTree, useUnits } from '../../organization';
import { errorKey } from '../api/errors';
import {
  useAddConcurrentPost,
  useTransfer,
  type ConcurrentPostRequest,
  type TransferRequest,
} from '../api/useAssignments';
import type { Employee } from '../api/useEmployees';

const DATE = 'YYYY-MM-DD';
const DATE_FORMAT = 'DD/MM/YYYY';

type Mode = 'transfer' | 'concurrent';

interface Values {
  unitId?: string;
  jobTitle?: string;
  managerId?: string | null;
  /** Transfer: the effective day. */
  startDate?: Dayjs;
  /** Concurrent post: first and (open) last day, picked as one range (TASK-065). */
  period?: [Dayjs | null, Dayjs | null];
}

/** Day, unit, title and (transfer) manager or (concurrent post) last day. */
function PostInputs({ employee, mode }: { employee: Employee; mode: Mode }): ReactElement {
  const { t } = useTranslation();
  const units = useUnits(employee.companyId);
  const isTransfer = mode === 'transfer';
  const required = { required: true, message: t('employee.form.required') };
  return (
    <>
      {isTransfer ? (
        <Form.Item
          name="startDate"
          label={t('employee.assignments.effectiveDate')}
          rules={[required]}
          extra={t('employee.assignments.effectiveHint')}
        >
          <DatePicker className="w-full" format={DATE_FORMAT} />
        </Form.Item>
      ) : (
        <Form.Item
          name="period"
          label={t('employee.assignments.period')}
          tooltip={t('employee.assignments.openEndHint')}
          required
          rules={[rangeStartRequired(t)]}
        >
          <DatePicker.RangePicker
            className="w-full"
            format={DATE_FORMAT}
            allowEmpty={[false, true]}
            placeholder={[t('employee.assignments.startDate'), t('employee.assignments.endDate')]}
          />
        </Form.Item>
      )}
      <Form.Item name="unitId" label={t('employee.fields.unit')} rules={[required]}>
        <TreeSelect
          treeDefaultExpandAll
          fieldNames={{ value: 'key', label: 'title' }}
          treeData={buildTree(units.data ?? [])}
        />
      </Form.Item>
      <Form.Item
        name="jobTitle"
        label={t('employee.fields.jobTitle')}
        rules={[{ ...required, whitespace: true }, { max: 100 }]}
      >
        <Input />
      </Form.Item>
      {isTransfer && (
        <Form.Item name="managerId" label={t('employee.fields.manager')}>
          <EmployeeSelect
            companyId={employee.companyId}
            excludeId={employee.id}
            selectedName={employee.managerName}
          />
        </Form.Item>
      )}
    </>
  );
}

function toTransfer(values: Values): TransferRequest {
  return {
    effectiveDate: values.startDate?.format(DATE) ?? '',
    unitId: values.unitId ?? '',
    jobTitle: values.jobTitle?.trim() ?? '',
    managerId: values.managerId ?? null,
  };
}

function toConcurrentPost(values: Values): ConcurrentPostRequest {
  const [start, end] = values.period ?? [null, null];
  return {
    unitId: values.unitId ?? '',
    jobTitle: values.jobTitle?.trim() ?? '',
    startDate: start?.format(DATE) ?? '',
    endDate: end?.format(DATE) ?? null,
  };
}

/** Sends the form as a transfer or a concurrent post. */
function useSubmit(employee: Employee, mode: Mode, onDone: () => void) {
  const notify = useNotify();
  const transfer = useTransfer(employee.id);
  const concurrent = useAddConcurrentPost(employee.id);
  const callbacks = {
    onSuccess: () => {
      notify.success(
        mode === 'transfer' ? 'employee.assignments.transferred' : 'employee.assignments.added',
      );
      onDone();
    },
    onError: (error: Error) => {
      notify.error(errorKey(error));
    },
  };
  const submit = (values: Values): void => {
    if (mode === 'transfer') {
      transfer.mutate(toTransfer(values), callbacks);
      return;
    }
    concurrent.mutate(toConcurrentPost(values), callbacks);
  };
  return { submit, pending: transfer.isPending || concurrent.isPending };
}

/**
 * Transfer inside the company (`transfer`) or a concurrent post (`concurrent`) of one employee (FR-05). A transfer
 * dated up to today moves the record at once; a later one waits for its day.
 */
export function AssignmentForm(props: {
  employee: Employee;
  mode: Mode;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<Values>();
  const { submit, pending } = useSubmit(props.employee, props.mode, props.onClose);
  const isTransfer = props.mode === 'transfer';
  const { unitId, jobTitle, managerId } = props.employee;
  return (
    <Modal
      open
      title={t(
        isTransfer ? 'employee.assignments.transferTitle' : 'employee.assignments.concurrentTitle',
        { name: props.employee.fullName },
      )}
      okText={t('employee.form.save')}
      cancelText={t('employee.form.cancel')}
      confirmLoading={pending}
      onOk={() => {
        form.submit();
      }}
      onCancel={props.onClose}
      destroyOnHidden
    >
      <Form<Values>
        form={form}
        layout="vertical"
        onFinish={submit}
        initialValues={isTransfer ? { unitId, jobTitle, managerId } : {}}
      >
        <PostInputs employee={props.employee} mode={props.mode} />
      </Form>
    </Modal>
  );
}
