import { UploadOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Select, Space, Table, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ChangeEvent, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import { ErrorAlert } from './ErrorAlert';
import {
  useImportAttendanceFile,
  useImportMappings,
  useRecentImports,
  type AttendanceImportResult,
  type ImportBatchSummary,
  type ImportMapping,
  type ImportRowError,
} from '../api/useAttendance';

function errorColumns(t: TFunction): ColumnsType<ImportRowError> {
  return [
    {
      title: t('attendance.imports.rowNumber'),
      dataIndex: 'rowNumber',
      key: 'rowNumber',
      width: 90,
    },
    {
      title: t('attendance.imports.attendanceCode'),
      dataIndex: 'attendanceCode',
      key: 'attendanceCode',
      width: 140,
    },
    {
      title: t('attendance.imports.rawTimestamp'),
      dataIndex: 'rawTimestamp',
      key: 'rawTimestamp',
      width: 180,
    },
    { title: t('attendance.imports.reason'), dataIndex: 'reason', key: 'reason' },
  ];
}

function batchColumns(t: TFunction): ColumnsType<ImportBatchSummary> {
  return [
    { title: t('attendance.imports.fileName'), dataIndex: 'fileName', key: 'fileName' },
    {
      title: t('attendance.imports.totalRows'),
      dataIndex: 'totalRows',
      key: 'totalRows',
      width: 100,
    },
    {
      title: t('attendance.imports.inserted'),
      dataIndex: 'insertedCount',
      key: 'insertedCount',
      width: 100,
    },
    {
      title: t('attendance.imports.skipped'),
      dataIndex: 'skippedDuplicates',
      key: 'skippedDuplicates',
      width: 100,
    },
    {
      title: t('attendance.imports.errorCount'),
      dataIndex: 'errorCount',
      key: 'errorCount',
      width: 90,
    },
    {
      title: t('attendance.imports.createdAt'),
      dataIndex: 'createdAt',
      key: 'createdAt',
      width: 170,
      render: (v: string) =>
        new Intl.DateTimeFormat('en-GB', {
          timeZone: 'Asia/Ho_Chi_Minh',
          day: '2-digit',
          month: '2-digit',
          year: 'numeric',
          hour: '2-digit',
          minute: '2-digit',
          hour12: false,
        }).format(new Date(v)),
    },
  ];
}

function ImportResultPanel({
  result,
  t,
}: {
  result: AttendanceImportResult | null;
  t: TFunction;
}): ReactElement | null {
  if (!result) {
    return null;
  }
  return (
    <>
      <Alert
        type={result.errorCount > 0 ? 'warning' : 'success'}
        showIcon
        title={t('attendance.imports.summary', {
          total: result.totalRows,
          inserted: result.insertedCount,
          skipped: result.skippedDuplicates,
          errors: result.errorCount,
        })}
      />
      {result.errors.length > 0 && (
        <div>
          <Typography.Title level={5}>{t('attendance.imports.errorsTitle')}</Typography.Title>
          <Table
            rowKey={(r) => `${String(r.rowNumber)}-${r.attendanceCode ?? ''}`}
            size="small"
            dataSource={result.errors}
            columns={errorColumns(t)}
            pagination={{ pageSize: 10 }}
          />
        </div>
      )}
    </>
  );
}

interface UploadControlsProps {
  t: TFunction;
  mappings: ImportMapping[];
  loadingMappings: boolean;
  mappingId: string | undefined;
  onMappingChange: (id: string) => void;
  hasFile: boolean;
  onFileChange: (file: File | null) => void;
  uploading: boolean;
  onUpload: () => void;
}

function UploadControls(p: UploadControlsProps): ReactElement {
  return (
    <div className="flex flex-wrap items-end gap-4">
      <div className="min-w-64">
        <Typography.Text className="mb-1 block">
          {p.t('attendance.imports.mappingLabel')}
        </Typography.Text>
        <Select
          className="w-full"
          loading={p.loadingMappings}
          value={p.mappingId}
          onChange={p.onMappingChange}
          options={p.mappings.map((m) => ({ value: m.id, label: m.name }))}
        />
      </div>
      <div>
        <Typography.Text className="mb-1 block">
          {p.t('attendance.imports.fileLabel')}
        </Typography.Text>
        <input
          aria-label={p.t('attendance.imports.pickFile')}
          type="file"
          accept=".xlsx,.csv"
          onChange={(e: ChangeEvent<HTMLInputElement>) => {
            p.onFileChange(e.target.files?.[0] ?? null);
          }}
        />
      </div>
      <Button
        type="primary"
        icon={<UploadOutlined />}
        disabled={!p.mappingId || !p.hasFile}
        loading={p.uploading}
        onClick={p.onUpload}
      >
        {p.t('attendance.imports.uploadButton')}
      </Button>
    </div>
  );
}

/** Upload .xlsx/.csv timekeeper files, inspect row errors, and view recent batches (US-21). */
export function ImportTab({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const mappings = useImportMappings(companyId);
  const recent = useRecentImports(companyId);
  const upload = useImportAttendanceFile();

  const [mappingId, setMappingId] = useState<string | undefined>();
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [result, setResult] = useState<AttendanceImportResult | null>(null);
  const effectiveMappingId = mappingId ?? mappings.data?.[0]?.id;

  async function handleUpload(): Promise<void> {
    if (!effectiveMappingId || !selectedFile || upload.isPending) {
      return;
    }
    try {
      setResult(
        await upload.mutateAsync({ companyId, mappingId: effectiveMappingId, file: selectedFile }),
      );
      notify.success('attendance.done.importFile');
    } catch (err) {
      notify.error(errorKey(err as Error));
    }
  }

  return (
    <Space orientation="vertical" size="middle" className="w-full">
      <ErrorAlert error={mappings.error ?? recent.error ?? upload.error} />
      <Card>
        <Space orientation="vertical" size="middle" className="w-full">
          <UploadControls
            t={t}
            mappings={mappings.data ?? []}
            loadingMappings={mappings.isLoading}
            mappingId={effectiveMappingId}
            onMappingChange={setMappingId}
            hasFile={selectedFile !== null}
            onFileChange={setSelectedFile}
            uploading={upload.isPending}
            onUpload={() => {
              void handleUpload();
            }}
          />
          <ImportResultPanel result={result} t={t} />
        </Space>
      </Card>
      <Card title={t('attendance.imports.recentTitle')}>
        <Table
          rowKey="id"
          size="small"
          loading={recent.isLoading}
          dataSource={recent.data ?? []}
          columns={batchColumns(t)}
          pagination={false}
        />
      </Card>
    </Space>
  );
}
