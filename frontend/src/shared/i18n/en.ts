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
  system: {
    status: {
      ok: 'System is up',
      error: 'Cannot reach the server',
      retry: 'Retry',
    },
  },
};
