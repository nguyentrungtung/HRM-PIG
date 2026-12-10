import { Button, Tooltip } from 'antd';
import type { ReactElement, ReactNode } from 'react';

interface IconButtonProps {
  /** Required: read by screen readers and shown as the tooltip (TASK-051 AC10). */
  label: string;
  icon: ReactNode;
  onClick: () => void;
}

/** A button that shows only an icon, always with an accessible name and the same text as a tooltip. */
export function IconButton({ label, icon, onClick }: IconButtonProps): ReactElement {
  return (
    <Tooltip title={label}>
      <Button type="text" icon={icon} aria-label={label} onClick={onClick} />
    </Tooltip>
  );
}
