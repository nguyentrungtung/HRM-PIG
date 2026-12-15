import { InputNumber, type InputNumberProps } from 'antd';
import type { ReactElement } from 'react';
import { formatVndInput, MAX_VND } from './money';

type Props = Omit<InputNumberProps<number>, 'formatter' | 'parser' | 'precision' | 'stringMode'>;

/**
 * Keeps only the digits of what was typed or pasted. It returns the digit string on purpose: the
 * input turns it into the number the form gets, and an empty string into "no value" (a parser
 * returning `Number('')` would turn a cleared input into 0).
 */
function digitsOnly(display: string | undefined): string {
  return (display ?? '').replace(/\D/g, '');
}

/**
 * Amount in whole VND for a form (TASK-065): shows `1.500.000 ₫` while typing, accepts pasted
 * `1.500.000 ₫` / `1,500,000`, gives the form a number. Put the validation rules (required, min)
 * on the Form.Item as before.
 */
export function MoneyInput({
  min = 0,
  max = MAX_VND,
  className = 'w-full',
  suffix = '₫',
  ...rest
}: Props): ReactElement {
  return (
    <InputNumber<number>
      {...rest}
      min={min}
      max={max}
      className={className}
      suffix={suffix}
      precision={0}
      inputMode="numeric"
      formatter={(value) => formatVndInput(value)}
      parser={digitsOnly as unknown as InputNumberProps<number>['parser']}
    />
  );
}
