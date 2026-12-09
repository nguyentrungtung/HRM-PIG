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
