import { theme } from 'antd';
import { useMemo } from 'react';
import { darkTokens, tokens, type ChartTokens } from '../tokens';

export interface ChartTheme {
  isDark: boolean;
  reducedMotion: boolean;
  chart: ChartTokens;
  text: string;
  textMuted: string;
  border: string;
  surface: string;
  tooltipBg: string;
  fontFamily: string;
  fontSize: number;
  radius: number;
}

/** Resolves live light/dark chart tokens and reduced-motion preference from Ant Design's ConfigProvider. */
export function useChartTheme(): ChartTheme {
  const { token } = theme.useToken();
  const isDark =
    token.colorBgBase.toLowerCase() === '#000' ||
    token.colorBgContainer.toLowerCase() === darkTokens.color.surface.toLowerCase();
  const reducedMotion = !token.motion;

  return useMemo(
    () => ({
      isDark,
      reducedMotion,
      chart: isDark ? darkTokens.chart : tokens.chart,
      text: token.colorText,
      textMuted: token.colorTextSecondary,
      border: token.colorBorder,
      surface: token.colorBgContainer,
      tooltipBg: token.colorBgElevated,
      fontFamily: token.fontFamily,
      fontSize: token.fontSize,
      radius: token.borderRadius,
    }),
    [
      isDark,
      reducedMotion,
      token.colorText,
      token.colorTextSecondary,
      token.colorBorder,
      token.colorBgContainer,
      token.colorBgElevated,
      token.fontFamily,
      token.fontSize,
      token.borderRadius,
    ],
  );
}
