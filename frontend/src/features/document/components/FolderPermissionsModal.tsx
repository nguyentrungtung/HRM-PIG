import { PlusOutlined, DeleteOutlined } from '@ant-design/icons';
import { Button, Modal, Select, Space, Switch } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../../../shared/ui/IconButton';
import {
  type FolderAclEntry,
  useCompanyRolesForAcl,
  useCompanyUnitsForAcl,
  useFolderPermissions,
  useSaveFolderPermissions,
} from '../api/useLibrary';
import { ErrorAlert } from './ErrorAlert';

interface Props {
  folderId: string | undefined;
  folderName: string;
  companyId: string | undefined;
  onClose: () => void;
  onSaved: () => void;
}

interface SelectOption {
  label: string;
  value: string;
}

function toOptions(items: { id: string; name: string }[] | undefined): SelectOption[] {
  return (items ?? []).map((x) => ({ label: x.name, value: x.id }));
}

function AclRuleRow({
  entry,
  roleOptions,
  unitOptions,
  onChange,
  onDelete,
}: {
  entry: FolderAclEntry;
  roleOptions: SelectOption[];
  unitOptions: SelectOption[];
  onChange: (next: FolderAclEntry) => void;
  onDelete: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Space className="w-full">
      <Select
        aria-label={t('document.library.aclTargetType')}
        className="w-36"
        value={entry.targetType}
        onChange={(val) => {
          onChange({ ...entry, targetType: val, targetId: null });
        }}
        options={[
          { label: t('document.library.allCompany'), value: 'ALL_COMPANY' },
          { label: t('document.library.roleTarget'), value: 'ROLE' },
          { label: t('document.library.unitTarget'), value: 'UNIT' },
        ]}
      />
      {entry.targetType !== 'ALL_COMPANY' && (
        <Select
          aria-label={t('document.library.aclTarget')}
          className="w-56"
          value={entry.targetId ?? undefined}
          placeholder={t('document.library.aclTarget')}
          options={entry.targetType === 'ROLE' ? roleOptions : unitOptions}
          onChange={(val) => {
            onChange({ ...entry, targetId: val });
          }}
        />
      )}
      <Select
        aria-label={t('document.library.aclPermission')}
        className="w-36"
        value={entry.permission}
        onChange={(val) => {
          onChange({ ...entry, permission: val });
        }}
        options={[
          { label: t('document.library.permLevels.VIEW'), value: 'VIEW' },
          { label: t('document.library.permLevels.UPLOAD'), value: 'UPLOAD' },
          { label: t('document.library.permLevels.MANAGE'), value: 'MANAGE' },
        ]}
      />
      <IconButton label={t('common.delete')} icon={<DeleteOutlined />} onClick={onDelete} />
    </Space>
  );
}

function AclEntriesList({
  entries,
  roleOptions,
  unitOptions,
  onChange,
}: {
  entries: FolderAclEntry[];
  roleOptions: SelectOption[];
  unitOptions: SelectOption[];
  onChange: (next: FolderAclEntry[]) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="space-y-2">
      {entries.map((entry, idx) => (
        <AclRuleRow
          key={`${entry.targetType}-${entry.targetId ?? 'all'}-${String(idx)}`}
          entry={entry}
          roleOptions={roleOptions}
          unitOptions={unitOptions}
          onChange={(next) => {
            onChange(entries.map((item, i) => (i === idx ? next : item)));
          }}
          onDelete={() => {
            onChange(entries.filter((_, i) => i !== idx));
          }}
        />
      ))}
      <Button
        icon={<PlusOutlined />}
        onClick={() => {
          onChange([...entries, { targetType: 'ALL_COMPANY', targetId: null, permission: 'VIEW' }]);
        }}
      >
        {t('document.library.addAcl')}
      </Button>
    </div>
  );
}

function AclModalBody(props: {
  error: Error | null;
  inheritParent: boolean;
  entries: FolderAclEntry[];
  roleOptions: SelectOption[];
  unitOptions: SelectOption[];
  onInheritChange: (val: boolean) => void;
  onEntriesChange: (val: FolderAclEntry[]) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <ErrorAlert error={props.error} />
      <div className="mb-4 flex items-center gap-3">
        <Switch checked={props.inheritParent} onChange={props.onInheritChange} />
        <span>{t('document.library.inheritParent')}</span>
      </div>
      {!props.inheritParent && (
        <AclEntriesList
          entries={props.entries}
          roleOptions={props.roleOptions}
          unitOptions={props.unitOptions}
          onChange={props.onEntriesChange}
        />
      )}
    </>
  );
}

export function FolderPermissionsModal({
  folderId,
  folderName,
  companyId,
  onClose,
  onSaved,
}: Props): ReactElement {
  const { t } = useTranslation();
  const open = Boolean(folderId);
  const perms = useFolderPermissions(folderId);
  const roles = useCompanyRolesForAcl(companyId, open);
  const units = useCompanyUnitsForAcl(companyId, open);
  const save = useSaveFolderPermissions(companyId);

  const [draftInherit, setDraftInherit] = useState<boolean | null>(null);
  const [draftEntries, setDraftEntries] = useState<FolderAclEntry[] | null>(null);
  const inheritParent = draftInherit ?? perms.data?.inheritParent ?? true;
  const entries = draftEntries ?? perms.data?.entries ?? [];

  const resetAndClose = (): void => {
    setDraftInherit(null);
    setDraftEntries(null);
    onClose();
  };

  const handleSave = (): void => {
    if (!folderId) {
      return;
    }
    void save
      .mutateAsync({ folderId, body: { inheritParent, entries: inheritParent ? [] : entries } })
      .then(() => {
        onSaved();
        resetAndClose();
      })
      .catch(() => undefined);
  };

  return (
    <Modal
      open={open}
      title={`${t('document.library.permissions')} — ${folderName}`}
      width={720}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={save.isPending}
      onOk={handleSave}
      onCancel={resetAndClose}
      destroyOnHidden
    >
      <AclModalBody
        error={perms.error ?? save.error}
        inheritParent={inheritParent}
        entries={entries}
        roleOptions={toOptions(roles.data)}
        unitOptions={toOptions(units.data)}
        onInheritChange={setDraftInherit}
        onEntriesChange={setDraftEntries}
      />
    </Modal>
  );
}
