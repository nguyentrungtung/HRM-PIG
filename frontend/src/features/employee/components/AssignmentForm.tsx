import { DatePicker, Form, Input, Modal, TreeSelect } from 'antd';
import type { Dayjs } from 'dayjs';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { endNotBefore } from '../../../shared/ui/formRules';
import { useNotify } from '../../../shared/ui/useNotify';
import { buildTree, useUnits } from '../../organization';
import { errorKey } from '../api/errors';
import { useAddConcurrentPost, useTransfer } from '../api/useAssignments';
import type { Employee } from '../api/useEmployees';

const DATE = 'YYYY-MM-DD';
const DATE_FORMAT = 'DD/MM/YYYY';

type Mode = 'transfer' | 'concurrent';

interface Values {
  unitId?: string;
  jobTitle?: string;
  managerId?: string | null;
  startDate?: Dayjs;
  endDate?: Dayjs;
}

/** Day, unit, title and (transfer) manager or (concurrent post) last day. */
function PostInputs({ employee, mode }: { employee: Employee; mode: Mode }): ReactElement {
  const { t } = useTranslation();
  const units = useUnits(employee.companyId);
  const isTransfer = mode === 'transfer';
  const required = { required: true, message: t('employee.form.required') };
  return (
    <>
      <Form.Item
        name="startDate"
        label={t(
          isTransfer ? 'employee.assignments.effectiveDate' : 'employee.assignments.startDate',
        )}
        rules={[required]}
        extra={isTransfer ? t('employee.assignments.effectiveHint') : undefined}
      >
        <DatePicker className="w-full" format={DATE_FORMAT} />
      </Form.Item>
      {!isTransfer && (
        <Form.Item
          name="endDate"
          label={t('employee.assignments.endDate')}
          tooltip={t('employee.assignments.openEndHint')}
          dependencies={['startDate']}
          rules={[endNotBefore('startDate', t)]}
        >
          <DatePicker className="w-full" format={DATE_FORMAT} />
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
    const unitId = values.unitId ?? '';
    const jobTitle = values.jobTitle?.trim() ?? '';
    const start = values.startDate?.format(DATE) ?? '';
    if (mode === 'transfer') {
      transfer.mutate(
        { effectiveDate: start, unitId, jobTitle, managerId: values.managerId ?? null },
        callbacks,
      );
      return;
    }
    concurrent.mutate(
      { unitId, jobTitle, startDate: start, endDate: values.endDate?.format(DATE) ?? null },
      callbacks,
    );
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
