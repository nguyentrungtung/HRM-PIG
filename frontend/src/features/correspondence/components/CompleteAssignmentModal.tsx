import { Form, Input, Modal } from 'antd';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { useCompleteAssignment } from '../api/useCorrespondence';
import { ErrorAlert } from './ErrorAlert';

interface Props {
  open: boolean;
  letterId: string;
  assignmentId: string | null;
  onClose: () => void;
}

export function CompleteAssignmentModal({
  open,
  letterId,
  assignmentId,
  onClose,
}: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<{ resultNote?: string }>();
  const complete = useCompleteAssignment(letterId);
  const submittingRef = useRef(false);

  useEffect(() => {
    if (open) {
      complete.reset();
      form.resetFields();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open]);

  const handleOk = async (): Promise<void> => {
    if (submittingRef.current || !assignmentId) {
      return;
    }
    const values = await form.validateFields();
    submittingRef.current = true;
    try {
      const note = values.resultNote?.trim() ? values.resultNote.trim() : null;
      await complete.mutateAsync({ assignmentId, body: { resultNote: note } });
      notify.success(t('correspondence.incoming.complete.done'));
      onClose();
    } catch {
      // ErrorAlert renders complete.error
    } finally {
      submittingRef.current = false;
    }
  };

  return (
    <Modal
      open={open}
      title={t('correspondence.incoming.complete.title')}
      okText={t('correspondence.incoming.complete.submit')}
      cancelText={t('common.cancel')}
      confirmLoading={complete.isPending}
      onOk={() => void handleOk()}
      onCancel={onClose}
      destroyOnHidden
    >
      <ErrorAlert error={complete.error} />
      <Form form={form} layout="vertical">
        <Form.Item name="resultNote" label={t('correspondence.incoming.complete.resultNote')}>
          <Input.TextArea rows={3} maxLength={1000} />
        </Form.Item>
      </Form>
    </Modal>
  );
}
