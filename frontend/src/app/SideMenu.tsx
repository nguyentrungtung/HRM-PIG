import { Menu, type MenuProps } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router';
import { useMe } from '../features/identity';
import { selectedLink, visibleMenu } from './navigation';

interface SideMenuProps {
  /** Called when a link is chosen (closes the mobile drawer). */
  onNavigate: () => void;
}

/** Main menu by the caller's permissions, grouped by module (TASK-051 AC1, AC6). */
export function SideMenu({ onNavigate }: SideMenuProps): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const { pathname } = useLocation();
  const entries = visibleMenu(me.data);
  const selected = selectedLink(entries, pathname);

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

  return (
    <nav aria-label={t('layout.menu')}>
      <Menu
        mode="inline"
        items={items}
        selectedKeys={selected === undefined ? [] : [selected]}
        defaultOpenKeys={entries.filter((entry) => 'items' in entry).map((entry) => entry.key)}
        className="border-e-0"
      />
    </nav>
  );
}
