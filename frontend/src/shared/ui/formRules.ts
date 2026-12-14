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

/**
 * A range picker whose end may stay open (e.g. "until further notice") still needs its start
 * (TASK-062 AC3).
 */
export function rangeStartRequired(t: TFunction): FormRule {
  return {
    validator: (_rule, value: [Dayjs | null, Dayjs | null] | null | undefined) =>
      value?.[0]
        ? Promise.resolve()
        : Promise.reject(new Error(t('common.validation.startRequired'))),
  };
}

/**
 * Fields that go together (e.g. GPS latitude, longitude and radius): fill all of them or none.
 * Put it on each field with `dependencies` set to the others.
 */
export function allOrNone(fields: string[], t: TFunction): FormRule {
  return ({ getFieldValue }) => ({
    validator: (_rule, value: unknown) => {
      const filled = fields.filter((name) => {
        const v: unknown = getFieldValue(name);
        return v !== undefined && v !== null && v !== '';
      }).length;
      const empty = value === undefined || value === null || value === '';
      if (filled === 0 || filled === fields.length || !empty) {
        return Promise.resolve();
      }
      return Promise.reject(new Error(t('common.validation.allOrNone')));
    },
  });
}

/** The date may not be before `min` (e.g. the end of a post that started on `min`, TASK-062 AC3). */
export function notBeforeDay(min: Dayjs | undefined, t: TFunction): FormRule {
  return {
    validator: (_rule, value: Dayjs | null | undefined) =>
      !value || !min || !value.isBefore(min, 'day')
        ? Promise.resolve()
        : Promise.reject(new Error(t('common.validation.endBeforeStart'))),
  };
}
