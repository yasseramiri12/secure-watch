import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'sw-page-header',
  imports: [MatIconModule],
  template: `
    <header class="ph">
      <div class="ph-title">
        @if (icon()) { <span class="ph-icon"><mat-icon>{{ icon() }}</mat-icon></span> }
        <div>
          <h1>{{ title() }}<ng-content select="[swTitleSuffix]" /></h1>
          @if (subtitle()) { <p>{{ subtitle() }}</p> }
        </div>
      </div>
      <div class="ph-actions"><ng-content /></div>
    </header>
  `,
  styles: `
    .ph { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 20px; flex-wrap: wrap; }
    .ph-title { display: flex; align-items: center; gap: 14px; min-width: 0; }
    .ph-icon { display: grid; place-items: center; width: 40px; height: 40px; border-radius: 10px;
      background: var(--sw-accent-soft); color: var(--sw-accent); border: 1px solid var(--sw-border); flex: none; }
    h1 { margin: 0; font-size: 22px; font-weight: 650; display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
    p { margin: 2px 0 0; color: var(--sw-muted); font-size: 13px; }
    .ph-actions { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
  `,
})
export class PageHeaderComponent {
  readonly title = input.required<string>();
  readonly subtitle = input<string>();
  readonly icon = input<string>();
}
