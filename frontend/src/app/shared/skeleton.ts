import { Component, computed, input } from '@angular/core';

/** Shimmering placeholder rows shown on first load (subsequent reloads keep the data visible). */
@Component({
  selector: 'sw-skeleton',
  template: `
    <div class="sk" [class.block]="variant() === 'block'" aria-busy="true" aria-label="Chargement…">
      @for (r of rowsArr(); track $index) {
        <div class="row" [style.height.px]="height()">
          @for (c of colsArr(); track $index) { <span [style.flex]="$index === 1 ? 3 : 1"></span> }
        </div>
      }
    </div>
  `,
  styles: `
    .sk { padding: 8px 16px; }
    .row { display: flex; gap: 16px; align-items: center; border-bottom: 1px solid var(--sw-border); }
    .block .row { border: 0; }
    span { height: 12px; border-radius: 6px;
      background: linear-gradient(90deg, var(--sw-surface-2) 0, var(--sw-surface-3) 40%, var(--sw-surface-2) 80%);
      background-size: 800px 100%; animation: sw-shimmer 1.4s linear infinite; }
  `,
})
export class SkeletonComponent {
  readonly rows = input(5);
  readonly cols = input(5);
  readonly height = input(52);
  readonly variant = input<'table' | 'block'>('table');
  protected readonly rowsArr = computed(() => Array.from({ length: this.rows() }));
  protected readonly colsArr = computed(() => Array.from({ length: this.cols() }));
}
