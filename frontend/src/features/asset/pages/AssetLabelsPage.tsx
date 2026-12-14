import { Button, Empty, Skeleton } from 'antd';
import { useMemo, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useSearchParams } from 'react-router';
import { useWorkingCompany } from '../../workspace';
import { MAX_LABELS, useAssetsByIds } from '../api/useAssets';
import { AssetLabel } from '../components/AssetLabel';
import { ErrorAlert } from '../components/ErrorAlert';
import './labels.css';

/** A4 sheets of 3 × 8 labels for the chosen assets, printed with the browser's print dialog (US-37 AC4). */
export function AssetLabelsPage(): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const { companyId, isPending } = useWorkingCompany();
  const ids = useMemo(
    () => [...new Set((params.get('ids') ?? '').split(',').filter(Boolean))].slice(0, MAX_LABELS),
    [params],
  );
  const assets = useAssetsByIds(companyId, ids);

  if (isPending || assets.isLoading) {
    return <Skeleton active />;
  }
  return (
    <section>
      <div className="asset-labels__toolbar mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-semibold">{t('asset.labels.title')}</h1>
        <div className="flex items-center gap-2">
          <span>{t('asset.labels.count', { count: assets.data?.length ?? 0 })}</span>
          <Button
            onClick={() => {
              void navigate(-1);
            }}
          >
            {t('asset.labels.back')}
          </Button>
          <Button
            type="primary"
            disabled={!assets.data?.length}
            onClick={() => {
              window.print();
            }}
          >
            {t('asset.labels.print')}
          </Button>
        </div>
      </div>
      <ErrorAlert error={assets.error} />
      {assets.data?.length ? (
        <div className="asset-labels__sheet">
          {assets.data.map((asset) => (
            <AssetLabel key={asset.id} asset={asset} />
          ))}
        </div>
      ) : (
        <Empty description={t('asset.labels.empty')} />
      )}
    </section>
  );
}
