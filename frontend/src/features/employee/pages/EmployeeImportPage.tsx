import { DownloadOutlined, UploadOutlined } from '@ant-design/icons';
import { Alert, Button, Empty, Progress, Result, Skeleton, Table, Upload } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import { ExcelImportPanel } from '../../../shared/ui/ExcelImportPanel';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { errorKey } from '../api/errors';
import {
  MAX_IMPORT_BYTES,
  importUrls,
  useImportJob,
  useStartImport,
  type EmployeeImportJob,
  type ImportCellError,
} from '../api/useEmployeeImport';
import { ApiError } from '../../../shared/api/client';

function errorColumns(t: TFunction): ColumnsType<ImportCellError> {
  return [
    { title: t('employee.import.row'), dataIndex: 'row', key: 'row', width: 90 },
    { title: t('employee.import.column'), dataIndex: 'column', key: 'column', width: 200 },
    { title: t('employee.import.reason'), dataIndex: 'message', key: 'message' },
  ];
}

function uploadError(t: TFunction, error: Error): string {
  if (
    error instanceof ApiError &&
    error.code === 'EMPLOYEE_IMPORT_COLUMNS' &&
    Array.isArray(error.properties.missingColumns)
  ) {
    return t('employee.import.missingColumns', {
      columns: (error.properties.missingColumns as string[]).join(', '),
    });
  }
  return t(errorKey(error));
}

function JobState({ job }: { job: EmployeeImportJob }): ReactElement {
  const { t } = useTranslation();
  if (job.status === 'SUCCEEDED') {
    return (
      <Result
        status="success"
        title={t('employee.import.done', { count: job.createdCount.toLocaleString('vi-VN') })}
        extra={
          <Link to={paths.employees}>
            <Button type="primary">{t('employee.import.toList')}</Button>
          </Link>
        }
      />
    );
  }
  if (job.status === 'FAILED') {
    return (
      <div>
        <Alert
          type="error"
          showIcon
          className="mb-3"
          title={t('employee.import.failed', { count: job.errors.length })}
          action={
            <a href={importUrls.errors(job.id)} download>
              <Button icon={<DownloadOutlined />}>{t('employee.import.downloadErrors')}</Button>
            </a>
          }
        />
        <Table<ImportCellError>
          rowKey={(e) => `${String(e.row)}-${e.column}-${e.message}`}
          size="small"
          dataSource={job.errors}
          columns={errorColumns(t)}
          pagination={{ pageSize: 50, hideOnSinglePage: true }}
        />
      </div>
    );
  }
  const percent = job.totalRows === 0 ? 0 : Math.round((job.processedRows / job.totalRows) * 100);
  return (
    <div aria-live="polite">
      <p className="mb-2">
        {job.processedRows === 0
          ? t('employee.import.checking', { total: job.totalRows })
          : t('employee.import.writing', { done: job.processedRows, total: job.totalRows })}
      </p>
      <Progress percent={percent} status="active" />
    </div>
  );
}

/** File picker: refuses files over 10 MB, otherwise uploads and reports the new import. */
function UploadButton(props: {
  companyId: string;
  busy: boolean;
  onStarted: (jobId: string | undefined) => void;
  onTooBig: (tooBig: boolean) => void;
  start: ReturnType<typeof useStartImport>;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Upload
      accept=".xlsx"
      showUploadList={false}
      disabled={props.busy}
      beforeUpload={(file) => {
        const tooBig = file.size > MAX_IMPORT_BYTES;
        props.onTooBig(tooBig);
        if (!tooBig) {
          props.onStarted(undefined);
          props.start.mutate(
            { companyId: props.companyId, file },
            {
              onSuccess: (created) => {
                props.onStarted(created.id);
              },
            },
          );
        }
        return false;
      }}
    >
      <Button type="primary" icon={<UploadOutlined />} loading={props.busy}>
        {t('employee.import.upload')}
      </Button>
    </Upload>
  );
}

function isFinished(job: EmployeeImportJob | undefined): boolean {
  return job?.status === 'SUCCEEDED' || job?.status === 'FAILED';
}

/** Opening labour contracts from Excel (TASK-036 AC6), for whoever may change records. */
function ContractImport({ companyId }: { companyId: string }): ReactElement | null {
  const { t } = useTranslation();
  const me = useMe();
  if (!can(me.data, companyId, 'EMPLOYEES:UPDATE')) return null;
  return (
    <div className="mt-8">
      <ExcelImportPanel
        title={t('employee.contractImport.title')}
        hint={t('employee.contractImport.hint')}
        templateUrl="/api/v1/contract-import-template"
        uploadPath={`/companies/${encodeURIComponent(companyId)}/contract-imports`}
      />
    </div>
  );
}

/** Opening employee salary profiles from Excel (TASK-075 AC4, US-53), requires SENSITIVE:VIEW. */
function SalaryOpeningImport({ companyId }: { companyId: string }): ReactElement | null {
  const { t } = useTranslation();
  const me = useMe();
  if (!can(me.data, companyId, 'PAYROLL:CREATE') || !can(me.data, companyId, 'SENSITIVE:VIEW')) {
    return null;
  }
  return (
    <div className="mt-6">
      <ExcelImportPanel
        title={t('employee.salaryImport.title')}
        hint={t('employee.salaryImport.hint')}
        templateUrl="/api/v1/salary-opening-import-template"
        uploadPath={`/companies/${encodeURIComponent(companyId)}/employee-salaries/opening-imports`}
      />
    </div>
  );
}

/** Opening assets from Excel (TASK-075 AC5, US-53), requires ASSETS:CREATE. */
function AssetOpeningImport({ companyId }: { companyId: string }): ReactElement | null {
  const { t } = useTranslation();
  const me = useMe();
  if (!can(me.data, companyId, 'ASSETS:CREATE')) return null;
  return (
    <div className="mt-6">
      <ExcelImportPanel
        title={t('employee.assetImport.title')}
        hint={t('employee.assetImport.hint')}
        templateUrl="/api/v1/asset-opening-import-template"
        uploadPath={`/companies/${encodeURIComponent(companyId)}/assets/opening-imports`}
      />
    </div>
  );
}

/** Import employee records from the Excel template (US-06): upload, progress, result or errors. */
export function EmployeeImportPage(): ReactElement {
  const { t } = useTranslation();
  const { companyId, isPending } = useWorkingCompany();
  const start = useStartImport();
  const [jobId, setJobId] = useState<string>();
  const [tooBig, setTooBig] = useState(false);
  const job = useImportJob(jobId);
  if (isPending) {
    return <Skeleton active />;
  }
  if (!companyId) {
    return <Empty />;
  }
  const running = jobId !== undefined && !isFinished(job.data);
  return (
    <section>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-semibold">{t('employee.import.title')}</h1>
        <a href={importUrls.template} download>
          <Button icon={<DownloadOutlined />}>{t('employee.import.template')}</Button>
        </a>
      </div>
      <p className="mb-4 text-text-muted">{t('employee.import.hint')}</p>
      <UploadButton
        companyId={companyId}
        busy={start.isPending || running}
        onStarted={setJobId}
        onTooBig={setTooBig}
        start={start}
      />
      <div className="mt-4">
        {tooBig && <Alert type="error" showIcon title={t('employee.import.tooBig')} />}
        {start.error && <Alert type="error" showIcon title={uploadError(t, start.error)} />}
        {job.error && <Alert type="error" showIcon title={t(errorKey(job.error))} />}
        {job.data && <JobState job={job.data} />}
      </div>
      <ContractImport companyId={companyId} />
      <SalaryOpeningImport companyId={companyId} />
      <AssetOpeningImport companyId={companyId} />
    </section>
  );
}
