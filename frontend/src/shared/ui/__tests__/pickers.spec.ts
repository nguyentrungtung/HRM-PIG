// Test helpers (TASK-062) for Ant Design date and time pickers. Named *.spec so tooling treats it as
// test code; vitest only runs *.test files, so it is not a suite itself.
import { screen } from '@testing-library/react';
import type { UserEvent } from '@testing-library/user-event';

/** Types a date (DD/MM/YYYY) or time (HH:mm) into the picker labelled `label` and confirms it. */
export async function pickDate(user: UserEvent, label: string, text: string): Promise<void> {
  const input = screen.getByLabelText(label);
  await user.click(input);
  await user.clear(input);
  await user.type(input, `${text}{Enter}`);
}

/**
 * Types both ends (DD/MM/YYYY) into the range picker labelled `label`: the label points at the
 * start input, and confirming it moves the focus to the end input.
 */
export async function pickRange(
  user: UserEvent,
  label: string,
  from: string,
  to: string,
): Promise<void> {
  const start = screen.getByLabelText(label);
  await user.click(start);
  await user.type(start, `${from}{Enter}`);
  await user.keyboard(`${to}{Enter}`);
}
