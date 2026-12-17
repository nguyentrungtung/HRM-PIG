import { UploadOutlined } from '@ant-design/icons';
import {
  Alert,
  Button,
  Form,
  Input,
  Modal,
  Radio,
  Select,
  Space,
  Table,
  Tag,
  Typography,
  type FormInstance,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useRef, useState, type ChangeEvent, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import { richTextMax } from '../../../shared/ui/formRules';
import { RichTextInput } from '../../../shared/ui/RichTextInput';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useUnits, type Unit } from '../../organization';
import { useWorkingCompany } from '../../workspace';
import {
  MAX_ANNOUNCEMENT_BYTES,
  MAX_ANNOUNCEMENT_FILES,
  notificationErrorKey,
  useAnnouncements,
  usePublishAnnouncement,
  useUploadAnnouncementAttachment,
  type AnnouncementAttachment,
  type AnnouncementItem,
} from '../api/useNotificationApi';

interface PublishValues {
  title: string;
  targetType: 'COMPANY' | 'UNIT';
  targetUnitId?: string;
  content: string;
}

function fileRuleError(file: File, count: number): string | null {
  if (count >= MAX_ANNOUNCEMENT_FILES) return 'notification.errors.tooManyAttachments';
  if (file.size > MAX_ANNOUNCEMENT_BYTES) return 'notification.errors.fileTooLarge';
  return null;
}

function useAttachmentUpload(
  companyId: string,
  files: AnnouncementAttachment[],
  onChange: (n: AnnouncementAttachment[]) => void,
) {
  const { t } = useTranslation();
  const notify = useNotify();
  const upload = useUploadAnnouncementAttachment(companyId);
  const onFile = async (e: ChangeEvent<HTMLInputElement>): Promise<void> => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    const ruleErr = fileRuleError(file, files.length);
    if (ruleErr) {
      notify.error(t(ruleErr));
      return;
    }
    try {
      onChange([...files, await upload.mutateAsync(file)]);
    } catch (err) {
      notify.error(t(notificationErrorKey(err as Error)));
    }
  };
  return { onFile, pending: upload.isPending };
}

function AttachmentPicker({
  companyId,
  files,
  onChange,
}: {
  companyId: string;
  files: AnnouncementAttachment[];
  onChange: (n: AnnouncementAttachment[]) => void;
}): ReactElement {
  const { t } = useTranslation();
  const ref = useRef<HTMLInputElement | null>(null);
  const { onFile, pending } = useAttachmentUpload(companyId, files, onChange);

  return (
    <div>
      <input
        ref={ref}
        type="file"
        className="hidden"
        data-testid="announcement-file-input"
        onChange={(e) => {
          void onFile(e);
        }}
      />
      <Space wrap>
        <Button
          icon={<UploadOutlined />}
          loading={pending}
          onClick={() => {
            ref.current?.click();
          }}
        >
          {t('notification.announcements.uploadFile')}
        </Button>
        {files.map((f) => (
          <Tag
            key={f.attachmentId}
            closable
            onClose={() => {
              onChange(files.filter((x) => x.attachmentId !== f.attachmentId));
            }}
          >
            {f.originalName}
          </Tag>
        ))}
      </Space>
    </div>
  );
}

function PublishFields({
  form,
  units,
}: {
  form: FormInstance<PublishValues>;
  units: Unit[];
}): ReactElement {
  const { t } = useTranslation();
  const targetType = Form.useWatch('targetType', form);
  return (
    <>
      <Form.Item
        label={t('notification.table.title')}
        name="title"
        rules={[{ required: true, whitespace: true, max: 200, message: t('workflow.required') }]}
      >
        <Input />
      </Form.Item>
      <Form.Item label={t('notification.announcements.scope')} name="targetType">
        <Radio.Group>
          <Radio value="COMPANY">{t('notification.announcements.companyWide')}</Radio>
          <Radio value="UNIT">{t('notification.announcements.unitSubtree')}</Radio>
        </Radio.Group>
      </Form.Item>
      {targetType === 'UNIT' && (
        <Form.Item
          label={t('notification.announcements.targetUnit')}
          name="targetUnitId"
          rules={[{ required: true, message: t('workflow.required') }]}
        >
          <Select options={units.map((u) => ({ value: u.id, label: u.name }))} />
        </Form.Item>
      )}
      <Form.Item
        label={t('notification.announcements.content')}
        name="content"
        rules={[{ required: true, message: t('workflow.required') }, richTextMax(5000, t)]}
      >
        <RichTextInput max={5000} ariaLabel={t('notification.announcements.content')} />
      </Form.Item>
    </>
  );
}

function usePublishSubmit(companyId: string, files: AnnouncementAttachment[], onClose: () => void) {
  const { t } = useTranslation();
  const notify = useNotify();
  const publish = usePublishAnnouncement(companyId);
  const submit = (v: PublishValues): void => {
    void publish
      .mutateAsync({
        title: v.title,
        content: v.content,
        targetType: v.targetType,
        targetUnitId: v.targetType === 'UNIT' ? (v.targetUnitId ?? null) : null,
        attachmentIds: files.map((f) => f.attachmentId),
      })
      .then(
        () => {
          notify.success(t('notification.announcements.published'));
          onClose();
        },
        () => undefined,
      );
  };
  return { submit, pending: publish.isPending, error: publish.error };
}

function PublishModal({
  companyId,
  onClose,
}: {
  companyId: string;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const units = useUnits(companyId);
  const [files, setFiles] = useState<AnnouncementAttachment[]>([]);
  const [form] = Form.useForm<PublishValues>();
  const { submit, pending, error } = usePublishSubmit(companyId, files, onClose);

  return (
    <Modal
      open
      title={t('notification.announcements.create')}
      okText={t('notification.announcements.publish')}
      cancelText={t('workflow.cancel')}
      confirmLoading={pending}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
      width={640}
    >
      {error && (
        <Alert type="error" showIcon className="mb-3" title={t(notificationErrorKey(error))} />
      )}
      <Form
        form={form}
        layout="vertical"
        initialValues={{ targetType: 'COMPANY' }}
        onFinish={submit}
      >
        <PublishFields form={form} units={units.data ?? []} />
        <Form.Item label={t('notification.announcements.attachments')}>
          <AttachmentPicker companyId={companyId} files={files} onChange={setFiles} />
        </Form.Item>
      </Form>
    </Modal>
  );
}

function buildColumns(t: TFunction, canCreate: boolean): ColumnsType<AnnouncementItem> {
  return [
    {
      title: t('notification.table.title'),
      render: (_, r) => <Link to={paths.announcement(r.id)}>{r.title}</Link>,
    },
    {
      title: t('notification.announcements.scope'),
      render: (_, r) =>
        r.targetType === 'UNIT'
          ? (r.targetUnitName ?? t('notification.announcements.unitSubtree'))
          : t('notification.announcements.companyWide'),
    },
    { title: t('notification.announcements.author'), dataIndex: 'authorName' },
    {
      title: t('notification.table.time'),
      dataIndex: 'publishedAt',
      render: (v: string) => v.slice(0, 10),
    },
    canCreate
      ? {
          title: t('notification.announcements.readStats'),
          render: (_, r) => `${String(r.readCount)}/${String(r.recipientCount)}`,
        }
      : {
          title: t('notification.table.status'),
          render: (_, r) => (
            <Tag color={r.readAt ? undefined : 'blue'}>
              {t(r.readAt ? 'notification.read' : 'notification.unread')}
            </Tag>
          ),
        },
  ];
}

export function AnnouncementsPage(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const { companyId } = useWorkingCompany();
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);
  const list = useAnnouncements(companyId, page, 20);
  const canCreate = can(me.data, companyId, 'ANNOUNCEMENTS:CREATE');

  return (
    <section>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
        <Typography.Title level={3} className="!mb-0">
          {t('notification.nav.announcements')}
        </Typography.Title>
        {canCreate && (
          <Button
            type="primary"
            disabled={!companyId}
            onClick={() => {
              setCreating(true);
            }}
          >
            {t('notification.announcements.create')}
          </Button>
        )}
      </div>
      {list.error && (
        <Alert type="error" showIcon className="mb-3" title={t(notificationErrorKey(list.error))} />
      )}
      <Table<AnnouncementItem>
        rowKey="id"
        loading={list.isLoading}
        columns={buildColumns(t, canCreate)}
        dataSource={list.data?.content ?? []}
        locale={{ emptyText: t('notification.announcements.empty') }}
        pagination={{
          current: page + 1,
          pageSize: 20,
          total: list.data?.totalElements ?? 0,
          onChange: (p) => {
            setPage(p - 1);
          },
        }}
      />
      {creating && companyId && (
        <PublishModal
          companyId={companyId}
          onClose={() => {
            setCreating(false);
          }}
        />
      )}
    </section>
  );
}
