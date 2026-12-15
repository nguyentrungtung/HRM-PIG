import { LinkOutlined } from '@ant-design/icons';
import { Button, Space, Table, Typography } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import { useLinkAttendanceCode, type UnmatchedAttendanceCode } from '../api/useAttendance';

interface LinkCellProps {
  companyId: string;
  code: string;
  linked: boolean;
  onLinked: (code: string) => void;
}

/** Picks the employee who carries a machine code, then saves the link (AC28). */
function LinkCell({ companyId, code, linked, onLinked }: LinkCellProps): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const link = useLinkAttendanceCode();
  const [employeeId, setEmployeeId] = useState<string | null>(null);

  if (linked) {
    return <Typography.Text type="success">{t('attendance.imports.linked')}</Typography.Text>;
  }
  async function save(): Promise<void> {
    if (employeeId === null) {
      return;
    }
    try {
      await link.mutateAsync({ companyId, attendanceCode: code, employeeId });
      notify.success('attendance.done.linkCode');
      onLinked(code);
    } catch (err) {
      notify.error(errorKey(err as Error));
    }
  }
  return (
    <Space.Compact className="w-full">
      <div className="min-w-56 flex-1">
        <EmployeeSelect
          companyId={companyId}
          value={employeeId}
          onChange={setEmployeeId}
          placeholder={t('attendance.imports.pickEmployee')}
        />
      </div>
      <Button
        icon={<LinkOutlined />}
        aria-label={t('attendance.imports.linkButton', { code })}
        disabled={employeeId === null}
        loading={link.isPending}
        onClick={() => {
          void save();
        }}
      >
        {t('attendance.imports.link')}
      </Button>
    </Space.Compact>
  );
}

/**
 * Codes in the statement that no employee carries yet (AC10). Linking one lets the next import of the
 * same file add its punches; punches already stored are skipped (AC9).
 */
export function UnmatchedCodesTable({
  companyId,
  codes,
}: {
  companyId: string;
  codes: UnmatchedAttendanceCode[];
}): ReactElement | null {
  const { t } = useTranslation();
  const [linked, setLinked] = useState<string[]>([]);
  if (codes.length === 0) {
    return null;
  }
  return (
    <div>
      <Typography.Title level={5}>{t('attendance.imports.unmatchedTitle')}</Typography.Title>
      <Typography.Paragraph type="secondary">
        {t('attendance.imports.unmatchedHint')}
      </Typography.Paragraph>
      <Table
        rowKey="attendanceCode"
        size="small"
        dataSource={codes}
        pagination={false}
        columns={[
          {
            title: t('attendance.imports.attendanceCode'),
            dataIndex: 'attendanceCode',
            key: 'attendanceCode',
            width: 120,
          },
          {
            title: t('attendance.imports.machineName'),
            dataIndex: 'employeeName',
            key: 'employeeName',
          },
          {
            title: t('attendance.imports.punches'),
            dataIndex: 'punches',
            key: 'punches',
            width: 90,
          },
          {
            title: t('attendance.imports.employee'),
            key: 'link',
            render: (_: unknown, row: UnmatchedAttendanceCode) => (
              <LinkCell
                companyId={companyId}
                code={row.attendanceCode}
                linked={linked.includes(row.attendanceCode)}
                onLinked={(code) => {
                  setLinked((prev) => [...prev, code]);
                }}
              />
            ),
          },
        ]}
      />
    </div>
  );
}
