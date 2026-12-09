import { Button, Popconfirm } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { Unit } from '../api/useOrganization';

export type UnitDialogKind = 'add' | 'edit' | 'move';

interface UnitActionsProps {
  selected?: Unit;
  addTitle: string;
  onOpen: (kind: UnitDialogKind) => void;
  onDelete: (unit: Unit) => void;
}

/** Side panel: add (under the selection or at top level), edit, move, delete. */
export function UnitActions({
  selected,
  addTitle,
  onOpen,
  onDelete,
}: UnitActionsProps): ReactElement {
  const { t } = useTranslation();
  return (
    <aside className="flex flex-col gap-2 rounded border border-border bg-surface p-3">
      <Button
        type="primary"
        onClick={() => {
          onOpen('add');
        }}
      >
        {addTitle}
      </Button>
      {selected && (
        <>
          <p className="mt-2 text-text-muted">
            {t(`organization.unitType.${selected.type}`)} · {selected.code}
          </p>
          <Button
            onClick={() => {
              onOpen('edit');
            }}
          >
            {t('organization.edit')}
          </Button>
          <Button
            onClick={() => {
              onOpen('move');
            }}
          >
            {t('organization.tree.move')}
          </Button>
          <Popconfirm
            title={t('organization.tree.deleteConfirm', { name: selected.name })}
            okText={t('organization.delete')}
            cancelText={t('organization.cancel')}
            onConfirm={() => {
              onDelete(selected);
            }}
          >
            <Button danger>{t('organization.delete')}</Button>
          </Popconfirm>
        </>
      )}
    </aside>
  );
}
