import { Button, Form, Input, InputNumber, Skeleton, Tabs, Tag, type TabsProps } from 'antd';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { richTextMax } from '../../../shared/ui/formRules';
import { RichTextInput } from '../../../shared/ui/RichTextInput';
import { useParams } from 'react-router';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useChangeRequestType, useRequestType, type RequestType } from '../api/useRequestTypes';
import { ErrorAlert } from '../components/ErrorAlert';
import { FieldsEditor } from '../components/FieldsEditor';
import { RouteEditor } from '../components/RouteEditor';
import { RoutePreviewPanel } from '../components/RoutePreviewPanel';
import { toForm, toRequest, type TypeForm } from '../components/typeForm';

/** Most visible characters of a request type description (TASK-062). */
const DESCRIPTION_MAX = 500;

function Header({ type }: { type: RequestType }): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="flex flex-wrap items-center gap-2">
      <h1 className="text-xl font-semibold">{type.name}</h1>
      {type.templateCode && <Tag>{t('workflow.types.template')}</Tag>}
      <Tag color={type.status === 'ACTIVE' ? 'green' : undefined}>
        {t(`workflow.statuses.${type.status}`)}
      </Tag>
    </div>
  );
}

/** Name and description above the field list. */
function General({ editable }: { editable: boolean }): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        label={t('workflow.types.name')}
        name="name"
        rules={[{ required: true, whitespace: true, max: 100, message: t('workflow.required') }]}
      >
        <Input disabled={!editable} />
      </Form.Item>
      <Form.Item
        label={t('workflow.types.description')}
        name="description"
        tooltip={t('workflow.types.descriptionHint')}
        rules={[richTextMax(DESCRIPTION_MAX, t)]}
      >
        <RichTextInput
          max={DESCRIPTION_MAX}
          ariaLabel={t('workflow.types.description')}
          disabled={!editable}
        />
      </Form.Item>
      <Form.Item
        label={t('workflow.types.monthlyQuota')}
        name="monthlyQuota"
        tooltip={t('workflow.types.monthlyQuotaHint')}
      >
        <InputNumber min={1} max={100} precision={0} disabled={!editable} className="w-40" />
      </Form.Item>
    </>
  );
}

/** Fields and route are rendered up front so saving validates both tabs; the preview reads the saved type. */
function tabItems(
  t: TFunction,
  type: RequestType,
  editable: boolean,
  unsaved: boolean,
): TabsProps['items'] {
  return [
    {
      key: 'fields',
      label: t('workflow.type.tabs.fields'),
      forceRender: true,
      children: (
        <>
          <General editable={editable} />
          <FieldsEditor editable={editable} />
        </>
      ),
    },
    {
      key: 'route',
      label: t('workflow.type.tabs.route'),
      forceRender: true,
      children: <RouteEditor companyId={type.companyId} fields={type.fields} editable={editable} />,
    },
    {
      key: 'preview',
      label: t('workflow.type.tabs.preview'),
      children: <RoutePreviewPanel type={type} unsaved={unsaved} />,
    },
  ];
}

/**
 * The editor of one version of the type: remounted (fresh values) after every save. Changes apply only to requests sent
 * afterwards (TASK-026 assumption).
 */
function TypeEditor({ type, editable }: { type: RequestType; editable: boolean }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const change = useChangeRequestType();
  const [form] = Form.useForm<TypeForm>();
  const [unsaved, setUnsaved] = useState(false);
  return (
    <Form<TypeForm>
      form={form}
      component={false}
      layout="vertical"
      initialValues={toForm(type)}
      onValuesChange={() => {
        setUnsaved(true);
      }}
      onFinish={() => {
        const body = toRequest(form.getFieldsValue(true) as TypeForm, type.version);
        void change.mutateAsync({ kind: 'update', id: type.id, body }).then(
          () => {
            notify.success('workflow.type.done.update', { name: body.name });
          },
          () => undefined,
        );
      }}
    >
      <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
        <Header type={type} />
        {editable && (
          <Button
            type="primary"
            loading={change.isPending}
            onClick={() => {
              form.submit();
            }}
          >
            {t('workflow.save')}
          </Button>
        )}
      </div>
      <ErrorAlert error={change.error} />
      <Tabs items={tabItems(t, type, editable, unsaved)} />
    </Form>
  );
}

/** One request type (US-11, US-12): fields, approval route and a preview of who approves. */
export function RequestTypePage(): ReactElement {
  const { id } = useParams();
  const me = useMe();
  const type = useRequestType(id);
  if (type.error) {
    return <ErrorAlert error={type.error} />;
  }
  if (!type.data) {
    return <Skeleton active />;
  }
  const editable = can(me.data, type.data.companyId, 'REQUEST_TYPES:UPDATE');
  return (
    <section>
      <TypeEditor
        key={`${type.data.id}:${String(type.data.version)}`}
        type={type.data}
        editable={editable}
      />
    </section>
  );
}
