import type { Unit } from './useOrganization';

export interface UnitNode {
  key: string;
  title: string;
  unit: Unit;
  children: UnitNode[];
}

/** Turns the flat list (linked by parentId) into a tree; orphans are shown at top level. */
export function buildTree(units: readonly Unit[]): UnitNode[] {
  const nodes = new Map<string, UnitNode>();
  for (const unit of units) {
    nodes.set(unit.id, { key: unit.id, title: `${unit.name} (${unit.code})`, unit, children: [] });
  }
  const roots: UnitNode[] = [];
  for (const node of nodes.values()) {
    const parent = node.unit.parentId ? nodes.get(node.unit.parentId) : undefined;
    (parent ? parent.children : roots).push(node);
  }
  return roots;
}

/** Ids of a unit and all its descendants: never valid as its new parent. */
export function subtreeIds(units: readonly Unit[], rootId: string): Set<string> {
  const ids = new Set([rootId]);
  let grew = true;
  while (grew) {
    grew = false;
    for (const unit of units) {
      if (unit.parentId && ids.has(unit.parentId) && !ids.has(unit.id)) {
        ids.add(unit.id);
        grew = true;
      }
    }
  }
  return ids;
}

/**
 * New parent when `draggedId` is dropped on `target`: inside it (`inside`), or next to it = under the same parent
 * (siblings are sorted by name, so the place among them does not matter). Null = top level. Undefined = not allowed:
 * into the unit itself or one of its sub-units, or where it already is (TASK-053 AC8, AC9).
 */
export function dropParent(
  units: readonly Unit[],
  draggedId: string,
  target: Unit,
  inside: boolean,
): string | null | undefined {
  const dragged = units.find((unit) => unit.id === draggedId);
  const parentId = inside ? target.id : (target.parentId ?? null);
  if (!dragged || (dragged.parentId ?? null) === parentId) {
    return undefined;
  }
  if (parentId !== null && subtreeIds(units, draggedId).has(parentId)) {
    return undefined;
  }
  return parentId;
}

/**
 * A drop the tree must refuse: into the dragged unit itself or one of its sub-units (TASK-053 AC9). Any other drop is
 * allowed, even one that changes nothing — the page then says so instead of ignoring it (TASK-056 AC7).
 */
export function dropRefused(
  units: readonly Unit[],
  draggedId: string,
  target: Unit,
  inside: boolean,
): boolean {
  const parentId = inside ? target.id : (target.parentId ?? null);
  return parentId !== null && subtreeIds(units, draggedId).has(parentId);
}

/** Where a dragged unit would land on a row: into it, or next to it (above / below = same parent). */
export type DropZone = 'inside' | 'before' | 'after';

/**
 * The zone under the pointer (TASK-056 AC8): the middle half of a row = into that unit, the top or bottom quarter =
 * next to it. Only the pointer's height counts, not how far it moved sideways (Ant's rule, which users never find).
 * A row without a height (no layout, as in jsdom) counts as "inside".
 */
export function dropZone(clientY: number, row: { top: number; height: number }): DropZone {
  if (row.height <= 0) {
    return 'inside';
  }
  const at = (clientY - row.top) / row.height;
  if (at < 0.25) {
    return 'before';
  }
  return at > 0.75 ? 'after' : 'inside';
}
