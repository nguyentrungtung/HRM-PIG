import { Checkbox, Tag } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { EventSourceType } from '../api/useCalendarApi';
import { BASE_LAYERS, LAYER_META } from './calendarUtils';

interface LayerToggleBarProps {
  selected: readonly EventSourceType[];
  canSeeContracts: boolean;
  canSeeDocuments: boolean;
  onToggle: (layer: EventSourceType) => void;
}

export function LayerToggleBar({
  selected,
  canSeeContracts,
  canSeeDocuments,
  onToggle,
}: LayerToggleBarProps): ReactElement {
  const { t } = useTranslation();
  const visibleLayers: EventSourceType[] = [...BASE_LAYERS];
  if (canSeeContracts) {
    visibleLayers.push('CONTRACT_EXPIRY');
  }
  if (canSeeDocuments) {
    visibleLayers.push('DOCUMENT_EXPIRY');
  }

  return (
    <div
      className="mb-4 flex flex-wrap items-center gap-3 rounded-md border border-border bg-surface px-3 py-2"
      role="group"
      aria-label={t('calendar.layers.label')}
    >
      <span className="text-xs font-medium text-text-muted">{t('calendar.layers.label')}:</span>
      {visibleLayers.map((layer) => {
        const meta = LAYER_META[layer];
        const checked = selected.includes(layer);
        return (
          <Checkbox
            key={layer}
            aria-label={t(`calendar.layers.${layer}`)}
            checked={checked}
            onChange={() => {
              onToggle(layer);
            }}
          >
            <span className="inline-flex items-center gap-1">
              <Tag color={meta.color}>{meta.tagLabel}</Tag>
              <span>{t(`calendar.layers.${layer}`)}</span>
            </span>
          </Checkbox>
        );
      })}
    </div>
  );
}
