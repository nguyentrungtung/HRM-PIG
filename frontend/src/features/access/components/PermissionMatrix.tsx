import { Checkbox } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { ACTIONS, FEATURES } from '../api/useAccess';

interface PermissionMatrixProps {
  /** `FEATURE:ACTION` authorities. */
  value?: string[];
  onChange?: (value: string[]) => void;
}

/** Feature × action grid of checkboxes (BR-02); used as an Ant Design form control. */
export function PermissionMatrix({ value = [], onChange }: PermissionMatrixProps): ReactElement {
  const { t } = useTranslation();
  return (
    <Checkbox.Group
      className="block"
      value={value}
      onChange={(checked) => {
        onChange?.(checked);
      }}
    >
      <table className="w-full text-sm">
        <thead>
          <tr>
            <th className="text-left font-medium">{t('access.roles.feature')}</th>
            {ACTIONS.map((action) => (
              <th key={action} className="px-1 font-medium">
                {t(`access.actions.${action}`)}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {FEATURES.map((feature) => (
            <tr key={feature}>
              <td className="py-1">{t(`access.features.${feature}`)}</td>
              {ACTIONS.map((action) => (
                <td key={action} className="text-center">
                  <Checkbox
                    value={`${feature}:${action}`}
                    aria-label={`${t(`access.features.${feature}`)} · ${t(`access.actions.${action}`)}`}
                  />
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </Checkbox.Group>
  );
}
