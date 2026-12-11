import { Form, Input, Modal } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { useSaveCompany, type Company, type CompanyRequest } from '../api/useOrganization';
import { isConflict } from '../api/errors';
import { CompanyFields } from './CompanyFields';
import { ErrorAlert } from './ErrorAlert';

/** Defaults of a new company (TASK-013 Q5): Saturday + Sunday off, remind after 24 hours. */
const DEFAULTS: Partial<CompanyRequest> = { weeklyDaysOff: [6, 7], approvalReminderHours: 24 };

interface CompanyDialogProps {
  /** The company to edit, or undefined to create one. */
  company?: Company;
  onClose: () => void;
  /** Called (instead of keeping the dialog open) when someone else saved the company first. */
  onConflict: (error: Error) => void;
}

/** Create / edit a company in a modal; closes on success, shows the backend error otherwise. */
export function CompanyDialog({ company, onClose, onConflict }: CompanyDialogProps): ReactElement {
  const { t } = useTranslation();
  const save = useSaveCompany();
  const notify = useNotify();
  const [form] = Form.useForm<CompanyRequest>();
  return (
    <Modal
      open
      title={company ? t('organization.companies.edit') : t('organization.companies.add')}
      okText={t('organization.save')}
      cancelText={t('organization.cancel')}
      confirmLoading={save.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
    >
      <ErrorAlert error={save.error} />
      <Form<CompanyRequest>
        form={form}
        layout="vertical"
        initialValues={company ?? DEFAULTS}
        onFinish={(body) => {
          // the toast follows the request, not this component: it still shows if the user leaves before the server answers
          void save
            .mutateAsync(
              { id: company?.id, body },
              {
                onSuccess: onClose,
                onError: (error) => {
                  if (isConflict(error)) {
                    onConflict(error);
                  }
                },
              },
            )
            .then(
              () => {
                notify.success(`organization.companies.done.${company ? 'update' : 'create'}`, {
                  name: body.name,
                });
              },
              () => undefined,
            );
        }}
      >
        <CompanyFields />
        <Form.Item name="version" hidden>
          <Input />
        </Form.Item>
      </Form>
    </Modal>
  );
}
