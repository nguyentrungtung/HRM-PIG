import { DeleteOutlined, PlusOutlined } from '@ant-design/icons';
import {
  Button,
  DatePicker,
  Input,
  InputNumber,
  Select,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import type { AdvanceReceipt, SettlementLine } from '../api/useAdvances';
import { formatDate, formatVnd } from './format';

export interface EditableSettlementLine {
  key: string;
  description: string;
  purchaseDate: string;
  amount: number;
  receiptAttachmentId: string;
  noReceiptReason: string;
}

function buildReadOnlyColumns(
  t: TFunction,
  canCreateAsset: boolean,
  settled: boolean,
  onCreateAsset: (line: SettlementLine) => void,
): ColumnsType<SettlementLine> {
  return [
    { title: t('advance.settlement.itemName'), dataIndex: 'description', key: 'description' },
    {
      title: t('advance.settlement.assetPurchasedAt'),
      dataIndex: 'purchaseDate',
      key: 'purchaseDate',
      render: (value: string) => formatDate(value),
    },
    {
      title: t('advance.settlement.lineTotal'),
      dataIndex: 'amount',
      key: 'amount',
      render: (value: number) => formatVnd(value),
    },
    {
      title: t('advance.settlement.receiptSelect'),
      key: 'receipt',
      render: (_, row) => row.receiptName ?? row.noReceiptReason ?? '—',
    },
    {
      title: '',
      key: 'asset',
      render: (_, row) => {
        if (row.assetId) {
          return (
            <Space>
              <Tag color="green">{t('advance.settlement.assetCreatedTag')}</Tag>
              <Link to={paths.asset(row.assetId)}>
                {row.assetCode ?? t('advance.settlement.viewAsset')}
              </Link>
            </Space>
          );
        }
        return canCreateAsset && settled ? (
          <Button
            size="small"
            onClick={() => {
              onCreateAsset(row);
            }}
          >
            {t('advance.settlement.createAssetButton')}
          </Button>
        ) : null;
      },
    },
  ];
}

function ReceiptSelectCell({
  receipts,
  value,
  onChange,
}: {
  receipts: readonly AdvanceReceipt[];
  value: string;
  onChange: (next: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Select
      allowClear
      className="w-full"
      placeholder={t('advance.settlement.receiptSelect')}
      value={value || undefined}
      options={receipts.map((r) => ({ value: r.attachmentId, label: r.originalName }))}
      onChange={(next: string | undefined) => {
        onChange(next ?? '');
      }}
    />
  );
}

function EditableLineFields({
  line,
  receipts,
  onChange,
}: {
  line: EditableSettlementLine;
  receipts: readonly AdvanceReceipt[];
  onChange: (patch: Partial<EditableSettlementLine>) => void;
}): ReactElement {
  const { t } = useTranslation();
  const dateVal = line.purchaseDate ? dayjs(line.purchaseDate) : null;
  const onDateChange = (val: dayjs.Dayjs | null): void => {
    onChange({ purchaseDate: val ? val.format('YYYY-MM-DD') : dayjs().format('YYYY-MM-DD') });
  };
  return (
    <>
      <div className="md:col-span-4">
        <Input
          placeholder={t('advance.settlement.itemName')}
          value={line.description}
          onChange={(e) => {
            onChange({ description: e.target.value });
          }}
        />
      </div>
      <div className="md:col-span-2">
        <DatePicker
          className="w-full"
          format="DD/MM/YYYY"
          value={dateVal}
          onChange={onDateChange}
        />
      </div>
      <div className="md:col-span-2">
        <InputNumber
          className="w-full"
          min={1}
          step={10000}
          placeholder={t('advance.settlement.lineTotal')}
          value={line.amount}
          onChange={(v) => {
            onChange({ amount: v ?? 0 });
          }}
        />
      </div>
      <div className="md:col-span-3">
        <ReceiptSelectCell
          receipts={receipts}
          value={line.receiptAttachmentId}
          onChange={(next) => {
            onChange({ receiptAttachmentId: next });
          }}
        />
      </div>
    </>
  );
}

function EditableLineRow({
  line,
  receipts,
  canDelete,
  onChange,
  onRemove,
}: {
  line: EditableSettlementLine;
  receipts: readonly AdvanceReceipt[];
  canDelete: boolean;
  onChange: (patch: Partial<EditableSettlementLine>) => void;
  onRemove: () => void;
}): ReactElement {
  return (
    <div className="grid grid-cols-1 gap-2 rounded border border-slate-200 p-3 md:grid-cols-12 dark:border-slate-700">
      <EditableLineFields line={line} receipts={receipts} onChange={onChange} />
      <div className="flex items-center justify-end md:col-span-1">
        <Button
          danger
          size="small"
          icon={<DeleteOutlined />}
          disabled={!canDelete}
          onClick={onRemove}
        />
      </div>
    </div>
  );
}

function AddLineButton({
  editableLines,
  receipts,
  onLinesChange,
}: {
  editableLines: readonly EditableSettlementLine[];
  receipts: readonly AdvanceReceipt[];
  onLinesChange: (next: EditableSettlementLine[]) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Button
      size="small"
      icon={<PlusOutlined />}
      onClick={() => {
        onLinesChange([
          ...editableLines,
          {
            key: `line-${String(Date.now())}-${String(editableLines.length)}`,
            description: '',
            purchaseDate: dayjs().format('YYYY-MM-DD'),
            amount: 0,
            receiptAttachmentId: receipts[0]?.attachmentId ?? '',
            noReceiptReason: '',
          },
        ]);
      }}
    >
      {t('advance.settlement.addLine')}
    </Button>
  );
}

function EditableLinesList({
  editableLines,
  receipts,
  onLinesChange,
}: {
  editableLines: readonly EditableSettlementLine[];
  receipts: readonly AdvanceReceipt[];
  onLinesChange: (next: EditableSettlementLine[]) => void;
}): ReactElement {
  return (
    <div className="flex flex-col gap-3">
      {editableLines.map((line, index) => (
        <EditableLineRow
          key={line.key}
          line={line}
          receipts={receipts}
          canDelete={editableLines.length > 1}
          onChange={(patch) => {
            onLinesChange(
              editableLines.map((item, i) => (i === index ? { ...item, ...patch } : item)),
            );
          }}
          onRemove={() => {
            onLinesChange(editableLines.filter((_, i) => i !== index));
          }}
        />
      ))}
    </div>
  );
}

export function SettlementLinesTable({
  canEdit,
  editableLines,
  readOnlyLines,
  receipts,
  canCreateAsset,
  settled,
  onLinesChange,
  onCreateAsset,
}: {
  canEdit: boolean;
  editableLines: readonly EditableSettlementLine[];
  readOnlyLines: readonly SettlementLine[];
  receipts: readonly AdvanceReceipt[];
  canCreateAsset: boolean;
  settled: boolean;
  onLinesChange: (next: EditableSettlementLine[]) => void;
  onCreateAsset: (line: SettlementLine) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <Typography.Text strong>{t('advance.settlement.linesTitle')}</Typography.Text>
        {canEdit ? (
          <AddLineButton
            editableLines={editableLines}
            receipts={receipts}
            onLinesChange={onLinesChange}
          />
        ) : null}
      </div>
      {canEdit ? (
        <EditableLinesList
          editableLines={editableLines}
          receipts={receipts}
          onLinesChange={onLinesChange}
        />
      ) : (
        <Table<SettlementLine>
          rowKey="id"
          columns={buildReadOnlyColumns(t, canCreateAsset, settled, onCreateAsset)}
          dataSource={[...readOnlyLines]}
          pagination={false}
          size="small"
        />
      )}
    </div>
  );
}
