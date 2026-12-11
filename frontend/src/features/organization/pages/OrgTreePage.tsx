import { PlusOutlined } from '@ant-design/icons';
import { Empty, Select, Tree } from 'antd';
import { useMemo, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../../../shared/ui/IconButton';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { isConflict } from '../api/errors';
import { buildTree, dropParent, type UnitNode } from '../api/unitTree';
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
  const { dialog, openDialog, closeDialog } = useTreeDialog(change);
  const list = useMemo(() => units.data ?? [], [units.data]);
  const tree = useMemo(() => buildTree(list), [list]);
  const selected = list.find((u) => u.id === selectedId);
  const addTitle = selected
    ? t('organization.tree.addUnder', { name: selected.name })
    : t('organization.tree.addTop');

  const { run, remove, move } = useUnitActions(change, list, closeDialog);

  return (
    <div className="grid gap-4 md:grid-cols-[2fr_1fr]">
      <div className="rounded border border-border bg-surface p-3">
        {dialog === null && <ErrorAlert error={change.error} />}
        {units.isError ? (
          <QueryError onRetry={() => void units.refetch()} />
        ) : (
          <UnitTree
            tree={tree}
            units={list}
            loading={units.isLoading}
            selectedId={selectedId}
            onSelect={setSelectedId}
            onAdd={(parent) => {
              openDialog('add', parent, t('organization.tree.addUnder', { name: parent.name }));
            }}
            onMove={move}
          />
        )}
      </div>
      <UnitActions
        selected={selected}
        addTitle={addTitle}
        onOpen={(kind) => {
          openDialog(kind, selected, addTitle);
        }}
        onDelete={remove}
      />
      {dialog && (
        <TreeDialog dialog={dialog} units={list} change={change} run={run} onClose={closeDialog} />
      )}
    </div>
  );
}

/** The open unit dialog, if any. */
function useTreeDialog(change: ReturnType<typeof useChangeUnit>): {
  dialog: OpenDialog | null;
  openDialog: (kind: UnitDialogKind, target: Unit | undefined, title: string) => void;
  closeDialog: () => void;
} {
  const [dialog, setDialog] = useState<OpenDialog | null>(null);
  return {
    dialog,
    openDialog: (kind, target, title) => {
      change.reset();
      // the target is fixed when the dialog opens: a refresh meanwhile must not change it (TASK-049 AC7)
      setDialog({ kind, target, title });
    },
    closeDialog: () => {
      setDialog(null);
    },
  };
}

/** Saving (toast on success, closes the dialog) and deleting (asks first) units of the tree. */
function useUnitActions(
  change: ReturnType<typeof useChangeUnit>,
  units: readonly Unit[],
  closeDialog: () => void,
): {
  run: (unitChange: UnitChange) => void;
  remove: (unit: Unit) => void;
  move: (unit: Unit, parentId: string | null) => void;
} {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  return {
    run: (unitChange) => {
      const name = changedName(unitChange, units);
      // the toast follows the request, not this component: it still shows if the user leaves before the server answers
      void change
        .mutateAsync(unitChange, {
          onSettled: (_data, error) => {
            if (dialogDone(error)) closeDialog();
          },
        })
        .then(
          () => {
            notify.success(`organization.tree.done.${unitChange.kind}`, { name });
          },
          () => undefined,
        );
    },
    remove: (unit) => {
      confirm({
        title: t('organization.tree.deleteConfirm', { name: unit.name }),
        description: t('organization.tree.deleteDescription'),
        confirmText: t('organization.delete'),
        onConfirm: async () => {
          await change.mutateAsync({ kind: 'delete', id: unit.id });
          notify.success('organization.tree.done.delete', { name: unit.name });
        },
      });
    },
    move: (unit, parentId) => {
      const target = units.find((u) => u.id === parentId);
      confirm({
        title: target
          ? t('organization.tree.moveConfirm', { name: unit.name, target: target.name })
          : t('organization.tree.moveToTopConfirm', { name: unit.name }),
        description: t('organization.tree.moveDescription'),
        confirmText: t('organization.tree.moveAction'),
        tone: 'primary',
        onConfirm: async () => {
          await change.mutateAsync({ kind: 'move', id: unit.id, parentId });
          notify.success('organization.tree.done.move', { name: unit.name });
        },
      });
    },
  };
}

/** Name shown in the success toast: the submitted name, or the unit's current name for move / delete. */
function changedName(unitChange: UnitChange, units: readonly Unit[]): string {
  if (unitChange.kind === 'create' || unitChange.kind === 'update') {
    return unitChange.body.name;
  }
  return units.find((u) => u.id === unitChange.id)?.name ?? '';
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
  units: readonly Unit[];
  loading: boolean;
  selectedId?: string;
  onSelect: (id: string | undefined) => void;
  /** "+" on a row: add a sub-unit under it (TASK-053 AC10). */
  onAdd: (parent: Unit) => void;
  /** A drop that is allowed: the page asks, then moves (AC8). */
  onMove: (unit: Unit, parentId: string | null) => void;
}

/** A row: the unit and its "+" button (the click must not also select the row). */
function UnitTitle({
  node,
  onAdd,
}: {
  node: UnitNode;
  onAdd: (parent: Unit) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <span className="flex items-center justify-between gap-2">
      <span>{node.title}</span>
      {/* the row must not see the button's click or keys: the tree would select or move instead (Space, arrows) */}
      <span
        onClick={(event) => {
          event.stopPropagation();
        }}
        onKeyDown={(event) => {
          event.stopPropagation();
        }}
      >
        <IconButton
          label={t('organization.tree.addChild', { name: node.unit.name })}
          icon={<PlusOutlined />}
          onClick={() => {
            onAdd(node.unit);
          }}
        />
      </span>
    </span>
  );
}

function allKeys(nodes: UnitNode[]): string[] {
  return nodes.flatMap((node) => [node.unit.id, ...allKeys(node.children)]);
}

/** Every unit starts expanded, new ones included; only units the user closed stay closed. */
function UnitTree(props: UnitTreeProps): ReactElement | null {
  const { tree, units, loading, selectedId, onSelect, onAdd, onMove } = props;
  const { t } = useTranslation();
  const [collapsed, setCollapsed] = useState<ReadonlySet<string>>(new Set());
  const keys = useMemo(() => allKeys(tree), [tree]);
  if (tree.length === 0) {
    return loading ? null : <Empty description={t('organization.tree.empty')} />;
  }
  return (
    <Tree<UnitNode>
      treeData={tree}
      blockNode
      draggable
      // a drop "inside" (dropPosition 0) makes a sub-unit; a drop in a gap makes a sibling (AC8, AC9)
      allowDrop={({ dragNode, dropNode, dropPosition }) =>
        dropParent(units, dragNode.unit.id, dropNode.unit, dropPosition === 0) !== undefined
      }
      onDrop={(info) => {
        const parentId = dropParent(units, info.dragNode.unit.id, info.node.unit, !info.dropToGap);
        if (parentId !== undefined) {
          onMove(info.dragNode.unit, parentId);
        }
      }}
      titleRender={(node) => <UnitTitle node={node} onAdd={onAdd} />}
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
