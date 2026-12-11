import { App } from 'antd';
import { useCallback } from 'react';
import { useTranslation } from 'react-i18next';

export interface ConfirmOptions {
  /** Names the target, e.g. `Xoá vai trò "Kế toán"?`. */
  title: string;
  /** One sentence on what happens next. */
  description: string;
  /** Label of the red button, e.g. "Xoá", "Khoá". */
  confirmText: string;
  /** Runs the action; the confirm button stays busy until it settles. */
  onConfirm: () => Promise<unknown>;
}

/**
 * Centered confirmation before a destructive action (TASK-052): red confirm button, focus starts on "Huỷ", Esc / Huỷ send
 * nothing. A failed action still closes the dialog — the page already shows the error from its mutation.
 */
export function useConfirm(): (options: ConfirmOptions) => void {
  const { modal } = App.useApp();
  const { t } = useTranslation();
  return useCallback(
    ({ title, description, confirmText, onConfirm }: ConfirmOptions) => {
      void modal.confirm({
        title,
        content: description,
        centered: true,
        okText: confirmText,
        okButtonProps: { danger: true },
        cancelText: t('common.cancel'),
        focusable: { autoFocusButton: 'cancel' },
        onOk: () => onConfirm().catch(() => undefined),
      });
    },
    [modal, t],
  );
}
