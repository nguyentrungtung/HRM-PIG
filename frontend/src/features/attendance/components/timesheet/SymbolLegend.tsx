import { Typography } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { AttendanceSymbol } from '../../api/useTimesheet';

/** The symbol legend under a timesheet (AC19, AC22): each symbol the company shows and what it stands for. */
export function SymbolLegend({ legend }: { legend: readonly AttendanceSymbol[] }): ReactElement {
  const { t } = useTranslation();
  return (
    <section aria-label={t('attendance.timesheet.legend')} className="mt-4">
      <Typography.Text strong>{t('attendance.timesheet.legend')}</Typography.Text>
      <ul className="mt-2 grid grid-cols-2 gap-x-6 gap-y-1 pl-0 sm:grid-cols-3 lg:grid-cols-5">
        {legend.map((item) => (
          <li key={item.code} className="flex list-none items-center gap-2">
            <span className="inline-block min-w-8 rounded border border-border px-1 text-center font-medium">
              {item.symbol}
            </span>
            <span>{t(`attendance.timesheet.codes.${item.code}`, { defaultValue: item.code })}</span>
          </li>
        ))}
      </ul>
      <Typography.Paragraph type="secondary" className="mt-2 mb-0">
        {t('attendance.timesheet.legendCombined')}
      </Typography.Paragraph>
    </section>
  );
}
