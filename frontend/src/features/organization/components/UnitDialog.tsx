import { Form, Input, Modal, Select } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { Unit, UnitRequest, UnitType } from '../api/useOrganization';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { ErrorAlert } from './ErrorAlert';

const UNIT_TYPES: readonly UnitType[] = ['BRANCH', 'DEPARTMENT'];
const CODE = /^[A-Za-z0-9_-]+$/;

interface UnitDialogProps {
  title: string;
  /** Company of the unit: its working employees may head it (TASK-026). */
  companyId: string;
  initial?: Unit;
  pending: boolean;
  error: Error | null;
  onCancel: () => void;
  onSubmit: (body: UnitRequest) => void;
}

/** Name, code and type of a unit (DON_VI), for adding or editing. */
export function UnitDialog(props: UnitDialogProps): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<UnitRequest>();
  const required = { required: true, message: t('organization.required') };
  return (
    <Modal
      open
      title={props.title}
      okText={t('organization.save')}
      cancelText={t('organization.cancel')}
      confirmLoading={props.pending}
      onOk={() => {
        form.submit();
      }}
      onCancel={props.onCancel}
    >
      <ErrorAlert error={props.error} />
      <Form<UnitRequest>
        form={form}
        layout="vertical"
        initialValues={props.initial ?? { type: 'DEPARTMENT' }}
        onFinish={props.onSubmit}
      >
        <Form.Item label={t('organization.tree.name')} name="name" rules={[required, { max: 200 }]}>
          <Input />
        </Form.Item>
        <Form.Item
          label={t('organization.tree.code')}
          name="code"
          tooltip={t('organization.tree.codeHint')}
          rules={[required, { max: 20, pattern: CODE, message: t('organization.codeFormat') }]}
        >
          <Input />
        </Form.Item>
        <Form.Item name="version" hidden>
          <Input />
        </Form.Item>
        <Form.Item label={t('organization.tree.type')} name="type" rules={[required]}>
          <Select
            options={UNIT_TYPES.map((type) => ({
              value: type,
              label: t(`organization.unitType.${type}`),
            }))}
          />
        </Form.Item>
        <Form.Item
          label={t('organization.tree.head')}
          name="headEmployeeId"
          extra={t('organization.tree.headHint')}
        >
          <EmployeeSelect companyId={props.companyId} selectedName={props.initial?.headName} />
        </Form.Item>
      </Form>
    </Modal>
  );
}
