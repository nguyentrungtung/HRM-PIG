import { UploadOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Select, Space, Table, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ChangeEvent, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { formatDate } from '../../../shared/ui/dates';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import { ErrorAlert } from './ErrorAlert';
import { UnmatchedCodesTable } from './UnmatchedCodesTable';
import {
  useImportAttendanceFile,
  useImportMappings,
  useRecentImports,
  type AttendanceImportResult,
  type ImportBatchSummary,
  type ImportMapping,
  type ImportRowError,
} from '../api/useAttendance';

/** The built-in template: the Wise Eye On 39 monthly statement, read without a column mapping. */
const WISE_EYE = 'WISE_EYE_ON39';

function periodText(from: string | null | undefined, to: string | null | undefined): string {
  return from && to ? `${formatDate(from)} – ${formatDate(to)}` : '';
}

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
      title: t('attendance.imports.template'),
      key: 'format',
      width: 130,
      render: (_: unknown, b: ImportBatchSummary) =>
        b.format === WISE_EYE ? 'Wise Eye On 39' : '—',
    },
    {
      title: t('attendance.imports.period'),
      key: 'period',
      width: 190,
      render: (_: unknown, b: ImportBatchSummary) => periodText(b.periodFrom, b.periodTo),
    },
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
  companyId,
  result,
  t,
}: {
  companyId: string;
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
        description={
          result.periodFrom && result.periodTo
            ? t('attendance.imports.periodLine', {
                from: formatDate(result.periodFrom),
                to: formatDate(result.periodTo),
              })
            : undefined
        }
      />
      <UnmatchedCodesTable companyId={companyId} codes={result.unmatchedCodes} />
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
  template: string;
  onTemplateChange: (value: string) => void;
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
          value={p.template}
          onChange={p.onTemplateChange}
          options={[
            { value: WISE_EYE, label: p.t('attendance.imports.wiseEye') },
            ...p.mappings.map((m) => ({ value: m.id, label: m.name })),
          ]}
        />
      </div>
      <div>
        <Typography.Text className="mb-1 block">
          {p.t('attendance.imports.fileLabel')}
        </Typography.Text>
        <input
          aria-label={p.t('attendance.imports.pickFile')}
          type="file"
          accept={p.template === WISE_EYE ? '.xlsx' : '.xlsx,.csv'}
          onChange={(e: ChangeEvent<HTMLInputElement>) => {
            p.onFileChange(e.target.files?.[0] ?? null);
          }}
        />
      </div>
      <Button
        type="primary"
        icon={<UploadOutlined />}
        disabled={!p.hasFile}
        loading={p.uploading}
        onClick={p.onUpload}
      >
        {p.t('attendance.imports.uploadButton')}
      </Button>
    </div>
  );
}

/** The chosen template and file, and the upload of them; the result of the last upload. */
function useUpload(companyId: string) {
  const notify = useNotify();
  const upload = useImportAttendanceFile();
  const [template, setTemplate] = useState<string>(WISE_EYE);
  const [file, setFile] = useState<File | null>(null);
  const [result, setResult] = useState<AttendanceImportResult | null>(null);

  async function run(): Promise<void> {
    if (!file || upload.isPending) {
      return;
    }
    const wiseEye = template === WISE_EYE;
    try {
      setResult(
        await upload.mutateAsync(
          wiseEye
            ? { companyId, format: WISE_EYE, file }
            : { companyId, format: 'COLUMNS', mappingId: template, file },
        ),
      );
      notify.success('attendance.done.importFile');
    } catch (err) {
      notify.error(errorKey(err as Error));
    }
  }
  return { upload, template, setTemplate, file, setFile, result, run };
}

/**
 * Upload timekeeper files (the Wise Eye On 39 statement or a column mapping), inspect row errors, link
 * unknown codes, and view recent batches (US-21, TASK-036 AC7-AC10, AC28).
 */
export function ImportTab({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const mappings = useImportMappings(companyId);
  const recent = useRecentImports(companyId);
  const u = useUpload(companyId);

  return (
    <Space orientation="vertical" size="middle" className="w-full">
      <ErrorAlert error={mappings.error ?? recent.error ?? u.upload.error} />
      <Card>
        <Space orientation="vertical" size="middle" className="w-full">
          <UploadControls
            t={t}
            mappings={mappings.data ?? []}
            loadingMappings={mappings.isLoading}
            template={u.template}
            onTemplateChange={u.setTemplate}
            hasFile={u.file !== null}
            onFileChange={u.setFile}
            uploading={u.upload.isPending}
            onUpload={() => {
              void u.run();
            }}
          />
          {u.template === WISE_EYE && (
            <Typography.Text type="secondary">
              {t('attendance.imports.wiseEyeHint')}
            </Typography.Text>
          )}
          <ImportResultPanel companyId={companyId} result={u.result} t={t} />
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
