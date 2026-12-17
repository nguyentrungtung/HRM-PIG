/** Lightweight shell entrypoint for auth & routing; keeps SecurityPage lazily split (TASK-089). */
export { can, useMe, type CurrentAccount } from './api/useAuth';
export { AccountMenu } from './components/AccountMenu';
export { RequireAuth } from './components/RequireAuth';
export { ActivatePage } from './pages/ActivatePage';
export { LoginPage } from './pages/LoginPage';
