import { Form, Input, InputNumber, Modal, Select } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { useAssetTypes, useSaveAsset, type Asset, type AssetRequest } from '../api/useAssets';
import { ErrorAlert } from './ErrorAlert';

interface Props {
  companyId: string;
  /** The asset to edit; none adds a new one. */
  asset?: Asset;
  onClose: () => void;
  onSaved?: (asset: Asset) => void;
}

interface Values {
  typeId?: string;
  code?: string;
  name?: string;
  serial?: string;
  value?: number | null;
  purchaseDate?: string;
  supplier?: string;
  note?: string;
}

const blank = (v: string | null | undefined): string | null => (v?.trim() ? v.trim() : null);

function toValues(asset: Asset | undefined): Values {
  if (!asset) {
    return {};
  }
  return {
    typeId: asset.typeId,
    code: asset.code,
    name: asset.name,
    serial: asset.serial ?? undefined,
    value: asset.value ?? null,
    purchaseDate: asset.purchaseDate ?? undefined,
    supplier: asset.supplier ?? undefined,
    note: asset.note ?? undefined,
  };
}

function toRequest(values: Values, asset: Asset | undefined): AssetRequest {
  return {
    typeId: values.typeId ?? '',
    code: blank(values.code),
    name: (values.name ?? '').trim(),
    serial: blank(values.serial),
    value: values.value ?? null,
    purchaseDate: blank(values.purchaseDate),
    supplier: blank(values.supplier),
    note: blank(values.note),
    version: asset?.version ?? null,
  };
}

function useTypeOptions(companyId: string, asset: Asset | undefined) {
  const types = useAssetTypes(companyId);
  const options = (types.data ?? []).map((type) => ({
    value: type.id,
    label: `${type.name} (${type.codePrefix})`,
  }));
  if (asset && !options.some((o) => o.value === asset.typeId)) {
    options.push({ value: asset.typeId, label: asset.typeName });
  }
  return { options, loading: types.isLoading };
}

function AssetFields({ companyId, asset }: { companyId: string; asset?: Asset }): ReactElement {
  const { t } = useTranslation();
  const types = useTypeOptions(companyId, asset);
  return (
    <>
      <Form.Item name="typeId" label={t('asset.columns.type')} rules={[{ required: true }]}>
        <Select options={types.options} loading={types.loading} />
      </Form.Item>
      <Form.Item
        name="code"
        label={t('asset.columns.code')}
        extra={asset ? undefined : t('asset.form.codeHint')}
        rules={[{ required: Boolean(asset), max: 40, pattern: /^[A-Za-z0-9._-]+$/ }]}
      >
        <Input />
      </Form.Item>
      <Form.Item name="name" label={t('asset.columns.name')} rules={[{ required: true, max: 200 }]}>
        <Input />
      </Form.Item>
      <Form.Item name="serial" label={t('asset.columns.serial')} rules={[{ max: 100 }]}>
        <Input />
      </Form.Item>
      <Form.Item name="value" label={t('asset.columns.value')}>
        <InputNumber min={0} precision={0} className="w-full" />
      </Form.Item>
      <Form.Item name="purchaseDate" label={t('asset.columns.purchaseDate')}>
        <Input type="date" />
      </Form.Item>
      <Form.Item name="supplier" label={t('asset.columns.supplier')} rules={[{ max: 200 }]}>
        <Input />
      </Form.Item>
      <Form.Item name="note" label={t('asset.columns.note')} rules={[{ max: 1000 }]}>
        <Input.TextArea rows={3} />
      </Form.Item>
    </>
  );
}

/** Adds or edits an asset's description; its place and status change through their own actions. */
export function AssetFormModal({ companyId, asset, onClose, onSaved }: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<Values>();
  const save = useSaveAsset(companyId);

  const submit = (values: Values): void => {
    void save
      .mutateAsync({ id: asset?.id, body: toRequest(values, asset) })
      .then((saved) => {
        notify.success('asset.done.saved');
        onSaved?.(saved);
        onClose();
      })
      .catch(() => undefined);
  };

  return (
    <Modal
      open
      title={asset ? t('asset.form.editTitle') : t('asset.form.createTitle')}
      okText={t('asset.form.save')}
      cancelText={t('asset.form.cancel')}
      confirmLoading={save.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
    >
      <ErrorAlert error={save.error} />
      <Form form={form} layout="vertical" initialValues={toValues(asset)} onFinish={submit}>
        <AssetFields companyId={companyId} asset={asset} />
      </Form>
    </Modal>
  );
}
