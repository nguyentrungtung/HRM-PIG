import { DatePicker, Form, Input, Modal, Select } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useEffect, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { MoneyInput } from '../../../shared/ui/MoneyInput';
import { useNotify } from '../../../shared/ui/useNotify';
import { useAssetTypes } from '../../asset';
import { advanceErrorKey } from '../api/errors';
import {
  useCreateAssetFromLine,
  type AdvanceDetail,
  type SettlementLine,
} from '../api/useAdvances';
import { ErrorAlert } from './ErrorAlert';

interface FormValues {
  typeId: string;
  name: string;
  value?: number;
  purchaseDate?: Dayjs;
  serial?: string;
  note?: string;
}

function AssetFromLineFields({
  companyId,
  open,
}: {
  companyId: string;
  open: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const assetTypes = useAssetTypes(open ? companyId : undefined);
  return (
    <>
      <Form.Item
        name="typeId"
        label={t('advance.settlement.assetType')}
        rules={[{ required: true, message: t('access.required') }]}
      >
        <Select
          loading={assetTypes.isLoading}
          options={(assetTypes.data ?? []).map((item) => ({
            value: item.id,
            label: `${item.codePrefix} — ${item.name}`,
          }))}
        />
      </Form.Item>
      <Form.Item
        name="name"
        label={t('advance.settlement.assetName')}
        rules={[{ required: true, message: t('access.required') }]}
      >
        <Input maxLength={200} />
      </Form.Item>
      <Form.Item name="value" label={t('advance.settlement.assetPrice')}>
        <MoneyInput min={0} step={10000} />
      </Form.Item>
      <Form.Item name="purchaseDate" label={t('advance.settlement.assetPurchasedAt')}>
        <DatePicker className="w-full" format="DD/MM/YYYY" />
      </Form.Item>
      <Form.Item name="serial" label={t('advance.settlement.assetSerial')}>
        <Input maxLength={100} />
      </Form.Item>
      <Form.Item name="note" label={t('advance.settlement.assetNote')}>
        <Input.TextArea rows={2} maxLength={500} />
      </Form.Item>
    </>
  );
}

function toPayload(values: FormValues): CreateAssetFromLineBody {
  return {
    typeId: values.typeId,
    name: values.name.trim(),
    value: values.value !== undefined ? Math.round(values.value) : undefined,
    purchaseDate: values.purchaseDate ? values.purchaseDate.format('YYYY-MM-DD') : undefined,
    serial: values.serial?.trim() ?? undefined,
    note: values.note?.trim() ?? undefined,
  };
}

type CreateAssetFromLineBody = Parameters<
  ReturnType<typeof useCreateAssetFromLine>['mutateAsync']
>[0]['body'];

function useAssetFromLineForm(
  advance: AdvanceDetail,
  line: SettlementLine | null,
  open: boolean,
  onClose: () => void,
) {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<FormValues>();
  const assetTypes = useAssetTypes(open ? advance.companyId : undefined);
  const createAsset = useCreateAssetFromLine(advance.id);
  useEffect(() => {
    if (open && line) {
      form.setFieldsValue({
        typeId: assetTypes.data?.[0]?.id,
        name: line.description,
        value: line.amount,
        purchaseDate: dayjs(line.purchaseDate),
      });
    }
  }, [assetTypes.data, form, line, open]);
  const handleFinish = async (values: FormValues): Promise<void> => {
    if (!line) return;
    try {
      const updated = await createAsset.mutateAsync({ lineId: line.id, body: toPayload(values) });
      const updatedLine = updated.lines.find((item) => item.id === line.id);
      notify.success(t('advance.settlement.assetCreated', { code: updatedLine?.assetCode ?? '' }));
      onClose();
    } catch (err) {
      notify.error(t(advanceErrorKey(err as Error)));
    }
  };
  return { form, assetTypes, createAsset, handleFinish };
}

export function CreateAssetFromLineModal({
  advance,
  line,
  open,
  onClose,
}: {
  advance: AdvanceDetail;
  line: SettlementLine | null;
  open: boolean;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const { form, assetTypes, createAsset, handleFinish } = useAssetFromLineForm(
    advance,
    line,
    open,
    onClose,
  );
  return (
    <Modal
      open={open}
      title={t('advance.settlement.assetModalTitle')}
      okText={t('advance.settlement.assetSubmit')}
      cancelText={t('common.cancel')}
      confirmLoading={createAsset.isPending}
      onCancel={onClose}
      onOk={() => {
        form.submit();
      }}
      destroyOnHidden
    >
      <ErrorAlert error={createAsset.error ?? assetTypes.error} />
      <Form
        form={form}
        layout="vertical"
        onFinish={(v) => {
          void handleFinish(v);
        }}
      >
        <AssetFromLineFields companyId={advance.companyId} open={open} />
      </Form>
    </Modal>
  );
}
