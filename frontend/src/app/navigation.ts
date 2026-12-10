import {
  ApartmentOutlined,
  HomeOutlined,
  SafetyOutlined,
  SettingOutlined,
  TeamOutlined,
  UserOutlined,
} from '@ant-design/icons';
import type { ComponentType } from 'react';
import { can, type CurrentAccount } from '../features/identity';

export interface MenuLink {
  to: string;
  /** i18n key */
  label: string;
  /** Authority needed to see the link (none: everyone); the system administrator sees everything. */
  authority?: string;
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
  { key: 'home', to: '/', label: 'layout.home', icon: HomeOutlined },
  {
    key: 'personal',
    label: 'layout.groups.personal',
    icon: UserOutlined,
    items: [{ to: '/ho-so-cua-toi', label: 'employee.nav.mine' }],
  },
  {
    key: 'employees',
    label: 'layout.groups.employees',
    icon: TeamOutlined,
    items: [{ to: '/nhan-su', label: 'layout.items.employeeList', authority: 'EMPLOYEES:VIEW' }],
  },
  {
    key: 'organization',
    label: 'layout.groups.organization',
    icon: ApartmentOutlined,
    items: [
      { to: '/to-chuc', label: 'organization.nav.tree', authority: 'ROLE_SYSTEM_ADMIN' },
      {
        to: '/to-chuc/cong-ty',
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
      { to: '/phan-quyen/vai-tro', label: 'access.nav.roles', authority: 'USERS:VIEW' },
      { to: '/phan-quyen/tai-khoan', label: 'access.nav.accounts', authority: 'USERS:VIEW' },
    ],
  },
  {
    key: 'system',
    label: 'layout.groups.system',
    icon: SettingOutlined,
    items: [
      { to: '/he-thong', label: 'layout.items.systemStatus', authority: 'ROLE_SYSTEM_ADMIN' },
    ],
  },
];

function allowed(me: CurrentAccount | null | undefined, link: MenuLink): boolean {
  return link.authority === undefined || can(me, link.authority);
}

/** The menu entries the caller may see; a group without a visible link is dropped (AC6). */
export function visibleMenu(me: CurrentAccount | null | undefined): MenuEntry[] {
  return MENU.flatMap((entry): MenuEntry[] => {
    if (!('items' in entry)) {
      return allowed(me, entry) ? [entry] : [];
    }
    const items = entry.items.filter((item) => allowed(me, item));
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
