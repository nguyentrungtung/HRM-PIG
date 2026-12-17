import { DeleteOutlined, DownloadOutlined, PlusOutlined } from '@ant-design/icons';
import {
  Button,
  Checkbox,
  Collapse,
  Form,
  Input,
  List,
  Modal,
  Select,
  Space,
  Typography,
} from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  downloadPayrollBinary,
  useBankExportTemplates,
  useDeleteBankTemplate,
  useSaveBankTemplate,
  type BankExportColumn,
  type BankExportField,
  type PayrollRunDetail,
} from '../api/usePayrollRuns';
import { PayrollErrorAlert } from './PayrollErrorAlert';
import { emptyToNull, useLockedSubmit } from './PayrollRunModals';

const FIELDS: readonly BankExportField[] = [
  'STT',
  'EMPLOYEE_CODE',
  'FULL_NAME',
  'BANK_ACCOUNT',
  'BANK_NAME',
  'BANK_BRANCH',
  'NET_AMOUNT',
  'TRANSFER_NOTE',
  'UNIT_NAME',
  'MONTH',
];
const INIT_COLS: readonly BankExportColumn[] = [
  { fieldKey: 'STT', header: 'STT' },
  { fieldKey: 'FULL_NAME', header: 'Họ tên' },
  { fieldKey: 'BANK_ACCOUNT', header: 'Số TK' },
  { fieldKey: 'NET_AMOUNT', header: 'Thực lĩnh' },
  { fieldKey: 'TRANSFER_NOTE', header: 'Nội dung CK' },
];
const FIELD_OPTS = FIELDS.map((k) => ({ value: k, label: k }));

interface TplForm {
  name: string;
  bankCode?: string;
  transferNotePattern?: string;
  isDefault?: boolean;
  columns: BankExportColumn[];
}

function ColumnListEditor(): ReactElement {
  const { t } = useTranslation();
  return (
    <Form.List name="columns">
      {(fields, { add, remove }) => (
        <div className="mb-2 space-y-1">
          {fields.map((f) => (
            <Space key={f.key} align="baseline">
              <Form.Item name={[f.name, 'fieldKey']} rules={[{ required: true }]} className="mb-0">
                <Select className="w-36" options={FIELD_OPTS} />
              </Form.Item>
              <Form.Item name={[f.name, 'header']} rules={[{ required: true }]} className="mb-0">
                <Input placeholder={t('payroll.runs.bankModal.headerLabel')} />
              </Form.Item>
              <Button
                size="small"
                icon={<DeleteOutlined />}
                onClick={() => {
                  remove(f.name);
                }}
              />
            </Space>
          ))}
          <Button
            size="small"
            icon={<PlusOutlined />}
            onClick={() => {
              add({ fieldKey: 'EMPLOYEE_CODE', header: 'Mã NV' });
            }}
          >
            {t('payroll.runs.bankModal.addColumn')}
          </Button>
        </div>
      )}
    </Form.List>
  );
}

function TemplateList({ companyId }: { companyId: string | undefined }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const templates = useBankExportTemplates(companyId);
  const delTpl = useDeleteBankTemplate(companyId);
  const del = (id: string): void => {
    void delTpl.mutateAsync(id).then(() => {
      notify.success(t('payroll.runs.bankModal.deleted'));
    });
  };
  return (
    <>
      <PayrollErrorAlert error={delTpl.error} />
      <List
        size="small"
        bordered
        dataSource={templates.data ?? []}
        renderItem={(tpl) => (
          <List.Item
            actions={[
              <Button
                key="del"
                size="small"
                danger
                icon={<DeleteOutlined />}
                loading={delTpl.isPending}
                onClick={() => {
                  del(tpl.id);
                }}
              />,
            ]}
          >
            <Typography.Text strong={tpl.isDefault}>
              {tpl.name} {tpl.bankCode ? `(${tpl.bankCode})` : ''}
            </Typography.Text>
          </List.Item>
        )}
      />
    </>
  );
}

function BankTemplateManager({ companyId }: { companyId: string | undefined }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const saveTpl = useSaveBankTemplate(companyId);
  const [form] = Form.useForm<TplForm>();
  const onSave = useLockedSubmit(async () => {
    const v = await form.validateFields();
    const body = {
      name: v.name.trim(),
      bankCode: emptyToNull(v.bankCode),
      isDefault: Boolean(v.isDefault),
      transferNotePattern: emptyToNull(v.transferNotePattern),
      columns: v.columns,
    };
    await saveTpl.mutateAsync({ body });
    notify.success(t('payroll.runs.bankModal.saved'));
    form.resetFields();
  });
  return (
    <div className="space-y-3">
      <PayrollErrorAlert error={saveTpl.error} />
      <TemplateList companyId={companyId} />
      <Form
        form={form}
        layout="vertical"
        initialValues={{ columns: [...INIT_COLS], isDefault: false }}
      >
        <Space className="w-full" wrap>
          <Form.Item
            name="name"
            label={t('payroll.runs.bankModal.name')}
            rules={[{ required: true }]}
            className="mb-2"
          >
            <Input />
          </Form.Item>
          <Form.Item name="bankCode" label={t('payroll.runs.bankModal.bankCode')} className="mb-2">
            <Input />
          </Form.Item>
        </Space>
        <Form.Item
          name="transferNotePattern"
          label={t('payroll.runs.bankModal.transferNote')}
          className="mb-2"
        >
          <Input placeholder="Luong thang {month} - {employee_code} - {full_name}" />
        </Form.Item>
        <ColumnListEditor />
        <Form.Item name="isDefault" valuePropName="checked" className="mb-2">
          <Checkbox>{t('payroll.runs.bankModal.isDefault')}</Checkbox>
        </Form.Item>
        <Button type="primary" size="small" loading={saveTpl.isPending} onClick={onSave}>
          {t('payroll.runs.bankModal.addTemplate')}
        </Button>
      </Form>
    </div>
  );
}

function useBankExport(companyId: string | undefined, run: PayrollRunDetail, onClose: () => void) {
  const { t } = useTranslation();
  const notify = useNotify();
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<Error | null>(null);
  const runExport = (selectedId?: string): void => {
    if (!companyId) return;
    setBusy(true);
    setErr(null);
    const qs = selectedId ? `?templateId=${encodeURIComponent(selectedId)}` : '';
    const url = `/companies/${companyId}/payroll-runs/${run.id}/bank-export${qs}`;
    void downloadPayrollBinary(url, `chi-luong-${run.month}.xlsx`)
      .then(() => {
        notify.success(t('payroll.runs.bankModal.exported'));
        onClose();
      })
      .catch((e: unknown) => {
        setErr(e instanceof Error ? e : new Error(String(e)));
      })
      .finally(() => {
        setBusy(false);
      });
  };
  return { busy, err, runExport };
}

/** Bank payout export modal with configurable bank column template picker & manager (AC5, Q1). */
export function BankExportModal(props: {
  open: boolean;
  companyId: string | undefined;
  run: PayrollRunDetail;
  canManage: boolean;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const templates = useBankExportTemplates(props.companyId);
  const [selectedId, setSelectedId] = useState<string | undefined>(undefined);
  const { busy, err, runExport } = useBankExport(props.companyId, props.run, props.onClose);
  const opts = (templates.data ?? []).map((tpl) => ({
    value: tpl.id,
    label: `${tpl.name}${tpl.isDefault ? ' ★' : ''}`,
  }));
  const manage = [
    {
      key: 'tpl',
      label: t('payroll.runs.bankModal.manageTemplates'),
      children: <BankTemplateManager companyId={props.companyId} />,
    },
  ];
  return (
    <Modal
      open={props.open}
      destroyOnHidden
      width={640}
      title={t('payroll.runs.bankModal.title', { month: props.run.month })}
      footer={null}
      onCancel={props.onClose}
    >
      <div className="space-y-4">
        <PayrollErrorAlert error={err} />
        <Select
          allowClear
          className="w-full"
          placeholder={t('payroll.runs.bankModal.defaultOption')}
          value={selectedId}
          onChange={setSelectedId}
          options={opts}
        />
        <Button
          type="primary"
          icon={<DownloadOutlined />}
          loading={busy}
          onClick={() => {
            runExport(selectedId);
          }}
        >
          {t('payroll.runs.bankModal.exportNow')}
        </Button>
        {props.canManage ? <Collapse size="small" items={manage} /> : null}
      </div>
    </Modal>
  );
}
