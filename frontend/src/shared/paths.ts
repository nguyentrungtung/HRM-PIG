/**
 * Every page URL of the app, in one place (frontend.md "URLs", TASK-056): English, lowercase kebab-case, named after the
 * REST resource the page shows — the same words as the API (`docs/api/openapi.yaml`). Labels stay Vietnamese through
 * i18n; a URL is never translated. Links, `navigate()` and the router use these instead of string literals.
 */
export const paths = {
  home: '/',
  login: '/login',
  activate: '/activate',
  /** The caller's own profile (like `/auth/me`, `/employees/me`). */
  me: '/me',
  /** Change my password and manage my sessions (`/auth/password`, `/auth/sessions`, TASK-023). */
  accountSecurity: '/me/sessions',
  employees: '/employees',
  newEmployee: '/employees/new',
  /** Import of employee records from Excel (POST /employees/imports). */
  employeeImports: '/employees/imports',
  /** Custom fields of employee records (GET /employees/custom-fields). */
  employeeCustomFields: '/employees/custom-fields',
  /** Data Admin lookup of a pseudonymized employee (POST /employees/reidentify). */
  reidentify: '/employees/reidentify',
  employee: (id: string): string => `/employees/${encodeURIComponent(id)}`,
  units: '/units',
  companies: '/companies',
  directory: '/directory',
  directoryForUnit: (unitId: string, companyId?: string): string => {
    const query = new URLSearchParams({ unitId });
    if (companyId) query.set('companyId', companyId);
    return `/directory?${query.toString()}`;
  },
  orgChart: '/org-chart',
  roles: '/roles',
  accounts: '/accounts',
  requestTypes: '/request-types',
  requestType: (id: string): string => `/request-types/${encodeURIComponent(id)}`,
  requests: '/requests',
  newRequest: '/requests/new',
  request: (id: string): string => `/requests/${encodeURIComponent(id)}`,
  approvals: '/requests/pending-approval',
  delegations: '/delegations',
  notifications: '/notifications',
  announcements: '/announcements',
  announcement: (id: string): string => `/announcements/${encodeURIComponent(id)}`,
  myAttendance: '/my-attendance',
  shifts: '/shifts',
  attendanceImports: '/attendance-imports',
  leaveBalances: '/leave-balances',
  /** The monthly timesheet of the working company (GET /companies/{id}/timesheets/{month}). */
  timesheets: '/timesheets',
  /** The caller's own timesheet (GET /attendance/my-timesheets/{month}). */
  myTimesheets: '/my-timesheets',
  documentLibrary: '/library-documents',
  expiringDocuments: '/documents/expiring',
  expiringContracts: '/contracts/expiring',
  assets: '/assets',
  asset: (id: string): string => `/assets/${encodeURIComponent(id)}`,
  /** The label sheet for the chosen assets (`ids` comma-separated). */
  assetLabels: (ids: readonly string[]): string =>
    `/assets/labels?ids=${ids.map(encodeURIComponent).join(',')}`,
  myAssets: '/my-assets',
  advances: '/advances',
  advance: (id: string): string => `/advances/${encodeURIComponent(id)}`,
  calendar: '/calendar',
  correspondenceRegisters: '/correspondence/registers',
  incomingLetters: '/correspondence/incoming',
  incomingLetter: (id: string): string => `/correspondence/incoming/${encodeURIComponent(id)}`,
  outgoingLetters: '/correspondence/outgoing',
  outgoingLetter: (id: string): string => `/correspondence/outgoing/${encodeURIComponent(id)}`,
  meetingRooms: '/meeting-rooms',
  onboardingTemplates: '/onboarding-templates',
  checklists: '/checklists',
  checklist: (id: string): string => `/checklists/${encodeURIComponent(id)}`,
  auditLogs: '/audit-logs',
  dashboard: '/reports/dashboard',
  headcountReport: '/reports/headcount',
  payrollFormulas: '/payroll-formula-sets',
  payrollDryRun: '/payroll-formula-sets/dry-run',
  payrollTaxTables: '/payroll-tax-tables',
  payrollRuns: '/payroll-runs',
  payrollRun: (id: string): string => `/payroll-runs/${encodeURIComponent(id)}`,
  myPayslips: '/my-payslips',
  systemStatus: '/system-status',
} as const;
