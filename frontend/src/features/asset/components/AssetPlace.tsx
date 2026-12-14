import type { ReactElement } from 'react';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import type { Unit } from '../../organization';

interface Place {
  holderEmployeeId?: string | null;
  holderName?: string | null;
  holderCode?: string | null;
  locationUnitId?: string | null;
  locationNote?: string | null;
}

/** Who holds the asset, or where it is placed; a dash when it is not placed. */
export function AssetPlace({
  asset,
  units,
}: {
  asset: Place;
  units?: readonly Unit[];
}): ReactElement {
  if (asset.holderEmployeeId) {
    const label = [asset.holderName, asset.holderCode].filter(Boolean).join(' · ');
    return <Link to={paths.employee(asset.holderEmployeeId)}>{label}</Link>;
  }
  if (asset.locationUnitId) {
    const unit = units?.find((u) => u.id === asset.locationUnitId)?.name;
    return <span>{[unit, asset.locationNote].filter(Boolean).join(' · ')}</span>;
  }
  return <span>—</span>;
}
