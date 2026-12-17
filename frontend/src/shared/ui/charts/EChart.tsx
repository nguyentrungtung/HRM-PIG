import { useEffect, useRef, type ReactElement } from 'react';
import { useChartTheme } from './chartTheme';
import { echarts, type ChartClickParams, type ChartInstance, type ECOption } from './echarts';

const FALLBACK_WIDTH = 280;
const FALLBACK_HEIGHT = 220;

export interface EChartProps {
  option: ECOption;
  ariaLabel: string;
  className?: string;
  onItemClick?: (params: ChartClickParams) => void;
}

function initChart(el: HTMLDivElement): ChartInstance {
  const hasBox = el.clientWidth > 0 && el.clientHeight > 0;
  return echarts.init(el, undefined, {
    renderer: 'svg',
    locale: 'VI',
    width: hasBox ? undefined : FALLBACK_WIDTH,
    height: hasBox ? undefined : FALLBACK_HEIGHT,
  });
}

function withDefaults(option: ECOption, ariaLabel: string, reducedMotion: boolean): ECOption {
  const baseAria = Array.isArray(option.aria) ? option.aria[0] : option.aria;
  return {
    ...option,
    animation: reducedMotion ? false : (option.animation ?? true),
    aria: {
      ...baseAria,
      enabled: true,
      label: { description: ariaLabel, ...baseAria?.label },
    },
  };
}

/**
 * Thin responsive Apache ECharts 6 wrapper (ADR-0025): SVGRenderer, Vietnamese locale,
 * reduced-motion enforcement, jsdom fallback sizing and ResizeObserver cleanup.
 */
export function EChart({ option, ariaLabel, className, onItemClick }: EChartProps): ReactElement {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const instanceRef = useRef<ChartInstance | null>(null);
  const clickRef = useRef(onItemClick);
  const { reducedMotion } = useChartTheme();

  useEffect(() => {
    clickRef.current = onItemClick;
  }, [onItemClick]);

  useEffect(() => {
    const el = containerRef.current;
    if (!el) return;
    const chart = initChart(el);
    instanceRef.current = chart;

    const handleClick = (params: ChartClickParams): void => {
      clickRef.current?.(params);
    };
    chart.on('click', handleClick);

    const observer = new ResizeObserver(() => {
      if (el.clientWidth > 0 && el.clientHeight > 0) {
        chart.resize({ width: el.clientWidth, height: el.clientHeight });
      }
    });
    observer.observe(el);

    return () => {
      observer.disconnect();
      chart.off('click', handleClick);
      chart.dispose();
      instanceRef.current = null;
    };
  }, []);

  useEffect(() => {
    const chart = instanceRef.current;
    if (!chart) return;
    chart.setOption(withDefaults(option, ariaLabel, reducedMotion), { notMerge: true });
  }, [option, ariaLabel, reducedMotion]);

  return (
    <div
      ref={containerRef}
      role="img"
      aria-label={ariaLabel}
      className={`min-w-0 overflow-hidden ${className ?? 'h-60 w-full'}`}
    />
  );
}
