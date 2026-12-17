import { Alert, DatePicker, Form, Input, Modal, Radio, Select, Switch, TimePicker } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useEffect, useMemo, useRef, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT, TIME_FORMAT, fromIsoDate, toIsoDate } from '../../../shared/ui/dates';
import { useUnits } from '../../organization';
import {
  calendarErrorKey,
  useCalendarEmployees,
  type CalendarAudienceType,
  type CalendarEventDetail,
  type CalendarEventRequest,
  type CalendarEventScope,
  type RecurrenceRule,
} from '../api/useCalendarApi';
import { toVnIsoInstant, vnDateKey, vnTimeText, type DraftSlot } from './calendarUtils';

interface EventFormModalProps {
  open: boolean;
  companyId: string | undefined;
  initialSlot: DraftSlot;
  canCreateCompany: boolean;
  editing: CalendarEventDetail | null;
  pending: boolean;
  submitError: Error | null;
  onCancel: () => void;
  onSubmit: (body: CalendarEventRequest) => void;
}

interface FormValues {
  scope: CalendarEventScope;
  title: string;
  description?: string;
  location?: string;
  allDay: boolean;
  startDate: Dayjs;
  startTime: Dayjs;
  endDate: Dayjs;
  endTime: Dayjs;
  recurrenceRule: RecurrenceRule;
  recurrenceUntil?: Dayjs;
  remindMinutesBefore: number;
  audienceType: CalendarAudienceType;
  unitIds?: string[];
  employeeIds?: string[];
}

const NO_REMINDER = -1;

function editInitialValues(editing: CalendarEventDetail): FormValues {
  const startKey = vnDateKey(editing.startAt);
  const endKey = vnDateKey(editing.endAt);
  return {
    scope: editing.scope,
    title: editing.title,
    description: editing.description ?? '',
    location: editing.location ?? '',
    allDay: editing.allDay,
    startDate: dayjs(startKey),
    startTime: dayjs(`${startKey}T${vnTimeText(editing.startAt)}:00`),
    endDate: dayjs(endKey),
    endTime: dayjs(`${endKey}T${vnTimeText(editing.endAt)}:00`),
    recurrenceRule: editing.recurrenceRule,
    recurrenceUntil: fromIsoDate(editing.recurrenceUntil),
    remindMinutesBefore: editing.remindMinutesBefore ?? NO_REMINDER,
    audienceType: editing.audienceType,
    unitIds: editing.units.map((u) => u.id),
    employeeIds: editing.employees.map((e) => e.id),
  };
}

function defaultInitialValues(slot: DraftSlot): FormValues {
  const baseDay = slot.date.startOf('day');
  const startHour = slot.startHour ?? 9;
  const endTime =
    startHour >= 23 ? baseDay.hour(23).minute(59) : baseDay.hour(startHour + 1).minute(0);
  return {
    scope: 'PERSONAL',
    title: '',
    description: '',
    location: '',
    allDay: slot.allDay ?? false,
    startDate: baseDay,
    startTime: baseDay.hour(startHour).minute(0),
    endDate: baseDay,
    endTime,
    recurrenceRule: 'NONE',
    recurrenceUntil: undefined,
    remindMinutesBefore: 15,
    audienceType: 'COMPANY',
    unitIds: [],
    employeeIds: [],
  };
}

function optionalText(value?: string): string | null {
  const trimmed = value?.trim();
  return trimmed && trimmed.length > 0 ? trimmed : null;
}

function validateTimes(values: FormValues, startAt: string, endAt: string): string | undefined {
  if (new Date(endAt).getTime() < new Date(startAt).getTime()) {
    return 'calendar.validation.endBeforeStart';
  }
  const hasUntil = values.recurrenceRule !== 'NONE' && values.recurrenceUntil !== undefined;
  if (hasUntil && values.recurrenceUntil?.isBefore(values.startDate, 'day')) {
    return 'calendar.validation.untilBeforeStart';
  }
  return undefined;
}

function resolveAudience(values: FormValues): {
  audienceType: CalendarAudienceType;
  unitIds: string[];
  employeeIds: string[];
  errorKey?: string;
} {
  const audienceType: CalendarAudienceType =
    values.scope === 'PERSONAL' ? 'SELF' : values.audienceType;
  if (audienceType !== 'TARGETED') {
    return { audienceType, unitIds: [], employeeIds: [] };
  }
  const unitIds = values.unitIds ?? [];
  const employeeIds = values.employeeIds ?? [];
  if (unitIds.length === 0 && employeeIds.length === 0) {
    return {
      audienceType,
      unitIds,
      employeeIds,
      errorKey: 'calendar.validation.audienceRequired',
    };
  }
  return { audienceType, unitIds, employeeIds };
}

function buildPayload(
  values: FormValues,
  editing: CalendarEventDetail | null,
): { payload?: CalendarEventRequest; errorKey?: string } {
  const startAt = toVnIsoInstant(
    values.startDate,
    values.allDay ? values.startDate.startOf('day') : values.startTime,
    false,
  );
  const endAt = toVnIsoInstant(values.endDate, values.endTime, values.allDay);
  const timeError = validateTimes(values, startAt, endAt);
  if (timeError) {
    return { errorKey: timeError };
  }
  const audience = resolveAudience(values);
  if (audience.errorKey) {
    return { errorKey: audience.errorKey };
  }
  const recurrenceUntil =
    values.recurrenceRule === 'NONE' ? null : (toIsoDate(values.recurrenceUntil) ?? null);
  return {
    payload: {
      scope: values.scope,
      title: values.title.trim(),
      description: optionalText(values.description),
      location: optionalText(values.location),
      startAt,
      endAt,
      allDay: values.allDay,
      recurrenceRule: values.recurrenceRule,
      recurrenceUntil,
      remindMinutesBefore:
        values.remindMinutesBefore === NO_REMINDER ? null : values.remindMinutesBefore,
      audienceType: audience.audienceType,
      unitIds: audience.unitIds,
      employeeIds: audience.employeeIds,
      version: editing ? editing.version : null,
    },
  };
}

function DateRangeFields({ allDay }: { allDay: boolean }): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
      <Form.Item name="startDate" label={t('calendar.fields.startAt')}>
        <DatePicker className="w-full" format={DATE_FORMAT} allowClear={false} />
      </Form.Item>
      {!allDay && (
        <Form.Item name="startTime" label=" ">
          <TimePicker className="w-full" format={TIME_FORMAT} allowClear={false} />
        </Form.Item>
      )}
      <Form.Item name="endDate" label={t('calendar.fields.endAt')}>
        <DatePicker className="w-full" format={DATE_FORMAT} allowClear={false} />
      </Form.Item>
      {!allDay && (
        <Form.Item name="endTime" label=" ">
          <TimePicker className="w-full" format={TIME_FORMAT} allowClear={false} />
        </Form.Item>
      )}
    </div>
  );
}

function RecurrenceAndReminderFields({
  recurrenceRule,
}: {
  recurrenceRule: RecurrenceRule;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <Form.Item name="recurrenceRule" label={t('calendar.fields.recurrence')}>
          <Select
            options={[
              { label: t('calendar.recurrence.NONE'), value: 'NONE' },
              { label: t('calendar.recurrence.DAILY'), value: 'DAILY' },
              { label: t('calendar.recurrence.WEEKLY'), value: 'WEEKLY' },
              { label: t('calendar.recurrence.MONTHLY'), value: 'MONTHLY' },
              { label: t('calendar.recurrence.YEARLY'), value: 'YEARLY' },
            ]}
          />
        </Form.Item>
        <Form.Item name="remindMinutesBefore" label={t('calendar.fields.remindMinutesBefore')}>
          <Select
            options={[
              { label: t('calendar.reminderOptions.none'), value: NO_REMINDER },
              { label: t('calendar.reminderOptions.atStart'), value: 0 },
              { label: t('calendar.reminderOptions.m5'), value: 5 },
              { label: t('calendar.reminderOptions.m15'), value: 15 },
              { label: t('calendar.reminderOptions.m30'), value: 30 },
              { label: t('calendar.reminderOptions.h1'), value: 60 },
              { label: t('calendar.reminderOptions.d1'), value: 1440 },
            ]}
          />
        </Form.Item>
      </div>
      {recurrenceRule !== 'NONE' && (
        <Form.Item name="recurrenceUntil" label={t('calendar.fields.recurrenceUntil')}>
          <DatePicker className="w-full" format={DATE_FORMAT} />
        </Form.Item>
      )}
    </>
  );
}

function AudienceFields({
  companyId,
  audienceType,
}: {
  companyId: string | undefined;
  audienceType: CalendarAudienceType;
}): ReactElement {
  const { t } = useTranslation();
  const loadInvitees = audienceType === 'TARGETED';
  const units = useUnits(loadInvitees ? companyId : undefined);
  const employees = useCalendarEmployees(companyId, loadInvitees);

  return (
    <>
      <Form.Item name="audienceType" label={t('calendar.fields.audienceType')}>
        <Radio.Group
          options={[
            { label: t('calendar.fields.audienceCompany'), value: 'COMPANY' },
            { label: t('calendar.fields.audienceTargeted'), value: 'TARGETED' },
          ]}
        />
      </Form.Item>
      {audienceType === 'TARGETED' && (
        <>
          <Form.Item name="unitIds" label={t('calendar.fields.units')}>
            <Select
              mode="multiple"
              loading={units.isLoading}
              options={(units.data ?? []).map((u) => ({ label: u.name, value: u.id }))}
            />
          </Form.Item>
          <Form.Item name="employeeIds" label={t('calendar.fields.employees')}>
            <Select
              mode="multiple"
              loading={employees.isLoading}
              options={(employees.data ?? []).map((e) => ({
                label: `${e.fullName} (${e.code})`,
                value: e.id,
              }))}
            />
          </Form.Item>
        </>
      )}
    </>
  );
}

function ScopeField({ showSelector }: { showSelector: boolean }): ReactElement {
  const { t } = useTranslation();
  if (!showSelector) {
    return (
      <Form.Item name="scope" hidden>
        <Input />
      </Form.Item>
    );
  }
  return (
    <Form.Item name="scope" label={t('calendar.fields.scope')}>
      <Radio.Group
        options={[
          { label: t('calendar.fields.scopePersonal'), value: 'PERSONAL' },
          { label: t('calendar.fields.scopeCompany'), value: 'COMPANY' },
        ]}
      />
    </Form.Item>
  );
}

function CoreEventFields({
  allDay,
  recurrenceRule,
}: {
  allDay: boolean;
  recurrenceRule: RecurrenceRule;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="title"
        label={t('calendar.fields.title')}
        rules={[
          { required: true, whitespace: true, message: t('calendar.validation.titleRequired') },
        ]}
      >
        <Input maxLength={200} />
      </Form.Item>
      <Form.Item name="allDay" label={t('calendar.fields.allDay')} valuePropName="checked">
        <Switch />
      </Form.Item>
      <DateRangeFields allDay={allDay} />
      <RecurrenceAndReminderFields recurrenceRule={recurrenceRule} />
      <Form.Item name="location" label={t('calendar.fields.location')}>
        <Input maxLength={200} />
      </Form.Item>
      <Form.Item name="description" label={t('calendar.fields.description')}>
        <Input.TextArea rows={2} maxLength={2000} />
      </Form.Item>
    </>
  );
}

function useSyncFormValues(
  form: ReturnType<typeof Form.useForm<FormValues>>[0],
  formKey: string,
  initialValues: FormValues,
): void {
  const syncedKeyRef = useRef<string | null>(null);
  useEffect(() => {
    if (syncedKeyRef.current === formKey) {
      return;
    }
    syncedKeyRef.current = formKey;
    form.resetFields();
    form.setFieldsValue(initialValues);
  }, [form, formKey, initialValues]);
}

function EventFormBody({
  formKey,
  companyId,
  initialSlot,
  canCreateCompany,
  editing,
  submitError,
  form,
  onSubmit,
}: {
  formKey: string;
  companyId: string | undefined;
  initialSlot: DraftSlot;
  canCreateCompany: boolean;
  editing: CalendarEventDetail | null;
  submitError: Error | null;
  form: ReturnType<typeof Form.useForm<FormValues>>[0];
  onSubmit: (body: CalendarEventRequest) => void;
}): ReactElement {
  const { t } = useTranslation();
  const [validationMsg, setValidationMsg] = useState<string | null>(null);
  const initialValues = useMemo(
    () => (editing ? editInitialValues(editing) : defaultInitialValues(initialSlot)),
    [editing, initialSlot],
  );
  useSyncFormValues(form, formKey, initialValues);
  const scope = Form.useWatch('scope', form);
  const allDay = Form.useWatch('allDay', form);
  const recurrenceRule = Form.useWatch('recurrenceRule', form);
  const audienceType = Form.useWatch('audienceType', form);
  const errorMessage = validationMsg ?? (submitError ? t(calendarErrorKey(submitError)) : null);

  const handleFinish = (values: FormValues): void => {
    const result = buildPayload(values, editing);
    if (result.errorKey) {
      setValidationMsg(t(result.errorKey));
      return;
    }
    setValidationMsg(null);
    if (result.payload) {
      onSubmit(result.payload);
    }
  };

  return (
    <>
      {errorMessage && <Alert type="error" showIcon className="mb-3" title={errorMessage} />}
      <Form<FormValues>
        form={form}
        layout="vertical"
        initialValues={initialValues}
        onFinish={handleFinish}
      >
        <ScopeField showSelector={canCreateCompany && !editing} />
        <CoreEventFields allDay={allDay} recurrenceRule={recurrenceRule} />
        {scope === 'COMPANY' && (
          <AudienceFields companyId={companyId} audienceType={audienceType} />
        )}
      </Form>
    </>
  );
}

function draftSlotKey(slot: DraftSlot): string {
  const hour = slot.startHour !== undefined ? String(slot.startHour) : 'd';
  const allDay = slot.allDay ? '1' : '0';
  return `new-${slot.date.format('YYYY-MM-DD')}-${hour}-${allDay}`;
}

export function EventFormModal({
  open,
  companyId,
  initialSlot,
  canCreateCompany,
  editing,
  pending,
  submitError,
  onCancel,
  onSubmit,
}: EventFormModalProps): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<FormValues>();

  const formKey = editing ? `${editing.id}:${String(editing.version)}` : draftSlotKey(initialSlot);

  return (
    <Modal
      open={open}
      title={t(editing ? 'calendar.actions.edit' : 'calendar.actions.create')}
      okText={t('calendar.actions.save')}
      cancelText={t('common.cancel')}
      confirmLoading={pending}
      okButtonProps={{ disabled: pending }}
      onCancel={onCancel}
      onOk={() => {
        if (!pending) {
          form.submit();
        }
      }}
      destroyOnHidden
    >
      {open && (
        <EventFormBody
          key={formKey}
          formKey={formKey}
          companyId={companyId}
          initialSlot={initialSlot}
          canCreateCompany={canCreateCompany}
          editing={editing}
          submitError={submitError}
          form={form}
          onSubmit={onSubmit}
        />
      )}
    </Modal>
  );
}
