import dayjs from 'dayjs';
import { describe, expect, it } from 'vitest';
import { i18n } from '../../i18n';
import { fromIsoDate, toIsoDate, toIsoRange } from '../dates';
import { endNotBefore, plainTextLength, richTextMax } from '../formRules';

const t = i18n.t.bind(i18n);

type Validator = (rule: unknown, value: unknown) => Promise<void>;

type RuleMaker = (form: { getFieldValue: (name: string) => unknown }) => unknown;

function validatorOf(rule: unknown, getFieldValue: (name: string) => unknown): Validator {
  const made = typeof rule === 'function' ? (rule as RuleMaker)({ getFieldValue }) : rule;
  return (made as { validator: Validator }).validator;
}

describe('endNotBefore (TASK-062 AC3)', () => {
  const start = dayjs('2026-12-10');
  const check = validatorOf(endNotBefore('startDate', t), () => start);

  it('refuses an end before the start', async () => {
    await expect(check({}, dayjs('2026-12-09'))).rejects.toThrow(
      t('common.validation.endBeforeStart'),
    );
  });

  it('accepts the same day and a later day', async () => {
    await expect(check({}, dayjs('2026-12-10'))).resolves.toBeUndefined();
    await expect(check({}, dayjs('2026-12-11'))).resolves.toBeUndefined();
  });

  it('accepts an empty end or an empty start', async () => {
    await expect(check({}, undefined)).resolves.toBeUndefined();
    const noStart = validatorOf(endNotBefore('startDate', t), () => undefined);
    await expect(noStart({}, dayjs('2026-12-01'))).resolves.toBeUndefined();
  });
});

describe('richTextMax (TASK-062 AC5)', () => {
  const check = validatorOf(richTextMax(5, t), () => undefined);

  it('counts the visible text, not the tags', async () => {
    expect(plainTextLength('<p><strong>abc</strong></p><ul><li>de</li></ul>')).toBe(5);
    await expect(check({}, '<p><strong>abcde</strong></p>')).resolves.toBeUndefined();
  });

  it('refuses visible text over the limit', async () => {
    await expect(check({}, '<p>abcdef</p>')).rejects.toThrow(
      t('common.validation.maxText', { max: 5 }),
    );
  });

  it('refuses HTML over the stored limit even when the text is short', async () => {
    const tooLong = `<p>${'<strong></strong>'.repeat(300)}a</p>`;
    await expect(check({}, tooLong)).rejects.toThrow(t('common.validation.tooMuchFormatting'));
  });
});

describe('ISO date helpers', () => {
  it('turns pickers into yyyy-MM-dd and back', () => {
    expect(toIsoDate(dayjs('2026-12-01'))).toBe('2026-12-01');
    expect(toIsoDate(undefined)).toBeUndefined();
    expect(fromIsoDate('2026-12-01')?.format('DD/MM/YYYY')).toBe('01/12/2026');
    expect(fromIsoDate(undefined)).toBeUndefined();
  });

  it('joins a range as from/to', () => {
    expect(toIsoRange([dayjs('2026-12-01'), dayjs('2026-12-03')])).toBe('2026-12-01/2026-12-03');
    expect(toIsoRange(undefined)).toBeUndefined();
  });
});
