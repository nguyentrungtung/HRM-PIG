import { Tag } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { AssetStatus } from '../api/useAssets';

const COLORS: Record<AssetStatus, string> = {
  IN_STOCK: 'blue',
  IN_USE: 'green',
  BROKEN: 'orange',
  LOST: 'red',
  DISPOSED: 'default',
};

export function AssetStatusTag({ status }: { status: AssetStatus }): ReactElement {
  const { t } = useTranslation();
  return <Tag color={COLORS[status]}>{t(`asset.status.${status}`)}</Tag>;
}
