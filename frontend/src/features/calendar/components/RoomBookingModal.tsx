import {
  Alert,
  Button,
  DatePicker,
  Form,
  Input,
  Modal,
  Select,
  Space,
  type FormInstance,
} from 'antd';
import type { Dayjs } from 'dayjs';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT, fromIsoDate, toIsoDate } from '../../../shared/ui/dates';
import { useCalendarEmployees } from '../api/useCalendarApi';
import {
  bookingSuggestions,
  meetingRoomErrorKey,
  type MeetingRoom,
  type RoomBooking,
  type RoomBookingRequest,
} from '../api/useMeetingRoomApi';
import { vnDateKey } from './calendarUtils';
import { isBookableDay, TIME_OPTIONS, vnInstant, vnTime } from './roomTime';

/** Initial values of a new booking picked on the grid. */
export interface BookingDraft {
  roomId?: string;
  date: string;
  start?: string;
}

interface RoomBookingModalProps {
  open: boolean;
  companyId: string | undefined;
  rooms: readonly MeetingRoom[];
  draft: BookingDraft;
  editing: RoomBooking | null;
  pending: boolean;
  submitError: Error | null;
  onCancel: () => void;
  onSubmit: (body: RoomBookingRequest) => void;
}

interface FormValues {
  title: string;
  roomId: string;
  date: Dayjs;
  start: string;
  end: string;
  attendeeEmployeeIds: string[];
  description?: string;
}

const TIME_SELECT = TIME_OPTIONS.map((v) => ({ label: v, value: v }));

function plusHour(time: string | undefined): string | undefined {
  if (!time) {
    return undefined;
  }
  const idx = TIME_OPTIONS.indexOf(time);
  return TIME_OPTIONS[Math.min(idx + 4, TIME_OPTIONS.length - 1)];
}

function initialValues(draft: BookingDraft, editing: RoomBooking | null): Partial<FormValues> {
  if (editing) {
    return {
      title: editing.title,
      roomId: editing.roomId,
      date: fromIsoDate(vnDateKey(editing.startAt)),
      start: vnTime(editing.startAt),
      end: vnTime(editing.endAt),
      attendeeEmployeeIds: editing.attendees.map((a) => a.id),
      description: editing.description ?? undefined,
    };
  }
  return {
    roomId: draft.roomId,
    date: fromIsoDate(draft.date),
    start: draft.start,
    end: plusHour(draft.start),
    attendeeEmployeeIds: [],
  };
}

function toRequest(
  values: FormValues,
  fallbackDate: string,
  editing: RoomBooking | null,
): RoomBookingRequest {
  const date = toIsoDate(values.date) ?? fallbackDate;
  const description = values.description?.trim() ?? '';
  return {
    roomId: values.roomId,
    title: values.title.trim(),
    description: description.length > 0 ? description : null,
    startAt: vnInstant(date, values.start),
    endAt: vnInstant(date, values.end),
    attendeeEmployeeIds: values.attendeeEmployeeIds,
    version: editing?.version ?? null,
  };
}

function SubmitErrorAlert({
  error,
  form,
}: {
  error: Error;
  form: FormInstance<FormValues>;
}): ReactElement {
  const { t } = useTranslation();
  const suggestions = bookingSuggestions(error);
  return (
    <Alert
      className="mb-3"
      type="error"
      showIcon
      title={t(meetingRoomErrorKey(error))}
      description={
        suggestions.length > 0 ? (
          <Space wrap>
            <span>{t('meetingRoom.suggestions')}</span>
            {suggestions.map((s) => (
              <Button
                key={s.startAt}
                size="small"
                onClick={() => {
                  form.setFieldsValue({ start: vnTime(s.startAt), end: vnTime(s.endAt) });
                }}
              >
                {`${vnTime(s.startAt)}–${vnTime(s.endAt)}`}
              </Button>
            ))}
          </Space>
        ) : undefined
      }
    />
  );
}

function TimeFields(): ReactElement {
  const { t } = useTranslation();
  return (
    <Space.Compact block>
      <Form.Item
        name="date"
        label={t('meetingRoom.fields.date')}
        rules={[{ required: true }]}
        className="w-1/2"
      >
        <DatePicker
          format={DATE_FORMAT}
          className="w-full"
          disabledDate={(d) => !isBookableDay(d.format('YYYY-MM-DD'))}
        />
      </Form.Item>
      <Form.Item
        name="start"
        label={t('meetingRoom.fields.start')}
        rules={[{ required: true }]}
        className="w-1/4"
      >
        <Select options={TIME_SELECT} />
      </Form.Item>
      <Form.Item
        name="end"
        label={t('meetingRoom.fields.end')}
        dependencies={['start']}
        className="w-1/4"
        rules={[
          { required: true },
          ({ getFieldValue }) => ({
            validator: (_, value?: string) =>
              !value || value > String(getFieldValue('start'))
                ? Promise.resolve()
                : Promise.reject(new Error(t('meetingRoom.validation.endAfterStart'))),
          }),
        ]}
      >
        <Select options={TIME_SELECT} />
      </Form.Item>
    </Space.Compact>
  );
}

function BookingFields({
  companyId,
  rooms,
  overCapacity,
}: {
  companyId: string | undefined;
  rooms: readonly MeetingRoom[];
  overCapacity: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const employees = useCalendarEmployees(companyId, true);
  return (
    <>
      <Form.Item
        name="title"
        label={t('meetingRoom.fields.title')}
        rules={[{ required: true, whitespace: true, message: t('meetingRoom.validation.title') }]}
      >
        <Input maxLength={200} />
      </Form.Item>
      <Form.Item
        name="roomId"
        label={t('meetingRoom.fields.room')}
        rules={[{ required: true, message: t('meetingRoom.validation.room') }]}
      >
        <Select
          options={rooms.map((r) => ({
            label: r.requiresApproval
              ? `${r.name} (${t('meetingRoom.fields.requiresApproval')})`
              : r.name,
            value: r.id,
          }))}
        />
      </Form.Item>
      <TimeFields />
      <Form.Item name="attendeeEmployeeIds" label={t('meetingRoom.fields.attendees')}>
        <Select
          mode="multiple"
          showSearch={{ optionFilterProp: 'label' }}
          loading={employees.isLoading}
          options={(employees.data ?? []).map((e) => ({
            label: `${e.fullName} (${e.code})`,
            value: e.id,
          }))}
        />
      </Form.Item>
      {overCapacity && (
        <Alert className="mb-3" type="warning" showIcon title={t('meetingRoom.overCapacity')} />
      )}
      <Form.Item name="description" label={t('meetingRoom.fields.description')}>
        <Input.TextArea maxLength={2000} rows={3} />
      </Form.Item>
    </>
  );
}

/** Booking form (US-40): 15-minute times, attendees, and free-slot suggestions on overlap. */
export function RoomBookingModal({
  open,
  companyId,
  rooms,
  draft,
  editing,
  pending,
  submitError,
  onCancel,
  onSubmit,
}: RoomBookingModalProps): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<FormValues>();
  const roomId = Form.useWatch('roomId', form);
  // Watched values are undefined until the field mounts, whatever the form type says.
  const invited = (Form.useWatch('attendeeEmployeeIds', form) as string[] | undefined) ?? [];
  const room = rooms.find((r) => r.id === roomId);
  const overCapacity = room !== undefined && invited.length + 1 > room.capacity;

  return (
    <Modal
      open={open}
      title={t(editing ? 'meetingRoom.actions.editBooking' : 'meetingRoom.actions.book')}
      okText={t('meetingRoom.actions.save')}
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
      <Form<FormValues>
        form={form}
        layout="vertical"
        initialValues={initialValues(draft, editing)}
        onFinish={(values) => {
          onSubmit(toRequest(values, draft.date, editing));
        }}
      >
        {submitError && <SubmitErrorAlert error={submitError} form={form} />}
        <BookingFields companyId={companyId} rooms={rooms} overCapacity={overCapacity} />
      </Form>
    </Modal>
  );
}
