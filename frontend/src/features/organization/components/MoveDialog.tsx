import { Modal, TreeSelect } from 'antd';
import { useMemo, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { ApiError } from '../../../shared/api/client';
import { buildTree, subtreeIds, type UnitNode } from '../api/unitTree';
import type { Unit } from '../api/useOrganization';
import { ErrorAlert } from './ErrorAlert';

const TOP_LEVEL = '__top__';

interface ParentOption {
  value: string;
  title: string;
  disabled?: boolean;
  children: ParentOption[];
}

interface MoveDialogProps {
  unit: Unit;
  units: readonly Unit[];
  pending: boolean;
  error: ApiError | null;
  onCancel: () => void;
  onSubmit: (parentId: string | null) => void;
}

/** Picks a new parent; the unit itself and its sub-units are disabled (AC7). */
export function MoveDialog({ unit, units, ...props }: MoveDialogProps): ReactElement {
  const { t } = useTranslation();
  const [target, setTarget] = useState<string>(unit.parentId ?? TOP_LEVEL);
  const treeData = useMemo(() => {
    const blocked = subtreeIds(units, unit.id);
    const toOptions = (nodes: UnitNode[]): ParentOption[] =>
      nodes.map((node) => ({
        value: node.unit.id,
        title: node.title,
        disabled: blocked.has(node.unit.id),
        children: toOptions(node.children),
      }));
    return [
      { value: TOP_LEVEL, title: t('organization.tree.topLevel'), children: [] },
      ...toOptions(buildTree(units)),
    ];
  }, [units, unit.id, t]);
  return (
    <Modal
      open
      title={t('organization.tree.moveTitle', { name: unit.name })}
      okText={t('organization.tree.move')}
      cancelText={t('organization.cancel')}
      confirmLoading={props.pending}
      onOk={() => {
        props.onSubmit(target === TOP_LEVEL ? null : target);
      }}
      onCancel={props.onCancel}
    >
      <ErrorAlert error={props.error} />
      <TreeSelect<string>
        className="w-full"
        aria-label={t('organization.tree.newParent')}
        treeDefaultExpandAll
        value={target}
        onChange={setTarget}
        treeData={treeData}
      />
    </Modal>
  );
}
