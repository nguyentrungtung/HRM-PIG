import { DatePicker, Form, Modal } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT } from '../../../shared/ui/dates';
import { notBeforeDay } from '../../../shared/ui/formRules';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import { useEndConcurrentPost, type WorkAssignment } from '../api/useAssignments';

/** Sets (or clears) the last day of a concurrent post. */
export function EndPostForm(props: { post: WorkAssignment; onClose: () => void }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<{ endDate?: Dayjs }>();
  const end = useEndConcurrentPost();
  return (
    <Modal
      open
      title={t('employee.assignments.endTitle')}
      okText={t('employee.form.save')}
      cancelText={t('employee.form.cancel')}
      confirmLoading={end.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={props.onClose}
      destroyOnHidden
    >
      <Form
        form={form}
        layout="vertical"
        initialValues={{ endDate: props.post.endDate ? dayjs(props.post.endDate) : undefined }}
        onFinish={(values) => {
          end.mutate(
            {
              id: props.post.id,
              body: {
                endDate: values.endDate ? values.endDate.format('YYYY-MM-DD') : null,
                version: props.post.version,
              },
            },
            {
              onSuccess: () => {
                notify.success('employee.assignments.saved');
                props.onClose();
              },
              onError: (error) => {
                notify.error(errorKey(error));
              },
            },
          );
        }}
      >
        <Form.Item
          name="endDate"
          label={t('employee.assignments.endDate')}
          tooltip={t('employee.assignments.openEndHint')}
          rules={[notBeforeDay(dayjs(props.post.startDate), t)]}
        >
          <DatePicker className="w-full" format={DATE_FORMAT} />
        </Form.Item>
      </Form>
    </Modal>
  );
}
