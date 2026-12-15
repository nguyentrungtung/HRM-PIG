import { DownloadOutlined, UploadOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Table, Typography, Upload } from 'antd';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { ApiError } from '../api/client';
import {
  downloadErrorReport,
  FILE_INVALID,
  MAX_IMPORT_BYTES,
  rowErrors,
  useExcelImport,
  type ImportRowError,
} from '../api/excelImport';

const SHOWN_ERRORS = 5;

function failure(t: TFunction, error: Error): string {
  if (!(error instanceof ApiError)) return t('common.excelImport.failed');
  if (error.code === FILE_INVALID) {
    const missing = error.properties.missingColumns;
    return Array.isArray(missing)
      ? t('common.excelImport.missingColumns', { columns: missing.join(', ') })
      : t('common.excelImport.fileInvalid');
  }
  if (error.status === 403) return t('common.excelImport.forbidden');
  return t('common.excelImport.failed');
}

function RowErrors({ errors }: { errors: ImportRowError[] }): ReactElement {
  const { t } = useTranslation();
  const [busy, setBusy] = useState(false);
  return (
    <div className="mt-3">
      <Alert
        type="error"
        showIcon
        title={t('common.excelImport.rowsInvalid', { count: errors.length })}
        action={
          <Button
            size="small"
            icon={<DownloadOutlined />}
            loading={busy}
            onClick={() => {
              setBusy(true);
              void downloadErrorReport(errors).finally(() => {
                setBusy(false);
              });
            }}
          >
            {t('common.excelImport.errorFile')}
          </Button>
        }
      />
      <Table<ImportRowError>
        className="mt-2"
        size="small"
        rowKey={(e) => `${String(e.row)}-${e.column ?? ''}`}
        pagination={false}
        dataSource={errors.slice(0, SHOWN_ERRORS)}
        columns={[
          { title: t('common.excelImport.row'), dataIndex: 'row', width: 80 },
          { title: t('common.excelImport.column'), dataIndex: 'column', width: 160 },
          { title: t('common.excelImport.reason'), dataIndex: 'message' },
        ]}
      />
    </div>
  );
}

function Outcome(props: {
  imported: number | undefined;
  error: Error | null;
}): ReactElement | null {
  const { t } = useTranslation();
  const errors = rowErrors(props.error);
  if (errors.length > 0) return <RowErrors errors={errors} />;
  if (props.error) {
    return <Alert className="mt-3" type="error" showIcon title={failure(t, props.error)} />;
  }
  if (props.imported === undefined) return null;
  return (
    <Alert
      className="mt-3"
      type="success"
      showIcon
      title={t('common.excelImport.done', { count: props.imported })}
    />
  );
}

/**
 * An all-or-nothing Excel import (TASK-036 AC5–AC6): the template, the upload, then either the
 * count written or the refused rows with their error file.
 */
export function ExcelImportPanel(props: {
  title: string;
  hint: string;
  templateUrl: string;
  uploadPath: string;
  onImported?: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const upload = useExcelImport(props.uploadPath);
  const [tooLarge, setTooLarge] = useState(false);
  return (
    <Card size="small" className="mb-4" title={props.title}>
      <Typography.Paragraph type="secondary">{props.hint}</Typography.Paragraph>
      <div className="flex flex-wrap gap-2">
        <a href={props.templateUrl} download>
          <Button icon={<DownloadOutlined />}>{t('common.excelImport.template')}</Button>
        </a>
        <Upload
          accept=".xlsx"
          showUploadList={false}
          beforeUpload={(file) => {
            setTooLarge(file.size > MAX_IMPORT_BYTES);
            if (file.size <= MAX_IMPORT_BYTES) {
              upload.mutate(file, { onSuccess: () => props.onImported?.() });
            }
            return false;
          }}
        >
          <Button type="primary" icon={<UploadOutlined />} loading={upload.isPending}>
            {t('common.excelImport.upload')}
          </Button>
        </Upload>
      </div>
      {tooLarge ? (
        <Alert className="mt-3" type="error" showIcon title={t('common.excelImport.tooLarge')} />
      ) : (
        <Outcome imported={upload.data?.imported} error={upload.error} />
      )}
    </Card>
  );
}
