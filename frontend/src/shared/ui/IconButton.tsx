import { Button, Tooltip } from 'antd';
import type { ReactElement, ReactNode } from 'react';

interface IconButtonProps {
  /** Required: read by screen readers and shown as the tooltip (TASK-051 AC10). */
  label: string;
  icon: ReactNode;
  onClick: () => void;
  /** For a button that opens or closes something (menu, drawer): announced as `aria-expanded`. */
  expanded?: boolean;
  /** For an on/off switch (e.g. dark mode): announced as `aria-pressed`. */
  pressed?: boolean;
}

/** A button that shows only an icon, always with an accessible name and the same text as a tooltip. */
export function IconButton({
  label,
  icon,
  onClick,
  expanded,
  pressed,
}: IconButtonProps): ReactElement {
  return (
    <Tooltip title={label}>
      <Button
        type="text"
        icon={icon}
        aria-label={label}
        aria-expanded={expanded}
        aria-pressed={pressed}
        onClick={onClick}
      />
    </Tooltip>
  );
}
