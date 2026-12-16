import { MenuFoldOutlined, MenuOutlined, MenuUnfoldOutlined } from '@ant-design/icons';
import { Drawer, Layout } from 'antd';
import { useCallback, useState, type ReactElement, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Outlet, useLocation } from 'react-router';
import { AppBreadcrumb } from './AppBreadcrumb';
import { IconButton } from './IconButton';
import { NavigationProgress } from './NavigationProgress';
import { useSiderCollapsed } from './useSiderCollapsed';
import { useViewport } from './useViewport';

interface AppLayoutProps {
  /**
   * Main menu, built by the app layer from the features the user may use (shared/ stays feature-free).
   * `onNavigate` is called when an item is chosen, so the mobile drawer can close. `collapsed`: the sidebar shows
   * icons only, so sub-menus open as pop-ups on hover and never by themselves (TASK-056 AC6).
   */
  renderMenu: (onNavigate: () => void, collapsed: boolean) => ReactNode;
  /** Right side of the header (account menu). */
  account?: ReactNode;
  /** Header buttons left of the account menu, e.g. the dark-mode switch (TASK-053 AC12). */
  actions?: ReactNode;
}

function stay(): void {
  // the sidebar stays open after a choice
}

interface MenuButtonProps {
  mobile: boolean;
  collapsed: boolean;
  drawerOpen: boolean;
  onOpen: () => void;
  onToggle: () => void;
}

/** Mobile: opens the menu drawer; otherwise collapses / expands the sidebar (AC2, AC4, AC10). */
function MenuButton({
  mobile,
  collapsed,
  drawerOpen,
  onOpen,
  onToggle,
}: MenuButtonProps): ReactElement {
  const { t } = useTranslation();
  if (mobile) {
    return (
      <IconButton
        label={t('layout.openMenu')}
        icon={<MenuOutlined />}
        expanded={drawerOpen}
        onClick={onOpen}
      />
    );
  }
  return (
    <IconButton
      label={collapsed ? t('layout.expand') : t('layout.collapse')}
      icon={collapsed ? <MenuUnfoldOutlined /> : <MenuFoldOutlined />}
      expanded={!collapsed}
      onClick={onToggle}
    />
  );
}

interface HeaderProps {
  /** The button on the left: open the drawer (mobile) or collapse / expand the sidebar. */
  menuButton: ReactNode;
  account?: ReactNode;
  actions?: ReactNode;
}

function AppHeader({ menuButton, account, actions }: HeaderProps): ReactElement {
  const { t } = useTranslation();
  return (
    <Layout.Header className="sticky top-0 z-10 flex h-14 items-center justify-between gap-3 border-b border-border bg-surface px-4 leading-none">
      <div className="flex min-w-0 items-center gap-2">
        {menuButton}
        <span className="truncate text-base font-semibold text-link">{t('app.name')}</span>
      </div>
      <div className="flex items-center gap-2">
        {actions}
        {account}
      </div>
    </Layout.Header>
  );
}

function AppSider({
  collapsed,
  children,
}: {
  collapsed: boolean;
  children: ReactNode;
}): ReactElement {
  return (
    <Layout.Sider
      theme="light"
      collapsible
      collapsed={collapsed}
      trigger={null}
      width={240}
      collapsedWidth={64}
      className="sticky top-0 h-screen overflow-y-auto border-r border-border"
    >
      {children}
    </Layout.Sider>
  );
}

function AppContent(): ReactElement {
  return (
    <Layout.Content className="w-full min-w-0 p-4">
      <div className="mx-auto flex w-full max-w-7xl min-w-0 flex-col gap-3">
        <AppBreadcrumb />
        <div className="min-w-0">
          <Outlet />
        </div>
      </div>
    </Layout.Content>
  );
}

function AppFooter(): ReactElement {
  const { t } = useTranslation();
  return (
    <Layout.Footer className="border-t border-border bg-surface px-4 py-3 text-center text-sm text-text-muted">
      {t('layout.footer', {
        year: new Date().getFullYear(),
        version: import.meta.env.VITE_APP_VERSION,
      })}
    </Layout.Footer>
  );
}

/**
 * Page frame (TASK-051): sidebar menu, header, breadcrumb, the page, footer. Desktop ≥ 1024 px: sidebar open;
 * tablet: collapsed; mobile < 640 px: the menu opens in a drawer (ui-design-system.md §3).
 */
export function AppLayout({ renderMenu, account, actions }: AppLayoutProps): ReactElement {
  const { t } = useTranslation();
  const viewport = useViewport();
  const [collapsed, setCollapsed] = useSiderCollapsed(viewport);
  const { pathname } = useLocation();
  // the drawer belongs to the page it was opened on: Back / a new route or leaving the mobile size closes it
  const [drawerOpenedAt, setDrawerOpenedAt] = useState<string | null>(null);
  const mobile = viewport === 'mobile';
  if (!mobile && drawerOpenedAt !== null) {
    setDrawerOpenedAt(null);
  }
  const drawerOpen = mobile && drawerOpenedAt === pathname;
  const closeDrawer = useCallback(() => {
    setDrawerOpenedAt(null);
  }, []);
  const menuButton = (
    <MenuButton
      mobile={mobile}
      collapsed={collapsed}
      drawerOpen={drawerOpen}
      onOpen={() => {
        setDrawerOpenedAt(pathname);
      }}
      onToggle={() => {
        setCollapsed(!collapsed);
      }}
    />
  );

  return (
    <Layout className="min-h-screen bg-bg font-sans text-text">
      <NavigationProgress />
      {!mobile && <AppSider collapsed={collapsed}>{renderMenu(stay, collapsed)}</AppSider>}
      <Layout className="min-w-0 bg-bg">
        <AppHeader menuButton={menuButton} account={account} actions={actions} />
        <AppContent />
        <AppFooter />
      </Layout>
      {mobile && (
        <Drawer
          placement="left"
          open={drawerOpen}
          onClose={closeDrawer}
          title={t('app.name')}
          size={280}
          destroyOnHidden
        >
          {renderMenu(closeDrawer, false)}
        </Drawer>
      )}
    </Layout>
  );
}
