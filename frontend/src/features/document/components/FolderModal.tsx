import { Form, Input, Modal, Select } from 'antd';
import { useEffect, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { type FolderTree, useSaveFolder } from '../api/useLibrary';
import { ErrorAlert } from './ErrorAlert';

interface Props {
  open: boolean;
  companyId: string | undefined;
  editing: FolderTree | null;
  defaultParentId?: string;
  folders: FolderTree[];
  onClose: () => void;
  onSaved: () => void;
}

function flattenFolders(
  nodes: FolderTree[],
  excludeId?: string,
  prefix = '',
): { label: string; value: string }[] {
  const out: { label: string; value: string }[] = [];
  for (const node of nodes) {
    if (node.id === excludeId) {
      continue;
    }
    const label = prefix ? `${prefix} / ${node.name}` : node.name;
    out.push({ label, value: node.id });
    if (node.children.length > 0) {
      out.push(...flattenFolders(node.children, excludeId, label));
    }
  }
  return out;
}

function FolderFormFields({
  folders,
  editingId,
}: {
  folders: FolderTree[];
  editingId?: string;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="name"
        label={t('document.library.folderName')}
        rules={[{ required: true, whitespace: true }, { max: 120 }]}
      >
        <Input maxLength={120} />
      </Form.Item>
      <Form.Item name="parentId" label={t('document.library.parentFolder')}>
        <Select
          allowClear
          options={flattenFolders(folders, editingId)}
          placeholder={t('document.library.parentFolder')}
        />
      </Form.Item>
    </>
  );
}

export function FolderModal({
  open,
  companyId,
  editing,
  defaultParentId,
  folders,
  onClose,
  onSaved,
}: Props): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<{ name: string; parentId?: string }>();
  const save = useSaveFolder(companyId);

  useEffect(() => {
    if (open) {
      form.setFieldsValue({
        name: editing?.name ?? '',
        parentId: editing ? (editing.parentId ?? undefined) : defaultParentId,
      });
    }
  }, [open, editing, defaultParentId, form]);

  const handleOk = async (): Promise<void> => {
    let values: { name: string; parentId?: string };
    try {
      values = await form.validateFields();
    } catch {
      return;
    }
    await save
      .mutateAsync({
        id: editing?.id,
        body: {
          companyId: companyId ?? null,
          parentId: values.parentId ?? null,
          name: values.name.trim(),
        },
      })
      .then(() => {
        onSaved();
        onClose();
      })
      .catch(() => undefined);
  };

  return (
    <Modal
      open={open}
      title={editing ? t('document.library.renameFolder') : t('document.library.newFolder')}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={save.isPending}
      onOk={() => void handleOk()}
      onCancel={onClose}
      destroyOnHidden
    >
      <ErrorAlert error={save.error} />
      <Form form={form} layout="vertical">
        <FolderFormFields folders={folders} editingId={editing?.id} />
      </Form>
    </Modal>
  );
}
