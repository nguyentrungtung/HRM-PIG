import type { ComponentType } from 'react';
import type { RouteObject } from 'react-router';
import { AccountMenu, ActivatePage, LoginPage, RequireAuth } from '../features/identity/shell';
import { NotificationBell } from '../features/notification/shell';
import { CompanySwitcher } from '../features/workspace';
import { AppLayout } from '../shared/ui/AppLayout';
import { ColorModeButton } from './ColorModeButton';
import { NotFoundPage } from '../shared/ui/NotFoundPage';
import { RouteError } from '../shared/ui/RouteError';
import { HomePage } from './HomePage';
import { paths } from '../shared/paths';
import { SideMenu } from './SideMenu';

type Lazy = () => Promise<{ Component: ComponentType }>;

/**
 * Feature routes, lazy-loaded per feature (frontend.md §1). `handle.crumb` is the i18n key of the route's
 * breadcrumb label (TASK-051); a new page also gets a link in navigation.ts.
 */
const page = {
  systemStatus: (async () => ({
    Component: (await import('../features/system')).SystemStatusPage,
  })) satisfies Lazy,
  orgTree: (async () => ({
    Component: (await import('../features/organization')).OrgTreePage,
  })) satisfies Lazy,
  directory: (async () => ({
    Component: (await import('../features/organization')).DirectoryPage,
  })) satisfies Lazy,
  orgChart: (async () => ({
    Component: (await import('../features/organization')).OrgChartPage,
  })) satisfies Lazy,
  companies: (async () => ({
    Component: (await import('../features/organization')).CompaniesPage,
  })) satisfies Lazy,
  roles: (async () => ({
    Component: (await import('../features/access')).RolesPage,
  })) satisfies Lazy,
  accounts: (async () => ({
    Component: (await import('../features/access')).AccountsPage,
  })) satisfies Lazy,
  employees: (async () => ({
    Component: (await import('../features/employee')).EmployeesPage,
  })) satisfies Lazy,
  newEmployee: (async () => ({
    Component: (await import('../features/employee')).NewEmployeePage,
  })) satisfies Lazy,
  employee: (async () => ({
    Component: (await import('../features/employee')).EmployeePage,
  })) satisfies Lazy,
  employeeImports: (async () => ({
    Component: (await import('../features/employee')).EmployeeImportPage,
  })) satisfies Lazy,
  employeeCustomFields: (async () => ({
    Component: (await import('../features/employee')).CustomFieldsPage,
  })) satisfies Lazy,
  expiringContracts: (async () => ({
    Component: (await import('../features/employee')).ExpiringContractsPage,
  })) satisfies Lazy,
  reidentify: (async () => ({
    Component: (await import('../features/employee')).ReidentifyPage,
  })) satisfies Lazy,
  requestTypes: (async () => ({
    Component: (await import('../features/workflow')).RequestTypesPage,
  })) satisfies Lazy,
  requestType: (async () => ({
    Component: (await import('../features/workflow')).RequestTypePage,
  })) satisfies Lazy,
  requests: (async () => ({
    Component: (await import('../features/workflow')).MyRequestsPage,
  })) satisfies Lazy,
  newRequest: (async () => ({
    Component: (await import('../features/workflow')).NewRequestPage,
  })) satisfies Lazy,
  request: (async () => ({
    Component: (await import('../features/workflow')).RequestDetailPage,
  })) satisfies Lazy,
  approvals: (async () => ({
    Component: (await import('../features/workflow')).PendingApprovalsPage,
  })) satisfies Lazy,
  delegations: (async () => ({
    Component: (await import('../features/workflow')).DelegationsPage,
  })) satisfies Lazy,
  notifications: (async () => ({
    Component: (await import('../features/notification')).NotificationsPage,
  })) satisfies Lazy,
  announcements: (async () => ({
    Component: (await import('../features/notification')).AnnouncementsPage,
  })) satisfies Lazy,
  announcement: (async () => ({
    Component: (await import('../features/notification')).AnnouncementDetailPage,
  })) satisfies Lazy,
  shifts: (async () => ({
    Component: (await import('../features/attendance')).ShiftsPage,
  })) satisfies Lazy,
  myAttendance: (async () => ({
    Component: (await import('../features/attendance')).MyAttendancePage,
  })) satisfies Lazy,
  attendanceImports: (async () => ({
    Component: (await import('../features/attendance')).AttendanceImportsPage,
  })) satisfies Lazy,
  leaveBalances: (async () => ({
    Component: (await import('../features/leave')).LeaveBalancesPage,
  })) satisfies Lazy,
  timesheets: (async () => ({
    Component: (await import('../features/attendance')).TimesheetPage,
  })) satisfies Lazy,
  myTimesheets: (async () => ({
    Component: (await import('../features/attendance')).MyTimesheetPage,
  })) satisfies Lazy,
  expiringDocuments: (async () => ({
    Component: (await import('../features/document')).ExpiringDocumentsPage,
  })) satisfies Lazy,
  assets: (async () => ({
    Component: (await import('../features/asset')).AssetListPage,
  })) satisfies Lazy,
  asset: (async () => ({
    Component: (await import('../features/asset')).AssetDetailPage,
  })) satisfies Lazy,
  assetLabels: (async () => ({
    Component: (await import('../features/asset')).AssetLabelsPage,
  })) satisfies Lazy,
  myAssets: (async () => ({
    Component: (await import('../features/asset')).MyAssetsPage,
  })) satisfies Lazy,
  advances: (async () => ({
    Component: (await import('../features/advance')).AdvanceListPage,
  })) satisfies Lazy,
  advance: (async () => ({
    Component: (await import('../features/advance')).AdvanceDetailPage,
  })) satisfies Lazy,
  calendar: (async () => ({
    Component: (await import('../features/calendar')).CalendarPage,
  })) satisfies Lazy,
  correspondenceRegisters: (async () => ({
    Component: (await import('../features/correspondence')).CorrespondenceRegistersPage,
  })) satisfies Lazy,
  incomingLetters: (async () => ({
    Component: (await import('../features/correspondence')).IncomingLettersPage,
  })) satisfies Lazy,
  incomingLetter: (async () => ({
    Component: (await import('../features/correspondence')).IncomingLetterDetailPage,
  })) satisfies Lazy,
  outgoingLetters: (async () => ({
    Component: (await import('../features/correspondence')).OutgoingLettersPage,
  })) satisfies Lazy,
  outgoingLetter: (async () => ({
    Component: (await import('../features/correspondence')).OutgoingLetterDetailPage,
  })) satisfies Lazy,
  meetingRooms: (async () => ({
    Component: (await import('../features/calendar')).MeetingRoomsPage,
  })) satisfies Lazy,
  onboardingTemplates: (async () => ({
    Component: (await import('../features/onboarding')).ChecklistTemplatesPage,
  })) satisfies Lazy,
  checklists: (async () => ({
    Component: (await import('../features/onboarding')).ChecklistsPage,
  })) satisfies Lazy,
  checklist: (async () => ({
    Component: (await import('../features/onboarding')).ChecklistDetailPage,
  })) satisfies Lazy,
  documentLibrary: (async () => ({
    Component: (await import('../features/document')).DocumentLibraryPage,
  })) satisfies Lazy,
  accountSecurity: (async () => ({
    Component: (await import('../features/identity/pages/SecurityPage')).SecurityPage,
  })) satisfies Lazy,
  myProfile: (async () => ({
    Component: (await import('../features/employee')).MyProfilePage,
  })) satisfies Lazy,
  auditLogs: (async () => ({
    Component: (await import('../features/reporting')).AuditLogsPage,
  })) satisfies Lazy,
  dashboard: (async () => ({
    Component: (await import('../features/reporting')).HrDashboardPage,
  })) satisfies Lazy,
  headcountReport: (async () => ({
    Component: (await import('../features/reporting')).HeadcountReportPage,
  })) satisfies Lazy,
  payrollFormulas: (async () => ({
    Component: (await import('../features/payroll')).FormulaSetsPage,
  })) satisfies Lazy,
  payrollDryRun: (async () => ({
    Component: (await import('../features/payroll')).FormulaDryRunPage,
  })) satisfies Lazy,
  payrollTaxTables: (async () => ({
    Component: (await import('../features/payroll')).TaxTablesPage,
  })) satisfies Lazy,
  payrollRuns: (async () => ({
    Component: (await import('../features/payroll')).PayrollRunsPage,
  })) satisfies Lazy,
  payrollRunDetail: (async () => ({
    Component: (await import('../features/payroll')).PayrollRunDetailPage,
  })) satisfies Lazy,
  myPayslips: (async () => ({
    Component: (await import('../features/payroll')).MyPayslipsPage,
  })) satisfies Lazy,
};

export const routes: RouteObject[] = [
  { path: paths.login, element: <LoginPage />, errorElement: <RouteError /> },
  { path: paths.activate, element: <ActivatePage />, errorElement: <RouteError /> },
  {
    path: paths.home,
    element: (
      <RequireAuth>
        <AppLayout
          account={<AccountMenu />}
          actions={
            <>
              <NotificationBell />
              <CompanySwitcher />
              <ColorModeButton />
            </>
          }
          renderMenu={(onNavigate, collapsed) => (
            <SideMenu onNavigate={onNavigate} collapsed={collapsed} />
          )}
        />
      </RequireAuth>
    ),
    errorElement: <RouteError />,
    handle: { crumb: 'layout.home' },
    // page URLs are REST resources named like the API (paths.ts); the menu groups them, the URL does not
    children: [
      { index: true, element: <HomePage /> },
      { path: paths.me, lazy: page.myProfile, handle: { crumb: 'employee.nav.mine' } },
      {
        path: paths.accountSecurity,
        lazy: page.accountSecurity,
        handle: { crumb: 'identity.security.title' },
      },
      {
        path: paths.employees,
        handle: { crumb: 'employee.nav.list' },
        children: [
          { index: true, lazy: page.employees },
          { path: 'new', lazy: page.newEmployee, handle: { crumb: 'employee.list.add' } },
          {
            path: 'imports',
            lazy: page.employeeImports,
            handle: { crumb: 'employee.import.title' },
          },
          {
            path: 'custom-fields',
            lazy: page.employeeCustomFields,
            handle: { crumb: 'employee.custom.title' },
          },
          {
            path: 'reidentify',
            lazy: page.reidentify,
            handle: { crumb: 'employee.reidentify.nav' },
          },
          { path: ':id', lazy: page.employee, handle: { crumb: 'layout.crumbs.employee' } },
        ],
      },
      { path: paths.units, lazy: page.orgTree, handle: { crumb: 'organization.nav.tree' } },
      {
        path: paths.directory,
        lazy: page.directory,
        handle: { crumb: 'organization.nav.directory' },
      },
      {
        path: paths.orgChart,
        lazy: page.orgChart,
        handle: { crumb: 'organization.nav.orgChart' },
      },
      {
        path: paths.companies,
        lazy: page.companies,
        handle: { crumb: 'organization.nav.companies' },
      },
      { path: paths.roles, lazy: page.roles, handle: { crumb: 'access.nav.roles' } },
      { path: paths.accounts, lazy: page.accounts, handle: { crumb: 'access.nav.accounts' } },
      {
        path: paths.requestTypes,
        handle: { crumb: 'workflow.nav.types' },
        children: [
          { index: true, lazy: page.requestTypes },
          { path: ':id', lazy: page.requestType, handle: { crumb: 'layout.crumbs.requestType' } },
        ],
      },
      {
        path: paths.requests,
        handle: { crumb: 'workflow.nav.mine' },
        children: [
          { index: true, lazy: page.requests },
          { path: 'new', lazy: page.newRequest, handle: { crumb: 'workflow.requests.create' } },
          {
            path: 'pending-approval',
            lazy: page.approvals,
            handle: { crumb: 'workflow.nav.approvals' },
          },
          { path: ':id', lazy: page.request, handle: { crumb: 'layout.crumbs.request' } },
        ],
      },
      {
        path: paths.delegations,
        lazy: page.delegations,
        handle: { crumb: 'workflow.nav.delegations' },
      },
      {
        path: paths.notifications,
        lazy: page.notifications,
        handle: { crumb: 'notification.nav.all' },
      },
      {
        path: paths.announcements,
        handle: { crumb: 'notification.nav.announcements' },
        children: [
          { index: true, lazy: page.announcements },
          { path: ':id', lazy: page.announcement, handle: { crumb: 'layout.crumbs.announcement' } },
        ],
      },
      { path: paths.shifts, lazy: page.shifts, handle: { crumb: 'attendance.nav.shifts' } },
      {
        path: paths.myAttendance,
        lazy: page.myAttendance,
        handle: { crumb: 'attendance.nav.myAttendance' },
      },
      {
        path: paths.attendanceImports,
        lazy: page.attendanceImports,
        handle: { crumb: 'attendance.nav.imports' },
      },
      {
        path: paths.leaveBalances,
        lazy: page.leaveBalances,
        handle: { crumb: 'leave.nav.balances' },
      },
      {
        path: paths.timesheets,
        lazy: page.timesheets,
        handle: { crumb: 'attendance.nav.timesheets' },
      },
      {
        path: paths.myTimesheets,
        lazy: page.myTimesheets,
        handle: { crumb: 'attendance.nav.myTimesheets' },
      },
      {
        path: paths.documentLibrary,
        lazy: page.documentLibrary,
        handle: { crumb: 'document.nav.library' },
      },
      {
        path: paths.expiringContracts,
        lazy: page.expiringContracts,
        handle: { crumb: 'employee.contracts.expiringTitle' },
      },
      {
        path: paths.expiringDocuments,
        lazy: page.expiringDocuments,
        handle: { crumb: 'document.nav.expiring' },
      },
      {
        path: paths.assets,
        handle: { crumb: 'asset.nav.list' },
        children: [
          { index: true, lazy: page.assets },
          { path: 'labels', lazy: page.assetLabels, handle: { crumb: 'asset.labels.title' } },
          { path: ':id', lazy: page.asset, handle: { crumb: 'layout.crumbs.asset' } },
        ],
      },
      { path: paths.myAssets, lazy: page.myAssets, handle: { crumb: 'asset.nav.mine' } },
      {
        path: paths.advances,
        handle: { crumb: 'advance.nav.list' },
        children: [
          { index: true, lazy: page.advances },
          { path: ':id', lazy: page.advance, handle: { crumb: 'layout.crumbs.advance' } },
        ],
      },
      {
        path: paths.calendar,
        lazy: page.calendar,
        handle: { crumb: 'calendar.nav.title' },
      },
      {
        path: paths.correspondenceRegisters,
        lazy: page.correspondenceRegisters,
        handle: { crumb: 'correspondence.nav.registers' },
      },
      {
        path: paths.incomingLetters,
        handle: { crumb: 'correspondence.nav.incoming' },
        children: [
          { index: true, lazy: page.incomingLetters },
          {
            path: ':id',
            lazy: page.incomingLetter,
            handle: { crumb: 'layout.crumbs.incomingLetter' },
          },
        ],
      },
      {
        path: paths.outgoingLetters,
        handle: { crumb: 'correspondence.nav.outgoing' },
        children: [
          { index: true, lazy: page.outgoingLetters },
          {
            path: ':id',
            lazy: page.outgoingLetter,
            handle: { crumb: 'layout.crumbs.outgoingLetter' },
          },
        ],
      },
      {
        path: paths.meetingRooms,
        lazy: page.meetingRooms,
        handle: { crumb: 'meetingRoom.nav.title' },
      },
      {
        path: paths.onboardingTemplates,
        lazy: page.onboardingTemplates,
        handle: { crumb: 'onboarding.nav.templates' },
      },
      {
        path: paths.checklists,
        handle: { crumb: 'onboarding.nav.checklists' },
        children: [
          { index: true, lazy: page.checklists },
          { path: ':id', lazy: page.checklist, handle: { crumb: 'layout.crumbs.checklist' } },
        ],
      },
      {
        path: paths.auditLogs,
        lazy: page.auditLogs,
        handle: { crumb: 'reporting.nav.auditLogs' },
      },
      {
        path: paths.dashboard,
        lazy: page.dashboard,
        handle: { crumb: 'reporting.nav.dashboard' },
      },
      {
        path: paths.headcountReport,
        lazy: page.headcountReport,
        handle: { crumb: 'reporting.nav.headcount' },
      },
      {
        path: paths.payrollFormulas,
        handle: { crumb: 'payroll.nav.formulas' },
        children: [
          { index: true, lazy: page.payrollFormulas },
          {
            path: 'dry-run',
            lazy: page.payrollDryRun,
            handle: { crumb: 'payroll.nav.dryRun' },
          },
        ],
      },
      {
        path: paths.payrollTaxTables,
        lazy: page.payrollTaxTables,
        handle: { crumb: 'payroll.nav.taxTables' },
      },
      {
        path: paths.payrollRuns,
        handle: { crumb: 'payroll.nav.runs' },
        children: [
          { index: true, lazy: page.payrollRuns },
          {
            path: ':id',
            lazy: page.payrollRunDetail,
            handle: { crumb: 'payroll.nav.runDetail' },
          },
        ],
      },
      {
        path: paths.myPayslips,
        lazy: page.myPayslips,
        handle: { crumb: 'payroll.nav.myPayslips' },
      },
      {
        path: paths.systemStatus,
        lazy: page.systemStatus,
        handle: { crumb: 'layout.items.systemStatus' },
      },
      { path: '*', element: <NotFoundPage />, handle: { crumb: 'common.notFound.title' } },
    ],
  },
];
