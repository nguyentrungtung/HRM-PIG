import { DownloadOutlined, InfoCircleOutlined } from '@ant-design/icons';
import { Button, DatePicker, Tag, Tooltip, Typography } from 'antd';
import type { Dayjs } from 'dayjs';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { HeadcountReportResponse } from '../api/useReporting';

interface HeadcountToolbarProps {
  scope: HeadcountReportResponse['scope'] | undefined;
  monthValue: Dayjs;
  exporting: boolean;
  canExport: boolean;
  onMonthChange: (next: Dayjs) => void;
  onExport: () => void;
}

/** Title, period-boundary tooltip, month picker and export action for HeadcountReportPage. */
export function HeadcountToolbar({
  scope,
  monthValue,
  exporting,
  canExport,
  onMonthChange,
  onExport,
}: HeadcountToolbarProps): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <div className="flex flex-wrap items-center gap-2">
        <Typography.Title level={3} className="!mb-0">
          {t('reporting.headcount.title')}
        </Typography.Title>
        <Tooltip title={t('reporting.headcount.periodHint')}>
          <Button
            type="text"
            size="small"
            aria-label={t('reporting.headcount.periodHint')}
            icon={<InfoCircleOutlined />}
          />
        </Tooltip>
        {scope ? <Tag color="blue">{t(`reporting.headcount.scopeLabel.${scope}`)}</Tag> : null}
      </div>
      <div className="flex flex-wrap items-center gap-3">
        <DatePicker
          picker="month"
          format="MM/YYYY"
          allowClear={false}
          aria-label={t('reporting.headcount.month')}
          value={monthValue}
          onChange={(next) => {
            if (next) {
              onMonthChange(next);
            }
          }}
        />
        <Button
          type="primary"
          icon={<DownloadOutlined />}
          loading={exporting}
          disabled={!canExport}
          onClick={onExport}
        >
          {t('reporting.headcount.export')}
        </Button>
      </div>
    </div>
  );
}
