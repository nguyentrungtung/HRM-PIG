import { MailOutlined, PhoneOutlined, TeamOutlined } from '@ant-design/icons';
import { Avatar, Button, Drawer, Empty, Skeleton, Tag } from 'antd';
import { useMemo, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import { useDirectory, type DirectoryEntry } from '../api/useDirectory';
import { unitSubtreeIds, type OrgChartUnit } from '../api/useOrgChart';
import { QueryError } from './QueryError';

interface UnitMembersDrawerProps {
  unit: OrgChartUnit | null;
  allUnits: readonly OrgChartUnit[];
  onClose: () => void;
}

/** Drawer listing active members (primary and concurrent) of the selected org-chart unit (AC29.3). */
export function UnitMembersDrawer({
  unit,
  allUnits,
  onClose,
}: UnitMembersDrawerProps): ReactElement {
  const { t } = useTranslation();
  const open = unit !== null;
  const members = useDirectory(
    { unitId: unit?.id, includeSubunits: true, page: 0, size: 50 },
    open,
  );
  const subtree = useMemo(
    () => (unit ? unitSubtreeIds(allUnits, unit.id) : new Set<string>()),
    [allUnits, unit],
  );

  return (
    <Drawer
      open={open}
      onClose={onClose}
      size={420}
      title={unit ? t('organization.orgChart.drawerTitle', { name: unit.name }) : undefined}
      extra={
        unit && (
          <Link to={paths.directoryForUnit(unit.id, unit.companyId)}>
            <Button type="link" size="small">
              {t('organization.orgChart.viewInDirectory')}
            </Button>
          </Link>
        )
      }
    >
      {unit && (
        <div className="flex flex-col gap-4">
          <UnitSummaryBox unit={unit} />
          <DrawerMembersBody
            isLoading={members.isLoading}
            isError={members.isError}
            content={members.data?.content}
            subtree={subtree}
            onRetry={() => {
              void members.refetch();
            }}
          />
        </div>
      )}
    </Drawer>
  );
}

function UnitSummaryBox({ unit }: { unit: OrgChartUnit }): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="rounded border border-border bg-bg p-3 text-sm">
      <div className="font-medium text-text">
        {t('organization.orgChart.drawerHead', {
          name: unit.headName ?? t('organization.orgChart.headUnassigned'),
        })}
      </div>
      <div className="mt-1 flex items-center gap-1.5 text-text-muted">
        <TeamOutlined aria-hidden="true" />
        <span>{t('organization.orgChart.employeeCount', { count: unit.totalEmployeeCount })}</span>
      </div>
    </div>
  );
}

function DrawerMembersBody({
  isLoading,
  isError,
  content,
  subtree,
  onRetry,
}: {
  isLoading: boolean;
  isError: boolean;
  content?: readonly DirectoryEntry[];
  subtree: ReadonlySet<string>;
  onRetry: () => void;
}): ReactElement | null {
  const { t } = useTranslation();
  if (isLoading) return <Skeleton active paragraph={{ rows: 5 }} />;
  if (isError) return <QueryError onRetry={onRetry} />;
  if (!content) return null;
  if (content.length === 0) return <Empty description={t('organization.orgChart.drawerEmpty')} />;

  return (
    <ul className="flex flex-col divide-y divide-border">
      {content.map((member) => (
        <MemberRow key={member.id} member={member} isConcurrentHere={!subtree.has(member.unitId)} />
      ))}
    </ul>
  );
}

function MemberRow({
  member,
  isConcurrentHere,
}: {
  member: DirectoryEntry;
  isConcurrentHere: boolean;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <li className="flex items-start gap-3 py-3">
      <Avatar size={36} className="shrink-0 bg-primary text-xs font-semibold text-white">
        {member.fullName.trim().charAt(0).toUpperCase() || '?'}
      </Avatar>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-2">
          <span className="font-medium text-text">{member.fullName}</span>
          {isConcurrentHere && (
            <Tag color="blue" className="m-0">
              {t('organization.directory.concurrentBadge')}
            </Tag>
          )}
        </div>
        <div className="text-xs text-text-muted">
          {member.jobTitle} · {member.unitName}
        </div>
        <div className="mt-1 flex flex-wrap gap-x-3 gap-y-1 text-xs">
          <a
            href={`mailto:${member.email}`}
            className="inline-flex items-center gap-1 text-link hover:underline"
          >
            <MailOutlined aria-hidden="true" />
            <span>{member.email}</span>
          </a>
          <a
            href={`tel:${member.phone}`}
            className="inline-flex items-center gap-1 text-link hover:underline"
          >
            <PhoneOutlined aria-hidden="true" />
            <span>{member.phone}</span>
          </a>
        </div>
      </div>
    </li>
  );
}
