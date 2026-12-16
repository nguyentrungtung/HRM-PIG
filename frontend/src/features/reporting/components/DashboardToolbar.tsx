import { ReloadOutlined } from '@ant-design/icons';
import { Button, DatePicker, Tag, TreeSelect, Typography } from 'antd';
import type { Dayjs } from 'dayjs';
import { useMemo, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { buildTree, type Unit } from '../../organization';
import type { CurrentAccount } from '../../identity';
import type { HrDashboardResponse } from '../api/useReporting';

interface UnitOption {
  value: string;
  title: string;
  children?: UnitOption[];
}

interface DashboardToolbarProps {
  scope: HrDashboardResponse['scope'] | undefined;
  monthValue: Dayjs;
  companyId: string | undefined;
  unitId: string | undefined;
  units: readonly Unit[];
  me: CurrentAccount | null | undefined;
  showGroupToggle: boolean;
  wholeGroupMode: boolean;
  isFetching: boolean;
  onMonthChange: (next: Dayjs) => void;
  onUnitChange: (unitId: string | undefined) => void;
  onToggleWholeGroup: () => void;
  onRefresh: () => void;
}

function toTreeOptions(nodes: ReturnType<typeof buildTree>): UnitOption[] {
  return nodes.map((node) => ({
    value: node.key,
    title: node.title,
    children: node.children.length > 0 ? toTreeOptions(node.children) : undefined,
  }));
}

function filterAllowedUnits(
  units: readonly Unit[],
  me: CurrentAccount | null | undefined,
  companyId: string | undefined,
): Unit[] {
  if (!me || !companyId) return [];
  if (me.systemAdmin || me.scope.wholeGroup) return [...units];
  const reach = me.scope.companies[companyId];
  if (!reach || reach.wholeCompany) return [...units];
  const allowed = new Set(reach.unitIds);
  return units.filter((u) => allowed.has(u.id));
}

interface FilterControlsProps {
  monthValue: Dayjs;
  showUnitSelect: boolean;
  unitId: string | undefined;
  unitTreeData: UnitOption[];
  showGroupToggle: boolean;
  wholeGroupMode: boolean;
  isFetching: boolean;
  onMonthChange: (next: Dayjs) => void;
  onUnitChange: (unitId: string | undefined) => void;
  onToggleWholeGroup: () => void;
  onRefresh: () => void;
}

function DashboardFilterControls(props: FilterControlsProps): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="flex flex-wrap items-center gap-2">
      {props.showGroupToggle ? (
        <Button
          type={props.wholeGroupMode ? 'primary' : 'default'}
          aria-pressed={props.wholeGroupMode}
          onClick={props.onToggleWholeGroup}
        >
          {t('reporting.dashboard.wholeGroupToggle')}
        </Button>
      ) : null}
      <DatePicker
        picker="month"
        format="MM/YYYY"
        allowClear={false}
        aria-label={t('reporting.dashboard.month')}
        value={props.monthValue}
        onChange={(next) => {
          if (next) props.onMonthChange(next);
        }}
      />
      {props.showUnitSelect ? (
        <TreeSelect
          className="min-w-48"
          allowClear
          treeDefaultExpandAll
          aria-label={t('reporting.dashboard.unit')}
          placeholder={t('reporting.dashboard.allUnits')}
          value={props.unitId}
          treeData={props.unitTreeData}
          onChange={(val: string | undefined) => {
            props.onUnitChange(val ?? undefined);
          }}
        />
      ) : null}
      <Button icon={<ReloadOutlined />} loading={props.isFetching} onClick={props.onRefresh}>
        {t('reporting.dashboard.refresh')}
      </Button>
    </div>
  );
}

/** Header toolbar for HrDashboardPage: title, scope tag, whole-group toggle, month, unit and refresh. */
export function DashboardToolbar(props: DashboardToolbarProps): ReactElement {
  const { t } = useTranslation();
  const { scope, units, me, companyId, wholeGroupMode } = props;

  const unitTreeData = useMemo(
    () => toTreeOptions(buildTree(filterAllowedUnits(units, me, companyId))),
    [units, me, companyId],
  );

  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <div className="flex flex-wrap items-center gap-2">
        <Typography.Title level={3} className="!mb-0">
          {t('reporting.dashboard.title')}
        </Typography.Title>
        {scope ? <Tag color="blue">{t(`reporting.headcount.scopeLabel.${scope}`)}</Tag> : null}
      </div>
      <DashboardFilterControls
        monthValue={props.monthValue}
        showUnitSelect={!wholeGroupMode && Boolean(companyId)}
        unitId={props.unitId}
        unitTreeData={unitTreeData}
        showGroupToggle={props.showGroupToggle}
        wholeGroupMode={wholeGroupMode}
        isFetching={props.isFetching}
        onMonthChange={props.onMonthChange}
        onUnitChange={props.onUnitChange}
        onToggleWholeGroup={props.onToggleWholeGroup}
        onRefresh={props.onRefresh}
      />
    </div>
  );
}
