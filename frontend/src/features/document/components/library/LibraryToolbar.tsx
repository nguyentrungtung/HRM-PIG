import { FolderAddOutlined, LockOutlined, RestOutlined, UploadOutlined } from '@ant-design/icons';
import { Button, Input, Space } from 'antd';
import { useRef, type ChangeEvent, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DOCUMENT_ACCEPT } from '../../api/useDocuments';

function UploadButton(props: {
  loading: boolean;
  onFileChange: (e: ChangeEvent<HTMLInputElement>) => void;
}): ReactElement {
  const { t } = useTranslation();
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  return (
    <>
      <input
        ref={fileInputRef}
        type="file"
        accept={DOCUMENT_ACCEPT}
        className="hidden"
        data-testid="library-file-input"
        onChange={props.onFileChange}
      />
      <Button
        type="primary"
        icon={<UploadOutlined />}
        loading={props.loading}
        onClick={() => {
          fileInputRef.current?.click();
        }}
      >
        {t('document.list.upload')}
      </Button>
    </>
  );
}

export interface LibraryToolbarProps {
  search: string;
  showTrash: boolean;
  canCreateFolder: boolean;
  canManageFolder: boolean;
  canUploadHere: boolean;
  uploading: boolean;
  onSearch: (val: string) => void;
  onNewFolder: () => void;
  onPermissions: () => void;
  onFileChange: (e: ChangeEvent<HTMLInputElement>) => void;
  onToggleTrash: () => void;
}

export function LibraryToolbar(props: LibraryToolbarProps): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
      <Input.Search
        allowClear
        className="max-w-xs"
        placeholder={t('document.library.searchPlaceholder')}
        value={props.search}
        onChange={(e) => {
          props.onSearch(e.target.value);
        }}
      />
      <Space wrap>
        {!props.showTrash && props.canCreateFolder && (
          <Button icon={<FolderAddOutlined />} onClick={props.onNewFolder}>
            {t('document.library.newFolder')}
          </Button>
        )}
        {!props.showTrash && props.canManageFolder && (
          <Button icon={<LockOutlined />} onClick={props.onPermissions}>
            {t('document.library.permissions')}
          </Button>
        )}
        {!props.showTrash && props.canUploadHere && (
          <UploadButton loading={props.uploading} onFileChange={props.onFileChange} />
        )}
        <Button
          icon={<RestOutlined />}
          type={props.showTrash ? 'primary' : 'default'}
          onClick={props.onToggleTrash}
        >
          {props.showTrash ? t('document.library.backToLibrary') : t('document.library.trash')}
        </Button>
      </Space>
    </div>
  );
}
