import { DatePicker, Form, Input, Modal, Radio, Select } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT, toIsoDate } from '../../../shared/ui/dates';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { useNotify } from '../../../shared/ui/useNotify';
import type { Unit } from '../../organization';
import {
  useAssetAction,
  type Asset,
  type AssetAction,
  type AssetCondition,
  type AssetStatusChange,
} from '../api/useAssets';
import { ErrorAlert } from './ErrorAlert';

export type AssetActionKind = AssetAction['kind'];
type Target = 'employee' | 'location';

interface Props {
  kind: AssetActionKind;
  asset: Asset;
  units: readonly Unit[];
  /** Whether the caller may dispose (ASSETS:DELETE). */
  canDispose: boolean;
  onClose: () => void;
}

interface Values {
  employeeId?: string | null;
  unitId?: string;
  locationNote?: string;
  condition?: AssetCondition;
  change?: AssetStatusChange;
  date: Dayjs;
  note?: string;
}

/** The status changes BR-31 allows from the current status (assign and return have their own action). */
export function allowedChanges(asset: Asset, canDispose: boolean): AssetStatusChange[] {
  const dispose: AssetStatusChange[] = canDispose ? ['DISPOSE'] : [];
  if (asset.status === 'IN_STOCK') {
    return ['MARK_BROKEN', 'MARK_LOST', ...dispose];
  }
  if (asset.status === 'BROKEN') {
    return ['REPAIRED', ...dispose];
  }
  return [];
}

const TITLES: Record<AssetActionKind, string> = {
  assign: 'asset.assign.title',
  return: 'asset.takeBack.title',
  status: 'asset.statusChange.title',
};
const DONE: Record<AssetActionKind, string> = {
  assign: 'asset.done.assigned',
  return: 'asset.done.returned',
  status: 'asset.done.statusChanged',
};

const blank = (v: string | undefined): string | null => (v?.trim() ? v.trim() : null);

function buildAction(kind: AssetActionKind, target: Target, values: Values): AssetAction {
  const note = blank(values.note);
  const date = toIsoDate(values.date) ?? '';
  if (kind === 'return') {
    return { kind, body: { condition: values.condition ?? 'GOOD', date, note } };
  }
  if (kind === 'status') {
    return { kind, body: { change: values.change ?? 'MARK_BROKEN', date, note } };
  }
  return target === 'employee'
    ? { kind, body: { employeeId: values.employeeId ?? null, date, note } }
    : {
        kind,
        body: {
          unitId: values.unitId ?? null,
          locationNote: blank(values.locationNote),
          date,
          note,
        },
      };
}

function AssignFields(props: {
  companyId: string;
  units: readonly Unit[];
  target: Target;
  onTarget: (target: Target) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item>
        <Radio.Group
          value={props.target}
          onChange={(e) => {
            props.onTarget(e.target.value as Target);
          }}
          options={[
            { value: 'employee', label: t('asset.assign.toEmployee') },
            { value: 'location', label: t('asset.assign.toLocation') },
          ]}
        />
      </Form.Item>
      {props.target === 'employee' ? (
        <Form.Item
          name="employeeId"
          label={t('asset.assign.employee')}
          rules={[{ required: true }]}
        >
          <EmployeeSelect companyId={props.companyId} />
        </Form.Item>
      ) : (
        <>
          <Form.Item name="unitId" label={t('asset.assign.unit')} rules={[{ required: true }]}>
            <Select
              showSearch={{ optionFilterProp: 'label' }}
              options={props.units.map((u) => ({ value: u.id, label: u.name }))}
            />
          </Form.Item>
          <Form.Item
            name="locationNote"
            label={t('asset.assign.locationNote')}
            rules={[{ max: 200 }]}
          >
            <Input maxLength={200} />
          </Form.Item>
        </>
      )}
    </>
  );
}

function ActionFields(props: {
  kind: AssetActionKind;
  asset: Asset;
  units: readonly Unit[];
  canDispose: boolean;
  target: Target;
  onTarget: (target: Target) => void;
}): ReactElement {
  const { t } = useTranslation();
  if (props.kind === 'assign') {
    return (
      <AssignFields
        companyId={props.asset.companyId}
        units={props.units}
        target={props.target}
        onTarget={props.onTarget}
      />
    );
  }
  if (props.kind === 'return') {
    return (
      <Form.Item
        name="condition"
        label={t('asset.takeBack.condition')}
        rules={[{ required: true }]}
      >
        <Radio.Group
          options={(['GOOD', 'BROKEN', 'LOST'] as const).map((c) => ({
            value: c,
            label: t(`asset.condition.${c}`),
          }))}
        />
      </Form.Item>
    );
  }
  return (
    <Form.Item name="change" label={t('asset.statusChange.change')} rules={[{ required: true }]}>
      <Select
        options={allowedChanges(props.asset, props.canDispose).map((c) => ({
          value: c,
          label: t(`asset.change.${c}`),
        }))}
      />
    </Form.Item>
  );
}

/** Assign or place, take back, or change the status of one asset; every action is logged on the server. */
export function AssetActionModal(props: Props): ReactElement {
  const { kind, asset, onClose } = props;
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<Values>();
  const [target, setTarget] = useState<Target>('employee');
  const action = useAssetAction(asset.id);

  const submit = (values: Values): void => {
    void action
      .mutateAsync(buildAction(kind, target, values))
      .then(() => {
        notify.success(DONE[kind]);
        onClose();
      })
      .catch(() => undefined);
  };

  return (
    <Modal
      open
      title={`${t(TITLES[kind])} · ${asset.code}`}
      okText={t('asset.form.save')}
      cancelText={t('asset.form.cancel')}
      confirmLoading={action.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
    >
      <ErrorAlert error={action.error} />
      <Form
        form={form}
        layout="vertical"
        initialValues={{ date: dayjs(), condition: 'GOOD' }}
        onFinish={submit}
      >
        <ActionFields {...props} target={target} onTarget={setTarget} />
        <Form.Item name="date" label={t('asset.detail.date')} rules={[{ required: true }]}>
          <DatePicker className="w-full" format={DATE_FORMAT} />
        </Form.Item>
        <Form.Item name="note" label={t('asset.assign.note')} rules={[{ max: 500 }]}>
          <Input.TextArea rows={2} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  );
}
