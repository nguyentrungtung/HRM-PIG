import { Button } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { Unit } from '../api/useOrganization';

export type UnitDialogKind = 'add' | 'edit' | 'move';

interface UnitActionsProps {
  selected?: Unit;
  addTitle: string;
  onOpen: (kind: UnitDialogKind) => void;
  /** Asks for confirmation itself (the page owns the dialog). */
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
          <Button
            danger
            onClick={() => {
              onDelete(selected);
            }}
          >
            {t('organization.delete')}
          </Button>
        </>
      )}
    </aside>
  );
}
