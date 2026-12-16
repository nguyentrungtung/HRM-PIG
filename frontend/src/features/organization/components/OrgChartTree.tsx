import {
  ApartmentOutlined,
  BankOutlined,
  DownOutlined,
  RightOutlined,
  TeamOutlined,
  UserOutlined,
} from '@ant-design/icons';
import { Button, Tag } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { CompanyOrgTree, OrgChartTreeNode, OrgChartUnit } from '../api/useOrgChart';

interface OrgChartTreeProps {
  trees: readonly CompanyOrgTree[];
  expandedIds: ReadonlySet<string>;
  highlightedIds: ReadonlySet<string>;
  onToggleExpand: (unitId: string) => void;
  onSelectUnit: (unit: OrgChartUnit) => void;
}

/**
 * Group-wide visual org chart (US-29): company root nodes + expandable unit tree.
 * Renders as a horizontal connector tree on `>= 640px` (`sm:`) and switches to a vertical indented
 * tree on `< 640px` (NFR-05 >= 360px) using a single accessible DOM tree.
 */
export function OrgChartTree({
  trees,
  expandedIds,
  highlightedIds,
  onToggleExpand,
  onSelectUnit,
}: OrgChartTreeProps): ReactElement {
  const { t } = useTranslation();

  return (
    <div className="flex flex-col gap-6">
      {trees.map(({ company, roots }) => (
        <section
          key={company.id}
          aria-label={company.name}
          className="rounded-md border border-border bg-surface p-4 sm:overflow-x-auto"
        >
          <div className="flex flex-col items-start sm:items-center">
            <div className="inline-flex items-center gap-3 rounded-md border border-primary bg-bg px-4 py-2.5">
              <BankOutlined aria-hidden="true" className="text-lg text-link" />
              <div>
                <div className="font-semibold text-text">{company.name}</div>
                <div className="text-xs text-text-muted">
                  {t('organization.orgChart.employeeCount', { count: company.employeeCount })}
                </div>
              </div>
            </div>

            {roots.length > 0 && (
              <div className="mt-3 w-full sm:mt-0 sm:w-auto">
                <div aria-hidden="true" className="hidden h-5 w-px bg-border sm:mx-auto sm:block" />
                <ul className="flex flex-col gap-3 border-l border-border pl-4 sm:flex-row sm:items-start sm:justify-center sm:gap-5 sm:border-l-0 sm:border-t sm:border-border sm:pl-0 sm:pt-4">
                  {roots.map((node) => (
                    <UnitBranch
                      key={node.unit.id}
                      node={node}
                      expandedIds={expandedIds}
                      highlightedIds={highlightedIds}
                      onToggleExpand={onToggleExpand}
                      onSelectUnit={onSelectUnit}
                    />
                  ))}
                </ul>
              </div>
            )}
          </div>
        </section>
      ))}
    </div>
  );
}

interface UnitBranchProps {
  node: OrgChartTreeNode;
  expandedIds: ReadonlySet<string>;
  highlightedIds: ReadonlySet<string>;
  onToggleExpand: (unitId: string) => void;
  onSelectUnit: (unit: OrgChartUnit) => void;
}

function UnitBranch({
  node,
  expandedIds,
  highlightedIds,
  onToggleExpand,
  onSelectUnit,
}: UnitBranchProps): ReactElement {
  const { unit, children } = node;
  const hasChildren = children.length > 0;
  const expanded = expandedIds.has(unit.id);

  return (
    <li className="flex flex-col items-stretch sm:items-center">
      <UnitNodeCard
        unit={unit}
        hasChildren={hasChildren}
        expanded={expanded}
        highlighted={highlightedIds.has(unit.id)}
        onToggleExpand={onToggleExpand}
        onSelectUnit={onSelectUnit}
      />

      {hasChildren && expanded && (
        <div className="mt-2.5 sm:mt-0">
          <div aria-hidden="true" className="hidden h-4 w-px bg-border sm:mx-auto sm:block" />
          <ul className="flex flex-col gap-3 border-l border-border pl-4 sm:flex-row sm:items-start sm:justify-center sm:gap-4 sm:border-l-0 sm:border-t sm:border-border sm:pl-0 sm:pt-4">
            {children.map((child) => (
              <UnitBranch
                key={child.unit.id}
                node={child}
                expandedIds={expandedIds}
                highlightedIds={highlightedIds}
                onToggleExpand={onToggleExpand}
                onSelectUnit={onSelectUnit}
              />
            ))}
          </ul>
        </div>
      )}
    </li>
  );
}

function UnitNodeCard({
  unit,
  hasChildren,
  expanded,
  highlighted,
  onToggleExpand,
  onSelectUnit,
}: {
  unit: OrgChartUnit;
  hasChildren: boolean;
  expanded: boolean;
  highlighted: boolean;
  onToggleExpand: (unitId: string) => void;
  onSelectUnit: (unit: OrgChartUnit) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div
      className={`flex w-full items-stretch gap-1 rounded-md border p-2.5 transition-colors motion-reduce:transition-none sm:w-56 ${
        highlighted
          ? 'border-primary bg-bg ring-2 ring-primary'
          : 'border-border bg-surface hover:border-primary'
      }`}
    >
      <button
        type="button"
        data-highlighted={highlighted ? 'true' : undefined}
        onClick={() => {
          onSelectUnit(unit);
        }}
        className="flex min-w-0 flex-1 cursor-pointer flex-col gap-1.5 text-left focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
      >
        <div className="flex items-start justify-between gap-2">
          <span className="font-semibold text-text">{unit.name}</span>
          <Tag className="m-0 shrink-0 text-xs">{t(`organization.unitType.${unit.type}`)}</Tag>
        </div>
        <UnitNodeMeta unit={unit} hasChildren={hasChildren} />
      </button>

      {hasChildren && (
        <UnitExpandButton
          unitName={unit.name}
          expanded={expanded}
          onToggle={() => {
            onToggleExpand(unit.id);
          }}
        />
      )}
    </div>
  );
}

function UnitNodeMeta({
  unit,
  hasChildren,
}: {
  unit: OrgChartUnit;
  hasChildren: boolean;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <div className="flex items-center gap-1.5 text-xs text-text-muted">
        <UserOutlined aria-hidden="true" className="shrink-0" />
        <span className="truncate">
          {unit.headName ?? t('organization.orgChart.headUnassigned')}
        </span>
      </div>
      <div className="flex flex-wrap items-center gap-1.5 text-xs text-link">
        <TeamOutlined aria-hidden="true" className="shrink-0" />
        <span>{t('organization.orgChart.employeeCount', { count: unit.totalEmployeeCount })}</span>
        {hasChildren && (
          <span className="text-text-muted">
            ({t('organization.orgChart.directCount', { count: unit.directEmployeeCount })})
          </span>
        )}
      </div>
    </>
  );
}

function UnitExpandButton({
  unitName,
  expanded,
  onToggle,
}: {
  unitName: string;
  expanded: boolean;
  onToggle: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Button
      type="text"
      size="small"
      icon={expanded ? <DownOutlined /> : <RightOutlined />}
      aria-expanded={expanded}
      aria-label={
        expanded
          ? t('organization.orgChart.collapseUnit', { name: unitName })
          : t('organization.orgChart.expandUnit', { name: unitName })
      }
      onClick={onToggle}
      className="shrink-0 self-start"
    />
  );
}

/** Decorative header icon exported for consistent page headings. */
export const OrgChartIcon = ApartmentOutlined;
