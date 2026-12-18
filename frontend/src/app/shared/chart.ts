import { Component, ElementRef, OnDestroy, afterRenderEffect, inject, input, output, viewChild } from '@angular/core';
import {
  ArcElement, BarController, BarElement, CategoryScale, Chart, ChartConfiguration, DoughnutController,
  Legend, LinearScale, Tooltip,
} from 'chart.js';
import { ThemeStore } from '../core/state/theme.store';

// Tree-shaken registration: only what the dashboard uses ends up in the bundle.
Chart.register(DoughnutController, BarController, ArcElement, BarElement, CategoryScale, LinearScale, Legend, Tooltip);

/** Reads a CSS custom property from <html> (theme tokens). */
export function cssVar(name: string): string {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}

/** Minimal Chart.js wrapper: re-renders when `config` or the theme changes; emits the clicked data index. */
@Component({
  selector: 'sw-chart',
  template: `<canvas #canvas [attr.aria-label]="label()" role="img"></canvas>`,
  styles: `:host { display: block; position: relative; height: 260px; }`,
})
export class ChartComponent implements OnDestroy {
  readonly config = input.required<ChartConfiguration>();
  readonly label = input('');
  readonly pointClick = output<number>();
  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');
  private readonly theme = inject(ThemeStore);
  private chart?: Chart;

  constructor() {
    afterRenderEffect(() => {
      const cfg = this.config();
      this.theme.theme(); // re-render with the new palette
      const text = cssVar('--sw-muted');
      const border = cssVar('--sw-border');
      Chart.defaults.color = text;
      Chart.defaults.borderColor = border;
      Chart.defaults.font.family = "'Inter Variable', system-ui, sans-serif";
      const tooltip = Chart.defaults.plugins.tooltip;
      tooltip.backgroundColor = cssVar('--sw-surface-3');
      tooltip.titleColor = cssVar('--sw-text-strong');
      tooltip.bodyColor = cssVar('--sw-text');
      tooltip.borderColor = cssVar('--sw-border-strong');
      tooltip.borderWidth = 1;
      tooltip.padding = 10;
      tooltip.cornerRadius = 8;

      this.chart?.destroy();
      this.chart = new Chart(this.canvas().nativeElement, {
        ...cfg,
        options: {
          responsive: true,
          maintainAspectRatio: false,
          onClick: (_e, elements) => {
            if (elements.length) this.pointClick.emit(elements[0].index);
          },
          onHover: (e, elements) => {
            const target = e.native?.target as HTMLElement | undefined;
            if (target) target.style.cursor = elements.length ? 'pointer' : 'default';
          },
          ...cfg.options,
        },
      });
    });
  }

  ngOnDestroy(): void {
    this.chart?.destroy();
  }
}
