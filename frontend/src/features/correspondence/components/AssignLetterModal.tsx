import { DatePicker, Form, Input, Modal } from 'antd';
import type { Dayjs } from 'dayjs';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { DATE_FORMAT, toIsoDate } from '../../../shared/ui/dates';
import { useNotify } from '../../../shared/ui/useNotify';
import { useAssignIncoming } from '../api/useCorrespondence';
import { ErrorAlert } from './ErrorAlert';

interface AssignFormValues {
  assigneeEmployeeId: string;
  instruction: string;
  dueDate: Dayjs;
}

interface Props {
  open: boolean;
  companyId: string;
  letterId: string;
  version: number;
  onClose: () => void;
}

function AssignFields({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="assigneeEmployeeId"
        label={t('correspondence.incoming.assign.assignee')}
        rules={[{ required: true }]}
      >
        <EmployeeSelect companyId={companyId} />
      </Form.Item>
      <Form.Item
        name="instruction"
        label={t('correspondence.incoming.assign.instruction')}
        rules={[{ required: true, whitespace: true }]}
      >
        <Input.TextArea rows={3} maxLength={1000} />
      </Form.Item>
      <Form.Item
        name="dueDate"
        label={t('correspondence.incoming.assign.dueDate')}
        rules={[{ required: true }]}
      >
        <DatePicker className="w-full" format={DATE_FORMAT} />
      </Form.Item>
    </>
  );
}

export function AssignLetterModal({
  open,
  companyId,
  letterId,
  version,
  onClose,
}: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<AssignFormValues>();
  const assign = useAssignIncoming(letterId);
  const submittingRef = useRef(false);

  useEffect(() => {
    if (open) {
      assign.reset();
      form.resetFields();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open]);

  const handleOk = async (): Promise<void> => {
    if (submittingRef.current) return;
    const values = await form.validateFields().catch(() => undefined);
    const dueDate = toIsoDate(values?.dueDate);
    if (!values || !dueDate) return;
    submittingRef.current = true;
    try {
      await assign.mutateAsync({
        assigneeEmployeeId: values.assigneeEmployeeId,
        instruction: values.instruction.trim(),
        dueDate,
        version,
      });
      notify.success(t('correspondence.incoming.assign.done'));
      onClose();
    } catch {
      // ErrorAlert renders assign.error
    } finally {
      submittingRef.current = false;
    }
  };

  return (
    <Modal
      open={open}
      title={t('correspondence.incoming.assign.title')}
      okText={t('correspondence.incoming.assign.submit')}
      cancelText={t('common.cancel')}
      confirmLoading={assign.isPending}
      onOk={() => void handleOk()}
      onCancel={onClose}
      destroyOnHidden
    >
      <ErrorAlert error={assign.error} />
      <Form form={form} layout="vertical">
        <AssignFields companyId={companyId} />
      </Form>
    </Modal>
  );
}
