import { QRCode } from 'antd';
import type { ReactElement } from 'react';
import { paths } from '../../../shared/paths';
import type { Asset } from '../api/useAssets';

/** The URL a label's QR code opens: the asset's page, behind the usual login and permission check. */
export function assetUrl(id: string): string {
  return `${window.location.origin}${paths.asset(id)}`;
}

/** One sticker: QR code, asset code and a short name (US-37). */
export function AssetLabel({ asset }: { asset: Asset }): ReactElement {
  return (
    <div className="asset-label" data-testid="asset-label">
      <QRCode value={assetUrl(asset.id)} size={96} bordered={false} type="svg" />
      <div className="asset-label__text">
        <div className="asset-label__code">{asset.code}</div>
        <div className="asset-label__name">{asset.name}</div>
      </div>
    </div>
  );
}
