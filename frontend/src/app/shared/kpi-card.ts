import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { Tone } from './badges';

/** Clickable KPI tile (routerLink + optional query params). */
@Component({
  selector: 'sw-kpi-card',
  imports: [RouterLink, MatIconModule],
  template: `
    <a class="kpi" [routerLink]="link()" [queryParams]="query()" [attr.data-tone]="tone()" [class.hot]="hot()"
       [attr.aria-label]="label() + ' : ' + (value() ?? '…')">
      <div class="kpi-top">
        <span class="kpi-label">{{ label() }}</span>
        <span class="kpi-icon"><mat-icon>{{ icon() }}</mat-icon></span>
      </div>
      @if (value() === null) {
        <span class="kpi-value loading"></span>
      } @else {
        <span class="kpi-value sw-tabular">{{ value() }}<small>{{ suffix() }}</small></span>
      }
      <span class="kpi-hint">{{ hint() }}</span>
    </a>
  `,
  styles: `
    :host { display: block; }
    .kpi { position: relative; display: flex; flex-direction: column; gap: 6px; padding: 16px 18px; height: 100%; box-sizing: border-box;
      background: var(--sw-surface); border: 1px solid var(--sw-border); border-radius: 12px; color: inherit; text-decoration: none;
      box-shadow: var(--sw-shadow); transition: border-color .15s, transform .15s; overflow: hidden; }
    .kpi::before { content: ''; position: absolute; inset: 0 auto 0 0; width: 3px; background: var(--c); opacity: .9; }
    .kpi:hover { border-color: var(--c); transform: translateY(-1px); text-decoration: none; }
    .kpi-top { display: flex; justify-content: space-between; align-items: center; }
    .kpi-label { font-size: 12px; font-weight: 600; text-transform: uppercase; letter-spacing: .06em; color: var(--sw-muted); }
    .kpi-icon { display: grid; place-items: center; width: 32px; height: 32px; border-radius: 8px; background: var(--bg); color: var(--c); }
    .kpi-icon mat-icon { font-size: 20px; width: 20px; height: 20px; }
    .kpi-value { font-size: 30px; font-weight: 700; color: var(--sw-text-strong); line-height: 1.1; }
    .kpi-value small { font-size: 14px; font-weight: 500; color: var(--sw-muted); margin-left: 4px; }
    .kpi-value.loading { width: 64px; height: 30px; border-radius: 6px; background: var(--sw-surface-2); }
    .kpi-hint { font-size: 12px; color: var(--sw-muted); min-height: 18px; }
    .hot .kpi-value { color: var(--c); }
    .hot .kpi-icon { animation: sw-pulse 1.8s ease-out infinite; }
    [data-tone='crit']   { --c: var(--sw-crit); --bg: var(--sw-crit-bg); }
    [data-tone='high']   { --c: var(--sw-high); --bg: var(--sw-high-bg); }
    [data-tone='med']    { --c: var(--sw-med);  --bg: var(--sw-med-bg); }
    [data-tone='low']    { --c: var(--sw-low);  --bg: var(--sw-low-bg); }
    [data-tone='neutral'], [data-tone='accent'] { --c: var(--sw-accent); --bg: var(--sw-accent-soft); }
  `,
})
export class KpiCardComponent {
  readonly label = input.required<string>();
  readonly value = input.required<number | string | null>();
  readonly icon = input.required<string>();
  readonly link = input.required<string>();
  readonly query = input<Record<string, string> | null>(null);
  readonly hint = input('');
  readonly suffix = input('');
  readonly tone = input<Tone | 'accent'>('accent');
  /** Critical tile with a non-zero value gets the attention treatment. */
  protected readonly hot = computed(() => this.tone() === 'crit' && Number(this.value()) > 0);
}
