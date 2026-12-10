import { Breadcrumb } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useMatches } from 'react-router';

/** i18n key of a route's breadcrumb label, declared as `handle: { crumb }` in the router. */
function crumbOf(handle: unknown): string | undefined {
  if (typeof handle === 'object' && handle !== null && 'crumb' in handle) {
    return typeof handle.crumb === 'string' ? handle.crumb : undefined;
  }
  return undefined;
}

/** Trail of the matched routes that declare a crumb; ancestors are links, the last is the current page (AC5). */
export function AppBreadcrumb(): ReactElement {
  const { t } = useTranslation();
  const crumbs = useMatches().flatMap((match) => {
    const key = crumbOf(match.handle);
    return key ? [{ id: match.id, label: t(key), to: match.pathname }] : [];
  });
  const items = crumbs.map((crumb, index) => ({
    key: crumb.id,
    title:
      index === crumbs.length - 1 ? (
        <span aria-current="page">{crumb.label}</span>
      ) : (
        <Link to={crumb.to}>{crumb.label}</Link>
      ),
  }));
  // Ant's Breadcrumb is itself the <nav> landmark; extra props land on it
  return <Breadcrumb aria-label={t('layout.breadcrumb')} items={items} />;
}
