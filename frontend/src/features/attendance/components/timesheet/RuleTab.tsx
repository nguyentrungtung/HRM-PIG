import {
  Button,
  Card,
  Form,
  Input,
  InputNumber,
  Radio,
  Select,
  Space,
  Spin,
  Switch,
  Table,
} from 'antd';
import type { FormInstance } from 'antd/es/form';
import dayjs, { type Dayjs } from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../../shared/ui/useNotify';
import {
  useAttendanceRule,
  usePreviewTimesheet,
  useSaveAttendanceRule,
  type AttendanceRule,
  type AttendanceRuleRequest,
  type AttendanceSymbol,
  type Timesheet,
} from '../../api/useTimesheet';
import { ErrorAlert } from '../ErrorAlert';
import { SymbolLegend } from './SymbolLegend';
import { TimesheetGrid } from './TimesheetGrid';
import { MonthPicker, StatusTag } from './TimesheetTab';

interface RuleValues {
  lateBuckets: string[];
  lateStayFromMinutes: number;
  loseSession: boolean;
  loseSessionAfterMinutes?: number | null;
  explainWindowDays: number;
  overtimeRateWeekday: number;
  overtimeRateWeeklyOff: number;
  overtimeRateHoliday: number;
  standardMode: 'SHIFT_CALENDAR' | 'FIXED';
  standardDaysFixed?: number | null;
  symbols: Record<string, string>;
}

const OVERTIME_FIELDS = [
  'overtimeRateWeekday',
  'overtimeRateWeeklyOff',
  'overtimeRateHoliday',
] as const;

function toValues(rule: AttendanceRule): RuleValues {
  const symbols: Record<string, string> = {};
  for (const item of rule.legend) {
    symbols[item.code] = item.symbol === item.defaultSymbol ? '' : item.symbol;
  }
  const lose = rule.loseSessionAfterMinutes ?? null;
  const fixed = rule.standardDaysFixed ?? null;
  return {
    lateBuckets: rule.lateBuckets.map(String),
    lateStayFromMinutes: rule.lateStayFromMinutes,
    loseSession: lose !== null,
    loseSessionAfterMinutes: lose ?? 120,
    explainWindowDays: rule.explainWindowDays,
    overtimeRateWeekday: rule.overtimeRateWeekday,
    overtimeRateWeeklyOff: rule.overtimeRateWeeklyOff,
    overtimeRateHoliday: rule.overtimeRateHoliday,
    standardMode: fixed === null ? 'SHIFT_CALENDAR' : 'FIXED',
    standardDaysFixed: fixed ?? 26,
    symbols,
  };
}

function ownSymbols(values: Record<string, string | undefined>): Record<string, string> {
  const own: Record<string, string> = {};
  for (const [code, symbol] of Object.entries(values)) {
    const trimmed = symbol?.trim() ?? '';
    if (trimmed !== '') {
      own[code] = trimmed;
    }
  }
  return own;
}

function toRequest(values: RuleValues, version: number | null | undefined): AttendanceRuleRequest {
  const buckets = values.lateBuckets.map(Number).filter((n) => Number.isInteger(n) && n > 0);
  return {
    lateBuckets: [...new Set(buckets)].sort((a, b) => a - b),
    lateStayFromMinutes: values.lateStayFromMinutes,
    loseSessionAfterMinutes: values.loseSession ? (values.loseSessionAfterMinutes ?? null) : null,
    explainWindowDays: values.explainWindowDays,
    overtimeRateWeekday: values.overtimeRateWeekday,
    overtimeRateWeeklyOff: values.overtimeRateWeeklyOff,
    overtimeRateHoliday: values.overtimeRateHoliday,
    standardDaysFixed: values.standardMode === 'FIXED' ? (values.standardDaysFixed ?? null) : null,
    symbols: ownSymbols(values.symbols),
    version: version ?? null,
  };
}

function LateCard({ form }: { form: FormInstance<RuleValues> }): ReactElement {
  const { t } = useTranslation();
  const loseSession = Form.useWatch('loseSession', form);
  const minutes = t('attendance.rule.minutes');
  return (
    <Card className="mb-4" title={t('attendance.rule.lateTitle')}>
      <div className="grid gap-x-6 md:grid-cols-3">
        <Form.Item
          name="lateBuckets"
          label={t('attendance.rule.lateBuckets')}
          extra={t('attendance.rule.lateBucketsHelp')}
        >
          <Select mode="tags" tokenSeparators={[',', ' ']} open={false} />
        </Form.Item>
        <Form.Item
          name="lateStayFromMinutes"
          label={`${t('attendance.rule.lateStayFrom')} (${minutes})`}
          rules={[{ required: true }]}
        >
          <InputNumber min={0} max={240} className="w-full" />
        </Form.Item>
        <Form.Item
          label={`${t('attendance.rule.loseSession')} (${minutes})`}
          extra={t('attendance.rule.loseSessionHelp')}
        >
          <Space>
            <Form.Item name="loseSession" valuePropName="checked" noStyle>
              <Switch aria-label={t('attendance.rule.loseSession')} />
            </Form.Item>
            <Form.Item name="loseSessionAfterMinutes" noStyle>
              <InputNumber
                min={1}
                max={480}
                disabled={!loseSession}
                aria-label={t('attendance.rule.loseSessionMinutes')}
              />
            </Form.Item>
          </Space>
        </Form.Item>
      </div>
    </Card>
  );
}

function StandardCard({ form }: { form: FormInstance<RuleValues> }): ReactElement {
  const { t } = useTranslation();
  const standardMode = Form.useWatch('standardMode', form);
  return (
    <Card className="mb-4" title={t('attendance.rule.standardTitle')}>
      <div className="grid gap-x-6 md:grid-cols-3">
        <Form.Item name="standardMode" label={t('attendance.rule.standardMode')}>
          <Radio.Group
            options={[
              { value: 'SHIFT_CALENDAR', label: t('attendance.rule.standardCalendar') },
              { value: 'FIXED', label: t('attendance.rule.standardFixed') },
            ]}
          />
        </Form.Item>
        <Form.Item name="standardDaysFixed" label={t('attendance.rule.standardDays')}>
          <InputNumber
            min={1}
            max={31}
            step={0.5}
            disabled={standardMode !== 'FIXED'}
            className="w-full"
          />
        </Form.Item>
        <Form.Item
          name="explainWindowDays"
          label={`${t('attendance.rule.explainWindow')} (${t('attendance.rule.days')})`}
          rules={[{ required: true }]}
        >
          <InputNumber min={0} max={31} className="w-full" />
        </Form.Item>
      </div>
    </Card>
  );
}

function OvertimeCard(): ReactElement {
  const { t } = useTranslation();
  return (
    <Card className="mb-4" title={t('attendance.rule.overtimeTitle')}>
      <div className="grid gap-x-6 md:grid-cols-3">
        {OVERTIME_FIELDS.map((name) => (
          <Form.Item
            key={name}
            name={name}
            label={`${t(`attendance.rule.${name}`)} (%)`}
            rules={[{ required: true }]}
          >
            <InputNumber min={100} max={1000} className="w-full" />
          </Form.Item>
        ))}
      </div>
    </Card>
  );
}

function SymbolsCard({ legend }: { legend: AttendanceSymbol[] }): ReactElement {
  const { t } = useTranslation();
  const meaning = (code: string): string =>
    t(`attendance.timesheet.codes.${code}`, { defaultValue: code });
  return (
    <Card className="mb-4" title={t('attendance.rule.symbolsTitle')}>
      <Table<AttendanceSymbol>
        rowKey="code"
        size="small"
        pagination={false}
        dataSource={legend}
        columns={[
          { title: t('attendance.rule.symbolMeaning'), dataIndex: 'code', render: meaning },
          { title: t('attendance.rule.symbolDefault'), dataIndex: 'defaultSymbol', width: 120 },
          {
            title: t('attendance.rule.symbolOwn'),
            key: 'own',
            width: 160,
            render: (_: unknown, item: AttendanceSymbol) => (
              <Form.Item name={['symbols', item.code]} noStyle rules={[{ max: 5 }]}>
                <Input
                  maxLength={5}
                  placeholder={item.defaultSymbol}
                  aria-label={t('attendance.rule.symbolFor', { code: meaning(item.code) })}
                />
              </Form.Item>
            ),
          },
        ]}
      />
    </Card>
  );
}

/** "Tính thử" result: the month under the rule entered; the draft is untouched (AC21). */
function PreviewResult({ sheet, label }: { sheet: Timesheet; label: string }): ReactElement {
  const { t } = useTranslation();
  return (
    <section className="mt-6" aria-label={t('attendance.rule.previewResult')}>
      <Space className="mb-3">
        <StatusTag status={sheet.status} />
        <span>{t('attendance.rule.previewHint', { month: label })}</span>
      </Space>
      <TimesheetGrid sheet={sheet} />
      <SymbolLegend legend={sheet.legend} />
    </section>
  );
}

function RuleForm({
  companyId,
  rule,
  canManage,
}: {
  companyId: string;
  rule: AttendanceRule;
  canManage: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<RuleValues>();
  const save = useSaveAttendanceRule();
  const preview = usePreviewTimesheet();
  const [month, setMonth] = useState<Dayjs>(() => dayjs().subtract(1, 'month'));

  const saved = (): void => {
    notify.success('attendance.rule.saved');
  };
  const submit = (values: RuleValues): void => {
    if (!save.isPending) {
      save.mutate({ companyId, body: toRequest(values, rule.version) }, { onSuccess: saved });
    }
  };
  const tryRule = (): void => {
    void form.validateFields().then((values) => {
      const body = toRequest(values, rule.version);
      preview.mutate({ companyId, month: month.format('YYYY-MM'), body });
    });
  };

  return (
    <>
      <ErrorAlert error={save.error ?? preview.error} />
      <Form<RuleValues>
        form={form}
        layout="vertical"
        initialValues={toValues(rule)}
        onFinish={submit}
      >
        <LateCard form={form} />
        <StandardCard form={form} />
        <OvertimeCard />
        <SymbolsCard legend={rule.legend} />
        <Space wrap>
          {canManage && (
            <Button type="primary" htmlType="submit" loading={save.isPending}>
              {t('attendance.rule.save')}
            </Button>
          )}
          <MonthPicker value={month} onChange={setMonth} />
          <Button loading={preview.isPending} onClick={tryRule}>
            {t('attendance.rule.preview')}
          </Button>
        </Space>
      </Form>
      {preview.data && <PreviewResult sheet={preview.data} label={month.format('MM/YYYY')} />}
    </>
  );
}

/**
 * "Quy tắc tính công" (TASK-036 §3 B): lateness buckets, standard days, overtime rates, symbols, and "Tính thử"
 * (AC21).
 */
export function RuleTab({
  companyId,
  canManage,
}: {
  companyId: string;
  canManage: boolean;
}): ReactElement {
  const rule = useAttendanceRule(companyId);
  if (rule.isLoading) {
    return <Spin />;
  }
  if (!rule.data) {
    return <ErrorAlert error={rule.error} />;
  }
  return (
    <RuleForm
      key={String(rule.data.version)}
      companyId={companyId}
      rule={rule.data}
      canManage={canManage}
    />
  );
}
