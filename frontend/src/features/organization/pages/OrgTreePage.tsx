import { Empty, Select, Tree } from 'antd';
import { useMemo, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { isConflict } from '../api/errors';
import { buildTree, type UnitNode } from '../api/unitTree';
import {
  useChangeUnit,
  useCompanies,
  useUnits,
  type Unit,
  type UnitChange,
} from '../api/useOrganization';
import { ErrorAlert } from '../components/ErrorAlert';
import { QueryError } from '../components/QueryError';
import { MoveDialog } from '../components/MoveDialog';
import { UnitActions, type UnitDialogKind } from '../components/UnitActions';
import { UnitDialog } from '../components/UnitDialog';

/** Unit tree of one company (US-01 AC4–AC7): add, edit, move, delete. */
export function OrgTreePage(): ReactElement {
  const { t } = useTranslation();
  const companies = useCompanies();
  const [chosenCompany, setChosenCompany] = useState<string>();
  const companyId = chosenCompany ?? companies.data?.[0]?.id;
  return (
    <section>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-semibold">{t('organization.tree.title')}</h1>
        <Select
          className="min-w-64"
          aria-label={t('organization.tree.company')}
          loading={companies.isLoading}
          value={companyId}
          onChange={setChosenCompany}
          options={(companies.data ?? []).map((c) => ({ value: c.id, label: c.name }))}
        />
      </div>
      {companies.isError && <QueryError onRetry={() => void companies.refetch()} />}
      {companyId && <CompanyTree key={companyId} companyId={companyId} />}
      {!companyId && companies.isSuccess && (
        <Empty description={t('organization.tree.noCompany')} />
      )}
    </section>
  );
}

function CompanyTree({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const units = useUnits(companyId);
  const change = useChangeUnit(companyId);
  const [selectedId, setSelectedId] = useState<string>();
  const [dialog, setDialog] = useState<OpenDialog | null>(null);
  const list = useMemo(() => units.data ?? [], [units.data]);
  const tree = useMemo(() => buildTree(list), [list]);
  const selected = list.find((u) => u.id === selectedId);
  const addTitle = selected
    ? t('organization.tree.addUnder', { name: selected.name })
    : t('organization.tree.addTop');

  const run = (unitChange: UnitChange): void => {
    change.mutate(unitChange, {
      onSettled: (_data, error) => {
        if (dialogDone(error)) setDialog(null);
      },
    });
  };

  return (
    <div className="grid gap-4 md:grid-cols-[2fr_1fr]">
      <div className="rounded border border-border bg-surface p-3">
        {dialog === null && <ErrorAlert error={change.error} />}
        {units.isError ? (
          <QueryError onRetry={() => void units.refetch()} />
        ) : (
          <UnitTree
            tree={tree}
            loading={units.isLoading}
            selectedId={selectedId}
            onSelect={setSelectedId}
          />
        )}
      </div>
      <UnitActions
        selected={selected}
        addTitle={addTitle}
        onOpen={(kind) => {
          change.reset();
          // the target is fixed when the dialog opens: a refresh meanwhile must not change it (TASK-049 AC7)
          setDialog({ kind, target: selected, title: addTitle });
        }}
        onDelete={(unit) => {
          run({ kind: 'delete', id: unit.id });
        }}
      />
      {dialog && (
        <TreeDialog
          dialog={dialog}
          units={list}
          change={change}
          run={run}
          onClose={() => {
            setDialog(null);
          }}
        />
      )}
    </div>
  );
}

/** Saved, or the form was stale (it can never be saved): close it, the page shows the conflict. */
function dialogDone(error: Error | null): boolean {
  return !error || isConflict(error);
}

/** A dialog and the unit it acts on (the parent for "add"), captured when it opened. */
interface OpenDialog {
  kind: UnitDialogKind;
  target?: Unit;
  title: string;
}

interface UnitTreeProps {
  tree: UnitNode[];
  loading: boolean;
  selectedId?: string;
  onSelect: (id: string | undefined) => void;
}

function allKeys(nodes: UnitNode[]): string[] {
  return nodes.flatMap((node) => [node.unit.id, ...allKeys(node.children)]);
}

/** Every unit starts expanded, new ones included; only units the user closed stay closed. */
function UnitTree({ tree, loading, selectedId, onSelect }: UnitTreeProps): ReactElement | null {
  const { t } = useTranslation();
  const [collapsed, setCollapsed] = useState<ReadonlySet<string>>(new Set());
  const keys = useMemo(() => allKeys(tree), [tree]);
  if (tree.length === 0) {
    return loading ? null : <Empty description={t('organization.tree.empty')} />;
  }
  return (
    <Tree<UnitNode>
      treeData={tree}
      expandedKeys={keys.filter((key) => !collapsed.has(key))}
      onExpand={(expanded) => {
        const open = new Set(expanded.map(String));
        setCollapsed(new Set(keys.filter((key) => !open.has(key))));
      }}
      selectedKeys={selectedId ? [selectedId] : []}
      onSelect={(selected) => {
        onSelect(selected.length > 0 ? String(selected[0]) : undefined);
      }}
    />
  );
}

interface TreeDialogProps {
  dialog: OpenDialog;
  units: readonly Unit[];
  change: ReturnType<typeof useChangeUnit>;
  run: (change: UnitChange) => void;
  onClose: () => void;
}

function TreeDialog({ dialog, units, change, run, onClose }: TreeDialogProps) {
  const { t } = useTranslation();
  const common = { pending: change.isPending, error: change.error, onCancel: onClose };
  const selected = dialog.target;
  if (dialog.kind === 'add') {
    return (
      <UnitDialog
        {...common}
        title={dialog.title}
        onSubmit={(body) => {
          run({ kind: 'create', body: { ...body, parentId: selected?.id ?? null } });
        }}
      />
    );
  }
  if (!selected) {
    return null;
  }
  return dialog.kind === 'edit' ? (
    <UnitDialog
      {...common}
      title={t('organization.edit')}
      initial={selected}
      onSubmit={(body) => {
        run({ kind: 'update', id: selected.id, body });
      }}
    />
  ) : (
    <MoveDialog
      {...common}
      unit={selected}
      units={units}
      onSubmit={(parentId) => {
        run({ kind: 'move', id: selected.id, parentId });
      }}
    />
  );
}
