import { PlusOutlined } from '@ant-design/icons';
import { Empty, Tree } from 'antd';
import { useMemo, useRef, useState, type DragEvent, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../../../shared/ui/IconButton';
import { dropParent, dropRefused, dropZone, type DropZone, type UnitNode } from '../api/unitTree';
import type { Unit } from '../api/useOrganization';

interface UnitTreeProps {
  tree: UnitNode[];
  units: readonly Unit[];
  loading: boolean;
  selectedId?: string;
  onSelect: (id: string | undefined) => void;
  /** "+" on a row: add a sub-unit under it (TASK-053 AC10). */
  onAdd: (parent: Unit) => void;
  /** A drop that moves the unit: the page asks, then moves (TASK-053 AC8). */
  onMove: (unit: Unit, parentId: string | null) => void;
  /** A drop that leaves the unit where it is: the page explains it (TASK-056 AC7). */
  onUnchanged: (unit: Unit) => void;
}

/** The row under the pointer and where on it: computed from the pointer, not from Ant's sideways-offset rule. */
interface DropHint {
  id: string;
  zone: DropZone;
}

function hintAt(event: Pick<DragEvent, 'target' | 'clientY'>): DropHint | null {
  const row = event.target instanceof Element ? event.target.closest('.ant-tree-treenode') : null;
  const id = row?.querySelector<HTMLElement>('[data-unit-id]')?.dataset.unitId;
  if (!row || id === undefined) {
    return null;
  }
  return { id, zone: dropZone(event.clientY, row.getBoundingClientRect()) };
}

/** A row: the unit and its "+" button (the click must not also select the row). */
function UnitTitle({
  node,
  drop,
  onAdd,
}: {
  node: UnitNode;
  drop: DropZone | undefined;
  onAdd: (parent: Unit) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <span
      className="flex items-center justify-between gap-2"
      data-unit-id={node.unit.id}
      data-drop={drop}
    >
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

/**
 * Drag and drop by the pointer (TASK-056 AC7–AC8): the row under it is highlighted — the middle = into that unit, the
 * top / bottom edge = next to it. A drop into the unit's own branch is refused; one that changes nothing is explained.
 */
function useDropHint(
  units: readonly Unit[],
  handlers: Pick<UnitTreeProps, 'onMove' | 'onUnchanged'>,
) {
  const dragged = useRef<Unit | null>(null);
  const [hint, setHint] = useState<DropHint | null>(null);
  const target = (event: Pick<DragEvent, 'target' | 'clientY'>) => {
    const at = hintAt(event);
    const unit = at && units.find((u) => u.id === at.id);
    if (!at || !unit || !dragged.current) {
      return null;
    }
    return dropRefused(units, dragged.current.id, unit, at.zone === 'inside') ? null : { at, unit };
  };
  return {
    hint,
    start: (unit: Unit) => {
      dragged.current = unit;
    },
    over: (event: DragEvent) => {
      const next = target(event)?.at ?? null;
      if (next?.id !== hint?.id || next?.zone !== hint?.zone) {
        setHint(next);
      }
    },
    end: () => {
      dragged.current = null;
      setHint(null);
    },
    drop: (event: DragEvent) => {
      const found = target(event);
      const unit = dragged.current;
      if (found && unit) {
        const parentId = dropParent(units, unit.id, found.unit, found.at.zone === 'inside');
        if (parentId === undefined) {
          handlers.onUnchanged(unit);
        } else {
          handlers.onMove(unit, parentId);
        }
      }
      dragged.current = null;
      setHint(null);
    },
  };
}

/** Every unit starts expanded, new ones included; only units the user closed stay closed. */
export function UnitTree(props: UnitTreeProps): ReactElement | null {
  const { tree, units, loading, selectedId, onSelect, onAdd } = props;
  const { t } = useTranslation();
  const [collapsed, setCollapsed] = useState<ReadonlySet<string>>(new Set());
  const keys = useMemo(() => allKeys(tree), [tree]);
  const drag = useDropHint(units, props);
  if (tree.length === 0) {
    return loading ? null : <Empty description={t('organization.tree.empty')} />;
  }
  return (
    // capture: each tree row stops its dragover from bubbling
    <div onDragOverCapture={drag.over}>
      <Tree<UnitNode>
        treeData={tree}
        blockNode
        draggable
        // where the unit lands is decided by useDropHint; Ant's own line follows another rule, so it is hidden
        allowDrop={() => true}
        dropIndicatorRender={() => null}
        onDragStart={({ node }) => {
          drag.start(node.unit);
        }}
        onDragEnd={drag.end}
        onDrop={(info) => {
          drag.drop(info.event);
        }}
        titleRender={(node) => (
          <UnitTitle
            node={node}
            drop={drag.hint?.id === node.unit.id ? drag.hint.zone : undefined}
            onAdd={onAdd}
          />
        )}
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
    </div>
  );
}
