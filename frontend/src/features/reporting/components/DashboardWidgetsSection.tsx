import { Tag } from 'antd';
import dayjs from 'dayjs';
import type { ReactElement, ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import type {
  BirthdaysWidget,
  ExpiringContractsWidget,
  ExpiringDocumentsWidget,
  HrDashboardResponse,
  PendingRequestsWidget,
} from '../api/useReporting';

interface DashboardWidgetsSectionProps {
  data: HrDashboardResponse;
  canViewEmployees: boolean;
  canViewDocuments: boolean;
  canViewRequests: boolean;
  canApproveRequests: boolean;
}

function WidgetCard({
  title,
  count,
  viewAllTo,
  viewAllLabel,
  children,
}: {
  title: string;
  count: number;
  viewAllTo?: string;
  viewAllLabel?: string;
  children: ReactNode;
}): ReactElement {
  return (
    <div className="rounded-md border border-border bg-surface p-4">
      <div className="mb-3 flex items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <h2 className="text-base font-semibold text-text">{title}</h2>
          <Tag>{count}</Tag>
        </div>
        {viewAllTo && viewAllLabel ? (
          <Link to={viewAllTo} className="text-sm text-link hover:underline">
            {viewAllLabel}
          </Link>
        ) : null}
      </div>
      {children}
    </div>
  );
}

function EmployeeName({
  employeeId,
  name,
  canLink,
}: {
  employeeId: string;
  name: string;
  canLink: boolean;
}): ReactElement {
  if (!canLink) {
    return <span className="font-medium text-text">{name}</span>;
  }
  return (
    <Link to={paths.employee(employeeId)} className="font-medium text-link hover:underline">
      {name}
    </Link>
  );
}

function DaysRemaining({ days }: { days: number }): ReactElement {
  const { t } = useTranslation();
  return (
    <span className="shrink-0 text-xs font-medium text-text-muted">
      {days <= 0
        ? t('reporting.dashboard.widgets.daysToday')
        : t('reporting.dashboard.widgets.daysRemaining', { count: days })}
    </span>
  );
}

function formatDayMonth(month: number, day: number): string {
  return `${String(day).padStart(2, '0')}/${String(month).padStart(2, '0')}`;
}

function ExpiringContractsCard({
  widget,
  canViewEmployees,
}: {
  widget: ExpiringContractsWidget;
  canViewEmployees: boolean;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <WidgetCard
      title={t('reporting.dashboard.widgets.expiringContracts')}
      count={widget.totalCount}
      viewAllTo={canViewEmployees ? paths.expiringContracts : undefined}
      viewAllLabel={t('reporting.dashboard.widgets.viewAllContracts')}
    >
      {widget.items.length === 0 ? (
        <p className="text-sm text-text-muted">{t('reporting.dashboard.widgets.emptyList')}</p>
      ) : (
        <ul className="divide-y divide-border">
          {widget.items.map((item) => (
            <li key={item.contractId} className="flex items-center justify-between gap-2 py-2">
              <div className="min-w-0">
                <EmployeeName
                  employeeId={item.employeeId}
                  name={item.employeeName}
                  canLink={canViewEmployees}
                />
                <div className="truncate text-xs text-text-muted">
                  {item.contractNumber} · {dayjs(item.endDate).format('DD/MM/YYYY')}
                </div>
              </div>
              <DaysRemaining days={item.daysRemaining} />
            </li>
          ))}
        </ul>
      )}
    </WidgetCard>
  );
}

function ExpiringDocumentsCard({
  widget,
  canViewEmployees,
  canViewDocuments,
}: {
  widget: ExpiringDocumentsWidget;
  canViewEmployees: boolean;
  canViewDocuments: boolean;
}): ReactElement {
  const { t } = useTranslation();
  let body: ReactNode;
  if (!widget.accessible) {
    body = (
      <p className="text-sm text-text-muted">
        {t('reporting.dashboard.widgets.documentsForbidden')}
      </p>
    );
  } else if (widget.items.length === 0) {
    body = <p className="text-sm text-text-muted">{t('reporting.dashboard.widgets.emptyList')}</p>;
  } else {
    body = (
      <ul className="divide-y divide-border">
        {widget.items.map((item) => (
          <li key={item.documentId} className="flex items-center justify-between gap-2 py-2">
            <div className="min-w-0">
              <div className="truncate font-medium text-text">{item.originalName}</div>
              <div className="truncate text-xs text-text-muted">
                <EmployeeName
                  employeeId={item.employeeId}
                  name={item.employeeName}
                  canLink={canViewEmployees}
                />{' '}
                · {item.docTypeName} · {dayjs(item.expiresAt).format('DD/MM/YYYY')}
              </div>
            </div>
            <DaysRemaining days={item.daysRemaining} />
          </li>
        ))}
      </ul>
    );
  }
  return (
    <WidgetCard
      title={t('reporting.dashboard.widgets.expiringDocuments')}
      count={widget.totalCount}
      viewAllTo={widget.accessible && canViewDocuments ? paths.expiringDocuments : undefined}
      viewAllLabel={t('reporting.dashboard.widgets.viewAllDocuments')}
    >
      {body}
    </WidgetCard>
  );
}

function BirthdaysCard({
  widget,
  canViewEmployees,
}: {
  widget: BirthdaysWidget;
  canViewEmployees: boolean;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <WidgetCard title={t('reporting.dashboard.widgets.birthdays')} count={widget.totalCount}>
      {widget.items.length === 0 ? (
        <p className="text-sm text-text-muted">{t('reporting.dashboard.widgets.emptyList')}</p>
      ) : (
        <ul className="divide-y divide-border">
          {widget.items.map((item) => (
            <li key={item.employeeId} className="flex items-center justify-between gap-2 py-2">
              <div className="min-w-0">
                <EmployeeName
                  employeeId={item.employeeId}
                  name={item.fullName}
                  canLink={canViewEmployees}
                />
                {item.unitName ? (
                  <div className="truncate text-xs text-text-muted">{item.unitName}</div>
                ) : null}
              </div>
              <span className="shrink-0 text-sm font-medium text-text">
                {formatDayMonth(item.birthMonth, item.birthDay)}
              </span>
            </li>
          ))}
        </ul>
      )}
    </WidgetCard>
  );
}

function PendingRequestsCard({
  widget,
  canOpenRequest,
  canApproveRequests,
}: {
  widget: PendingRequestsWidget;
  canOpenRequest: boolean;
  canApproveRequests: boolean;
}): ReactElement {
  const { t } = useTranslation();
  let body: ReactNode;
  if (!widget.accessible) {
    body = (
      <p className="text-sm text-text-muted">{t('reporting.dashboard.widgets.pendingForbidden')}</p>
    );
  } else if (widget.items.length === 0) {
    body = <p className="text-sm text-text-muted">{t('reporting.dashboard.widgets.emptyList')}</p>;
  } else {
    body = (
      <ul className="divide-y divide-border">
        {widget.items.map((item) => (
          <li key={item.requestId} className="flex items-center justify-between gap-2 py-2">
            <div className="min-w-0">
              {canOpenRequest ? (
                <Link
                  to={paths.request(item.requestId)}
                  className="block truncate font-medium text-link hover:underline"
                >
                  {item.typeName}
                </Link>
              ) : (
                <span className="block truncate font-medium text-text">{item.typeName}</span>
              )}
              <div className="truncate text-xs text-text-muted">{item.submitterName}</div>
            </div>
            <span className="shrink-0 text-xs text-text-muted">
              {dayjs(item.submittedAt).format('DD/MM/YYYY')}
            </span>
          </li>
        ))}
      </ul>
    );
  }
  return (
    <WidgetCard
      title={t('reporting.dashboard.widgets.pendingRequests')}
      count={widget.totalCount}
      viewAllTo={widget.accessible && canApproveRequests ? paths.approvals : undefined}
      viewAllLabel={t('reporting.dashboard.widgets.viewAllPendingRequests')}
    >
      {body}
    </WidgetCard>
  );
}

/** Four operational dashboard lists with permission-aware links and 30-day/monthly boundaries. */
export function DashboardWidgetsSection({
  data,
  canViewEmployees,
  canViewDocuments,
  canViewRequests,
  canApproveRequests,
}: DashboardWidgetsSectionProps): ReactElement {
  return (
    <section className="grid grid-cols-1 gap-3 lg:grid-cols-2">
      <ExpiringContractsCard widget={data.expiringContracts} canViewEmployees={canViewEmployees} />
      <ExpiringDocumentsCard
        widget={data.expiringDocuments}
        canViewEmployees={canViewEmployees}
        canViewDocuments={canViewDocuments}
      />
      <BirthdaysCard widget={data.birthdays} canViewEmployees={canViewEmployees} />
      <PendingRequestsCard
        widget={data.pendingRequests}
        canOpenRequest={canViewRequests || canApproveRequests}
        canApproveRequests={canApproveRequests}
      />
    </section>
  );
}
