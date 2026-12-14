import type { FormRule } from 'antd';
import type { Dayjs } from 'dayjs';
import type { TFunction } from 'i18next';

/** Most HTML a formatted text field may store (matches the backend column, TASK-062). */
export const RICH_TEXT_STORED_MAX = 5000;

type NamePath = string | number | (string | number)[];

/**
 * The end date may not be before the date in `startField` (TASK-062 AC3). An empty end or start
 * passes: `required` rules cover those.
 */
export function endNotBefore(startField: NamePath, t: TFunction): FormRule {
  return ({ getFieldValue }) => ({
    validator: (_rule, value: Dayjs | null | undefined) => {
      const start = getFieldValue(startField) as Dayjs | null | undefined;
      if (!value || !start || !value.isBefore(start, 'day')) {
        return Promise.resolve();
      }
      return Promise.reject(new Error(t('common.validation.endBeforeStart')));
    },
  });
}

/** Number of characters a reader sees in a piece of HTML (tags are not counted). */
export function plainTextLength(html: string): number {
  const doc = new DOMParser().parseFromString(html, 'text/html');
  return doc.body.textContent.length;
}

/**
 * Limits a formatted text field: at most `max` visible characters, and the HTML within what the
 * server stores (TASK-062 AC5).
 */
export function richTextMax(max: number, t: TFunction): FormRule {
  return {
    validator: (_rule, value: string | undefined) => {
      if (!value) {
        return Promise.resolve();
      }
      if (plainTextLength(value) > max) {
        return Promise.reject(new Error(t('common.validation.maxText', { max })));
      }
      if (value.length > RICH_TEXT_STORED_MAX) {
        return Promise.reject(new Error(t('common.validation.tooMuchFormatting')));
      }
      return Promise.resolve();
    },
  };
}
