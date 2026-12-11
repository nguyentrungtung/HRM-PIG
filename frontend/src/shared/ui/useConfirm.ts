import { App } from 'antd';
import { useCallback, useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';

export interface ConfirmOptions {
  /** Names the target, e.g. `Xoá vai trò "Kế toán"?`. */
  title: string;
  /** One sentence on what happens next. */
  description: string;
  /** Label of the confirm button, e.g. "Xoá", "Khoá", "Chuyển". */
  confirmText: string;
  /**
   * `danger` (default): red button, for what cannot simply be undone. `primary`: for a change that can be undone but is
   * easy to trigger by mistake, e.g. a drag-and-drop move (TASK-053 AC8).
   */
  tone?: 'danger' | 'primary';
  /** Runs the action; the confirm button stays busy until it settles. */
  onConfirm: () => Promise<unknown>;
}

interface OpenDialog {
  destroy: () => void;
}

/**
 * Centered confirmation before a destructive action (TASK-052): red confirm button (or `tone: 'primary'`), focus starts on "Huỷ", Esc / Huỷ send
 * nothing. A failed action still closes the dialog — the page already shows the error from its mutation. The dialog lives in
 * the app-level Ant context, so it is closed when the component that opened it unmounts (e.g. browser Back): nothing can be
 * confirmed from a page whose error display is gone.
 */
export function useConfirm(): (options: ConfirmOptions) => void {
  const { modal } = App.useApp();
  const { t } = useTranslation();
  const open = useRef(new Set<OpenDialog>());

  useEffect(() => {
    const dialogs = open.current;
    return () => {
      dialogs.forEach((dialog) => {
        dialog.destroy();
      });
      dialogs.clear();
    };
  }, []);

  return useCallback(
    ({ title, description, confirmText, tone = 'danger', onConfirm }: ConfirmOptions) => {
      const dialog: OpenDialog = modal.confirm({
        title,
        content: description,
        centered: true,
        okText: confirmText,
        okButtonProps: { danger: tone === 'danger' },
        cancelText: t('common.cancel'),
        focusable: { autoFocusButton: 'cancel' },
        onOk: () => onConfirm().catch(() => undefined),
        afterClose: () => {
          open.current.delete(dialog);
        },
      });
      open.current.add(dialog);
    },
    [modal, t],
  );
}
