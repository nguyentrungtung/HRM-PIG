import { Button, Input, Space, Tag, Typography } from 'antd';
import { useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { PayrollVariable } from '../api/usePayroll';

interface ErrorOffset {
  start: number;
  end: number;
  message: string;
}

interface Props {
  id?: string;
  value?: string;
  onChange?: (next: string) => void;
  variables: readonly PayrollVariable[];
  otherItemCodes: readonly string[];
  disabled?: boolean;
  errorOffset?: ErrorOffset | null;
}

const OPERATORS = ['+', '-', '*', '/', '(', ')', 'min(', 'max(', 'round(', 'if(', 'pit('] as const;

function insertSnippet(
  current: string,
  pos: number | null,
  snippet: string,
): { next: string; cursor: number } {
  const index = pos ?? current.length;
  const prefix = current.slice(0, index);
  const suffix = current.slice(index);
  const needsSpace =
    prefix.length > 0 && !/[\s(+\-*/,]$/.test(prefix) && /^[a-z0-9_]/i.test(snippet);
  const pad = needsSpace ? ' ' : '';
  return {
    next: `${prefix}${pad}${snippet}${suffix}`,
    cursor: index + pad.length + snippet.length,
  };
}

function ExpressionErrorBox({
  id,
  value,
  errorOffset,
}: {
  id?: string;
  value: string;
  errorOffset: ErrorOffset;
}): ReactElement {
  const start = Math.max(0, Math.min(errorOffset.start, value.length));
  const end = Math.max(start, Math.min(errorOffset.end, value.length));
  return (
    <div
      id={id ? `${id}-error` : undefined}
      role="alert"
      className="mt-2 rounded border border-border bg-surface p-2 text-sm"
    >
      <Typography.Text type="danger" className="block">
        {errorOffset.message}
      </Typography.Text>
      <code className="mt-1 block font-mono text-xs">
        <span>{value.slice(0, start)}</span>
        <mark className="bg-danger/20 text-danger px-0.5 font-semibold">
          {value.slice(start, end) || '␣'}
        </mark>
        <span>{value.slice(end)}</span>
      </code>
    </div>
  );
}

function TokenPalette({
  variables,
  otherItemCodes,
  disabled,
  onInsert,
}: {
  variables: readonly PayrollVariable[];
  otherItemCodes: readonly string[];
  disabled?: boolean;
  onInsert: (snippet: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mt-2">
      <Typography.Text type="secondary" className="mb-1 block text-xs">
        {t('payroll.formulas.editor.variables')}
      </Typography.Text>
      <div className="flex flex-wrap gap-1">
        {otherItemCodes.map((code) => (
          <button
            key={code}
            type="button"
            disabled={disabled}
            className="cursor-pointer border-0 bg-transparent p-0"
            onClick={() => {
              onInsert(code);
            }}
          >
            <Tag color="blue">{code}</Tag>
          </button>
        ))}
        {variables.map((v) => (
          <button
            key={v.code}
            type="button"
            disabled={disabled}
            title={`${v.label}: ${v.description}`}
            className="cursor-pointer border-0 bg-transparent p-0"
            onClick={() => {
              onInsert(v.code);
            }}
          >
            <Tag>{v.code}</Tag>
          </button>
        ))}
      </div>
    </div>
  );
}

function OperatorPalette({
  disabled,
  onInsert,
}: {
  disabled?: boolean;
  onInsert: (op: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-2">
      <Typography.Text type="secondary" className="mb-1 block text-xs">
        {t('payroll.formulas.editor.operators')}
      </Typography.Text>
      <Space wrap size={4}>
        {OPERATORS.map((op) => (
          <Button
            key={op}
            size="small"
            disabled={disabled}
            onClick={() => {
              onInsert(op);
            }}
          >
            {op}
          </Button>
        ))}
      </Space>
    </div>
  );
}

/**
 * Formula expression input with operator/function buttons, system-variable chips, and inline
 * character-range highlight for backend syntax/variable errors (US-30 AC3).
 */
export function FormulaEditor({
  id,
  value = '',
  onChange,
  variables,
  otherItemCodes,
  disabled,
  errorOffset,
}: Props): ReactElement {
  const cursorRef = useRef<number | null>(null);

  const handleInsert = (snippet: string): void => {
    const { next, cursor } = insertSnippet(value, cursorRef.current, snippet);
    cursorRef.current = cursor;
    onChange?.(next);
  };

  return (
    <div>
      <OperatorPalette disabled={disabled} onInsert={handleInsert} />
      <Input.TextArea
        id={id}
        rows={3}
        disabled={disabled}
        value={value}
        aria-describedby={errorOffset && id ? `${id}-error` : undefined}
        aria-invalid={Boolean(errorOffset)}
        status={errorOffset ? 'error' : undefined}
        onChange={(e) => {
          cursorRef.current = e.target.selectionStart;
          onChange?.(e.target.value);
        }}
        onSelect={(e) => {
          cursorRef.current = e.currentTarget.selectionStart;
        }}
        className="font-mono"
      />
      {errorOffset && <ExpressionErrorBox id={id} value={value} errorOffset={errorOffset} />}
      <TokenPalette
        variables={variables}
        otherItemCodes={otherItemCodes}
        disabled={disabled}
        onInsert={handleInsert}
      />
    </div>
  );
}
