import { EditOutlined, PlusOutlined } from '@ant-design/icons';
import { Button, Empty, Select, Skeleton, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import {
  useRegisters,
  type CorrespondenceRegisterResponse,
  type LetterDirection,
} from '../api/useCorrespondence';
import { ErrorAlert } from '../components/ErrorAlert';
import { RegisterFormModal } from '../components/RegisterFormModal';

function renderDirectionTag(t: TFunction, dir: LetterDirection): ReactElement {
  return (
    <Tag color={dir === 'INCOMING' ? '#0969DA' : '#1F6FEB'}>
      {t(`correspondence.directions.${dir}`)}
    </Tag>
  );
}

function renderRegisterStatus(t: TFunction, row: CorrespondenceRegisterResponse): ReactElement {
  return (
    <span className="inline-flex flex-wrap gap-1">
      <Tag color={row.active ? '#1A7F37' : '#59636E'}>
        {row.active ? t('correspondence.registers.active') : t('correspondence.registers.inactive')}
      </Tag>
      {row.isDefault ? <Tag color="#0969DA">{t('correspondence.registers.defaultYes')}</Tag> : null}
    </span>
  );
}

function buildColumns(
  t: TFunction,
  canUpdate: boolean,
  onEdit: (row: CorrespondenceRegisterResponse) => void,
): ColumnsType<CorrespondenceRegisterResponse> {
  const cols: ColumnsType<CorrespondenceRegisterResponse> = [
    { title: t('correspondence.registers.name'), dataIndex: 'name', key: 'name' },
    {
      title: t('correspondence.registers.direction'),
      dataIndex: 'direction',
      key: 'direction',
      render: (dir: LetterDirection) => renderDirectionTag(t, dir),
    },
    {
      title: t('correspondence.registers.code'),
      dataIndex: 'code',
      key: 'code',
      render: (code?: string | null) => code ?? '—',
    },
    { title: t('correspondence.registers.year'), dataIndex: 'year', key: 'year' },
    {
      title: t('correspondence.registers.currentNumber'),
      dataIndex: 'currentNumber',
      key: 'currentNumber',
    },
    {
      title: t('correspondence.registers.status'),
      key: 'status',
      render: (_, row) => renderRegisterStatus(t, row),
    },
  ];
  if (canUpdate) {
    cols.push({
      title: '',
      key: 'actions',
      width: 110,
      render: (_, row) => (
        <Button
          size="small"
          icon={<EditOutlined />}
          onClick={() => {
            onEdit(row);
          }}
        >
          {t('access.edit')}
        </Button>
      ),
    });
  }
  return cols;
}

function RegisterFilters({
  direction,
  year,
  onDirectionChange,
  onYearChange,
}: {
  direction: LetterDirection | undefined;
  year: number | undefined;
  onDirectionChange: (v: LetterDirection | undefined) => void;
  onYearChange: (v: number | undefined) => void;
}): ReactElement {
  const { t } = useTranslation();
  const currentYear = new Date().getFullYear();
  const yearOptions = [currentYear - 1, currentYear, currentYear + 1].map((y) => ({
    value: y,
    label: String(y),
  }));
  return (
    <div className="mb-4 flex flex-wrap items-center gap-3">
      <Select
        allowClear
        className="w-48"
        placeholder={t('correspondence.registers.allDirections')}
        value={direction}
        options={[
          { value: 'INCOMING', label: t('correspondence.directions.INCOMING') },
          { value: 'OUTGOING', label: t('correspondence.directions.OUTGOING') },
        ]}
        onChange={onDirectionChange}
      />
      <Select
        allowClear
        className="w-36"
        placeholder={t('correspondence.registers.allYears')}
        value={year}
        options={yearOptions}
        onChange={onYearChange}
      />
    </div>
  );
}

function RegisterTableBody({
  isLoading,
  rows,
  canUpdate,
  onEdit,
}: {
  isLoading: boolean;
  rows: CorrespondenceRegisterResponse[];
  canUpdate: boolean;
  onEdit: (row: CorrespondenceRegisterResponse) => void;
}): ReactElement {
  const { t } = useTranslation();
  if (isLoading) return <Skeleton active />;
  if (rows.length === 0) return <Empty description={t('correspondence.registers.empty')} />;
  return (
    <Table
      rowKey="id"
      dataSource={rows}
      columns={buildColumns(t, canUpdate, onEdit)}
      pagination={false}
      scroll={{ x: true }}
    />
  );
}

export function CorrespondenceRegistersPage(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const { companyId } = useWorkingCompany();
  const [direction, setDirection] = useState<LetterDirection | undefined>(undefined);
  const [year, setYear] = useState<number | undefined>(undefined);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<CorrespondenceRegisterResponse | null>(null);
  const registers = useRegisters(companyId, direction, year);
  const canCreate = can(me.data, companyId, 'CORRESPONDENCE:CREATE');
  const canUpdate = can(me.data, companyId, 'CORRESPONDENCE:UPDATE');

  return (
    <div>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="m-0 text-xl font-semibold text-text">
          {t('correspondence.registers.title')}
        </h1>
        {canCreate && companyId ? (
          <Button
            type="primary"
            icon={<PlusOutlined />}
            onClick={() => {
              setEditing(null);
              setModalOpen(true);
            }}
          >
            {t('correspondence.registers.add')}
          </Button>
        ) : null}
      </div>
      <RegisterFilters
        direction={direction}
        year={year}
        onDirectionChange={setDirection}
        onYearChange={setYear}
      />
      <ErrorAlert error={registers.error} />
      <RegisterTableBody
        isLoading={registers.isLoading}
        rows={registers.data ?? []}
        canUpdate={canUpdate}
        onEdit={(row) => {
          setEditing(row);
          setModalOpen(true);
        }}
      />
      {companyId ? (
        <RegisterFormModal
          open={modalOpen}
          companyId={companyId}
          editing={editing}
          onClose={() => {
            setModalOpen(false);
          }}
        />
      ) : null}
    </div>
  );
}
