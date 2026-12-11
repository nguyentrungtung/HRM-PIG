import { Menu, Skeleton, type MenuProps } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router';
import { useMe } from '../features/identity';
import { useWorkingCompany } from '../features/workspace';
import { groupOf, selectedLink, visibleMenu } from './navigation';

interface SideMenuProps {
  /** Called when a link is chosen (closes the mobile drawer). */
  onNavigate: () => void;
  /** Icons only: no group is open, sub-menus pop up on hover. */
  collapsed: boolean;
}

/**
 * Groups open in the expanded menu: only the group of the current page (TASK-056 AC5). The user may open or close
 * others; moving to a page of another group opens that group instead. Collapsed: none at first, or Ant would show
 * every open group as a pop-up over the page (AC6); a group still pops up while the user points at it.
 */
function useOpenGroups(
  group: string | undefined,
  collapsed: boolean,
): [string[], (groups: string[]) => void] {
  const start = (): string[] => (collapsed || group === undefined ? [] : [group]);
  const [openFor, setOpenFor] = useState({ group, collapsed });
  const [open, setOpen] = useState<string[]>(start);
  if (openFor.group !== group || openFor.collapsed !== collapsed) {
    setOpenFor({ group, collapsed });
    setOpen(start());
  }
  return [open, setOpen];
}

/** Main menu by the caller's permissions, grouped by module (TASK-051 AC1, AC6). */
export function SideMenu({ onNavigate, collapsed }: SideMenuProps): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const { pathname } = useLocation();
  const working = useWorkingCompany();
  const entries = visibleMenu(me.data, working.companyId);
  const selected = selectedLink(entries, pathname);
  const [openGroups, setOpenGroups] = useOpenGroups(groupOf(entries, selected), collapsed);

  const link = (to: string, label: string): ReactElement => (
    <Link to={to} onClick={onNavigate}>
      {t(label)}
    </Link>
  );
  const items: MenuProps['items'] = entries.map((entry) => {
    const Icon = entry.icon;
    if ('items' in entry) {
      return {
        key: entry.key,
        icon: <Icon />,
        label: t(entry.label),
        children: entry.items.map((item) => ({ key: item.to, label: link(item.to, item.label) })),
      };
    }
    return { key: entry.to, icon: <Icon />, label: link(entry.to, entry.label) };
  });

  if (working.isPending) {
    // the links follow the rights in the working company: none may flash in or out while it loads
    return <Skeleton active title={false} paragraph={{ rows: 5 }} className="p-4" />;
  }
  return (
    <nav aria-label={t('layout.menu')}>
      <Menu
        mode="inline"
        items={items}
        selectedKeys={selected === undefined ? [] : [selected]}
        openKeys={openGroups}
        onOpenChange={setOpenGroups}
        className="border-e-0"
      />
    </nav>
  );
}
