import type { Messages } from './vi';

/** English texts (ready, not default). */
export const en: Messages = {
  app: { name: 'HRM-PIG' },
  common: {
    notFound: {
      title: 'Page not found',
      description: 'The link does not exist or has changed.',
      backHome: 'Back to home',
    },
    error: {
      title: 'Something went wrong',
      description: 'Please reload the page or try again later.',
    },
  },
  home: { title: 'Home' },
  identity: {
    login: {
      title: 'Log in',
      email: 'Email',
      password: 'Password', // UI label, kit:allow-secret
      submit: 'Log in',
      forgot: 'Forgot password?',
      emailRequired: 'Please enter your email',
      emailInvalid: 'Invalid email',
      passwordRequired: 'Please enter your password',
      badCredentials: 'Incorrect email or password',
      locked:
        'Account locked for 15 minutes after too many failed attempts. Please try again later.',
      failed: 'Could not log in. Please try again later.',
    },
    logout: 'Log out',
  },
  organization: {
    nav: { tree: 'Organization', companies: 'Companies' },
    save: 'Save',
    cancel: 'Cancel',
    edit: 'Edit',
    delete: 'Delete',
    actions: 'Actions',
    retry: 'Retry',
    required: 'Please fill in this field',
    codeFormat: 'Up to 20 characters: letters, digits, "-" or "_"',
    days: {
      1: 'Monday',
      2: 'Tuesday',
      3: 'Wednesday',
      4: 'Thursday',
      5: 'Friday',
      6: 'Saturday',
      7: 'Sunday',
    },
    unitType: { BRANCH: 'Branch', DEPARTMENT: 'Department' },
    companies: {
      title: 'Companies of the group',
      add: 'Add company',
      edit: 'Edit company',
      code: 'Company code',
      name: 'Company name',
      prefix: 'Employee code prefix',
      prefixFormat: '1–10 upper-case letters or digits',
      daysOff: 'Weekly days off',
      reminder: 'Approval reminder (hours)',
    },
    tree: {
      title: 'Organization structure',
      company: 'Company',
      noCompany: 'No company yet. Add a company first.',
      empty: 'No unit yet.',
      addTop: 'Add top-level unit',
      addUnder: 'Add unit under "{{name}}"',
      name: 'Unit name',
      code: 'Unit code',
      type: 'Unit type',
      move: 'Move unit',
      moveTitle: 'Move "{{name}}" (with its sub-units) to',
      newParent: 'New parent unit',
      topLevel: '(Top level)',
      deleteConfirm: 'Delete unit "{{name}}"?',
    },
    errors: {
      companyCodeExists: 'Company code already exists',
      companyPrefixExists: 'Employee code prefix is used by another company',
      unitCodeExists: 'Unit code already exists',
      unitHasEmployees: 'Cannot delete: the unit still has {{count}} employees',
      unitHasChildren: 'Cannot delete: the unit still has sub-units',
      invalidParent:
        'Invalid parent unit: it was deleted, or it is this unit or one of its sub-units',
      forbidden: 'You may not manage the organization',
      failed: 'Could not save. Please try again.',
      conflict: 'Someone else changed this data. Please reload and edit again.',
      loadFailed: 'Could not load the data.',
    },
  },
  system: {
    status: {
      ok: 'System is up',
      error: 'Cannot reach the server',
      retry: 'Retry',
    },
  },
};
