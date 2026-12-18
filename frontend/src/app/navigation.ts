import {
  ApartmentOutlined,
  BarChartOutlined,
  ClockCircleOutlined,
  DesktopOutlined,
  DollarOutlined,
  FileTextOutlined,
  HomeOutlined,
  SafetyOutlined,
  SettingOutlined,
  TeamOutlined,
  UserOutlined,
} from '@ant-design/icons';
import type { ComponentType } from 'react';
import { can, type CurrentAccount } from '../features/identity';
import { paths } from '../shared/paths';

export interface MenuLink {
  to: string;
  /** i18n key */
  label: string;
  /** Authority needed in the working company (none: everyone); the system administrator sees everything. */
  authority?: string;
  /** Custom visibility predicate when a page bundles multiple independent permissions. */
  canShow?: (me: CurrentAccount | null | undefined, companyId: string | undefined) => boolean;
}

export interface MenuGroup {
  key: string;
  /** i18n key */
  label: string;
  icon: ComponentType;
  items: readonly MenuLink[];
}

export type MenuEntry = (MenuLink & { key: string; icon: ComponentType }) | MenuGroup;

/**
 * The main menu, grouped by module (TASK-051). A new feature adds its pages here and a `handle.crumb`
 * on its routes in router.tsx. Hiding a link is cosmetic — the backend enforces every right.
 */
const MENU: readonly MenuEntry[] = [
  { key: 'home', to: paths.home, label: 'layout.home', icon: HomeOutlined },
  {
    key: 'personal',
    label: 'layout.groups.personal',
    icon: UserOutlined,
    items: [
      { to: paths.me, label: 'employee.nav.mine' },
      { to: paths.myAttendance, label: 'attendance.nav.myAttendance' },
      { to: paths.myTimesheets, label: 'attendance.nav.myTimesheets' },
      { to: paths.myPayslips, label: 'payroll.nav.myPayslips' },
      { to: paths.myAssets, label: 'asset.nav.mine' },
      { to: paths.announcements, label: 'notification.nav.announcements' },
    ],
  },
  {
    key: 'employees',
    label: 'layout.groups.employees',
    icon: TeamOutlined,
    items: [
      { to: paths.employees, label: 'layout.items.employeeList', authority: 'EMPLOYEES:VIEW' },
      {
        to: paths.employeeImports,
        label: 'employee.import.title',
        canShow: (me, companyId) =>
          can(me, companyId, 'EMPLOYEES:CREATE') ||
          can(me, companyId, 'ASSETS:CREATE') ||
          (can(me, companyId, 'PAYROLL:CREATE') && can(me, companyId, 'SENSITIVE:VIEW')),
      },
      {
        to: paths.employeeCustomFields,
        label: 'employee.custom.title',
        authority: 'EMPLOYEES:UPDATE',
      },
      {
        to: paths.expiringContracts,
        label: 'employee.contracts.expiringTitle',
        authority: 'EMPLOYEES:VIEW',
      },
      {
        to: paths.reidentify,
        label: 'employee.reidentify.nav',
        authority: 'PRIVACY:VIEW',
      },
      {
        to: paths.expiringDocuments,
        label: 'document.nav.expiring',
        authority: 'DOCUMENTS:VIEW',
      },
      {
        to: paths.checklists,
        label: 'onboarding.nav.checklists',
        authority: 'ONBOARDING:VIEW',
      },
      {
        to: paths.onboardingTemplates,
        label: 'onboarding.nav.templates',
        authority: 'ONBOARDING:CREATE',
      },
    ],
  },
  {
    key: 'requests',
    label: 'layout.groups.requests',
    icon: FileTextOutlined,
    items: [
      {
        to: paths.requests,
        label: 'workflow.nav.mine',
        canShow: (me, companyId) =>
          can(me, companyId, 'REQUESTS:VIEW') || can(me, companyId, 'REQUESTS:CREATE'),
      },
      { to: paths.approvals, label: 'workflow.nav.approvals', authority: 'REQUESTS:APPROVE' },
      { to: paths.delegations, label: 'workflow.nav.delegations', authority: 'REQUESTS:APPROVE' },
      { to: paths.requestTypes, label: 'workflow.nav.types', authority: 'REQUEST_TYPES:VIEW' },
    ],
  },
  {
    key: 'attendance',
    label: 'layout.groups.attendance',
    icon: ClockCircleOutlined,
    items: [
      { to: paths.shifts, label: 'attendance.nav.shifts', authority: 'ATTENDANCE:VIEW' },
      {
        to: paths.attendanceImports,
        label: 'attendance.nav.imports',
        authority: 'ATTENDANCE:VIEW',
      },
      { to: paths.timesheets, label: 'attendance.nav.timesheets', authority: 'TIMESHEETS:VIEW' },
      { to: paths.leaveBalances, label: 'leave.nav.balances', authority: 'ATTENDANCE:VIEW' },
    ],
  },
  {
    key: 'payroll',
    label: 'layout.groups.payroll',
    icon: DollarOutlined,
    items: [
      {
        to: paths.payrollRuns,
        label: 'payroll.nav.runs',
        canShow: (me, companyId) =>
          can(me, companyId, 'PAYROLL:VIEW') && can(me, companyId, 'SENSITIVE:VIEW'),
      },
      { to: paths.payrollFormulas, label: 'payroll.nav.formulas', authority: 'PAYROLL:VIEW' },
      { to: paths.payrollDryRun, label: 'payroll.nav.dryRun', authority: 'PAYROLL:VIEW' },
      { to: paths.payrollTaxTables, label: 'payroll.nav.taxTables', authority: 'PAYROLL:VIEW' },
    ],
  },
  {
    key: 'office',
    label: 'layout.groups.office',
    icon: DesktopOutlined,
    items: [
      { to: paths.assets, label: 'asset.nav.list', authority: 'ASSETS:VIEW' },
      { to: paths.advances, label: 'advance.nav.list', authority: 'ADVANCES:VIEW' },
      { to: paths.calendar, label: 'calendar.nav.title', authority: 'CALENDAR:VIEW' },
      { to: paths.documentLibrary, label: 'document.nav.library' },
      {
        to: paths.incomingLetters,
        label: 'correspondence.nav.incoming',
        authority: 'CORRESPONDENCE:VIEW',
      },
      {
        to: paths.outgoingLetters,
        label: 'correspondence.nav.outgoing',
        authority: 'CORRESPONDENCE:VIEW',
      },
      {
        to: paths.correspondenceRegisters,
        label: 'correspondence.nav.registers',
        authority: 'CORRESPONDENCE:VIEW',
      },
      { to: paths.meetingRooms, label: 'meetingRoom.nav.title', authority: 'CALENDAR:VIEW' },
    ],
  },
  {
    key: 'organization',
    label: 'layout.groups.organization',
    icon: ApartmentOutlined,
    items: [
      { to: paths.directory, label: 'organization.nav.directory' },
      { to: paths.orgChart, label: 'organization.nav.orgChart' },
      { to: paths.units, label: 'organization.nav.tree', authority: 'ROLE_SYSTEM_ADMIN' },
      {
        to: paths.companies,
        label: 'organization.nav.companies',
        authority: 'ROLE_SYSTEM_ADMIN',
      },
    ],
  },
  {
    key: 'access',
    label: 'layout.groups.access',
    icon: SafetyOutlined,
    items: [
      { to: paths.roles, label: 'access.nav.roles', authority: 'USERS:VIEW' },
      { to: paths.accounts, label: 'access.nav.accounts', authority: 'USERS:VIEW' },
    ],
  },
  {
    key: 'reports',
    label: 'layout.groups.reports',
    icon: BarChartOutlined,
    items: [
      { to: paths.headcountReport, label: 'reporting.nav.headcount', authority: 'REPORTS:VIEW' },
    ],
  },
  {
    key: 'system',
    label: 'layout.groups.system',
    icon: SettingOutlined,
    items: [
      { to: paths.auditLogs, label: 'reporting.nav.auditLogs', authority: 'AUDIT_LOGS:VIEW' },
      {
        to: paths.systemStatus,
        label: 'layout.items.systemStatus',
        authority: 'ROLE_SYSTEM_ADMIN',
      },
    ],
  },
];

/**
 * The menu entries the caller may see in the working company (TASK-057 AC7); a group without a visible link is
 * dropped (AC6).
 */
export function visibleMenu(
  me: CurrentAccount | null | undefined,
  companyId: string | undefined,
): MenuEntry[] {
  const allowed = (link: MenuLink): boolean => {
    if (link.canShow) return link.canShow(me, companyId);
    return link.authority === undefined || can(me, companyId, link.authority);
  };
  return MENU.flatMap((entry): MenuEntry[] => {
    if (!('items' in entry)) {
      return allowed(entry) ? [entry] : [];
    }
    const items = entry.items.filter(allowed);
    return items.length > 0 ? [{ ...entry, items }] : [];
  });
}

/** The link the current path belongs to: the longest one that is the path or a parent of it. */
export function selectedLink(entries: readonly MenuEntry[], pathname: string): string | undefined {
  const links = entries.flatMap((entry) => ('items' in entry ? entry.items : [entry]));
  return links
    .map((link) => link.to)
    .filter((to) => pathname === to || (to !== '/' && pathname.startsWith(`${to}/`)))
    .sort((a, b) => b.length - a.length)[0];
}

/** The menu group holding a link (`undefined`: a top-level link such as Home, or no link). */
export function groupOf(
  entries: readonly MenuEntry[],
  link: string | undefined,
): string | undefined {
  return entries.find((entry) => 'items' in entry && entry.items.some((item) => item.to === link))
    ?.key;
}
