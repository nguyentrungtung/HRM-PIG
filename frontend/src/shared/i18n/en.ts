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
  system: {
    status: {
      ok: 'System is up',
      error: 'Cannot reach the server',
      retry: 'Retry',
    },
  },
};
