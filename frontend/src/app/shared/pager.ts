import { Component, computed, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSelectModule } from '@angular/material/select';

/**
 * Offset pager for /alertes and /incidents: the backend returns a bare list (no total, taille ≤ 100),
 * so "next" is enabled when the page came back full.
 */
@Component({
  selector: 'sw-pager',
  imports: [MatButtonModule, MatIconModule, MatSelectModule],
  template: `
    <nav class="pager" aria-label="Pagination">
      <label class="size">
        Lignes
        <mat-select [value]="taille()" (valueChange)="sizeChanged.emit($event)" panelWidth="" aria-label="Lignes par page">
          @for (s of sizes(); track s) { <mat-option [value]="s">{{ s }}</mat-option> }
        </mat-select>
      </label>
      <span class="range sw-tabular">{{ range() }}</span>
      <button mat-icon-button aria-label="Page précédente" [disabled]="debut() === 0" (click)="changed.emit(Math.max(0, debut() - taille()))">
        <mat-icon>chevron_left</mat-icon>
      </button>
      <span class="page sw-tabular">Page {{ page() }}</span>
      <button mat-icon-button aria-label="Page suivante" [disabled]="count() < taille()" (click)="changed.emit(debut() + taille())">
        <mat-icon>chevron_right</mat-icon>
      </button>
    </nav>
  `,
  styles: `
    .pager { display: flex; justify-content: flex-end; align-items: center; gap: 6px; padding: 6px 12px;
      color: var(--sw-muted); font-size: 13px; border-top: 1px solid var(--sw-border); flex-wrap: wrap; }
    .size { display: inline-flex; align-items: center; gap: 8px; margin-right: 12px; }
    .size mat-select { width: 64px; }
    .range { margin-right: 8px; }
    .page { min-width: 56px; text-align: center; }
  `,
})
export class PagerComponent {
  protected readonly Math = Math;
  readonly debut = input.required<number>();
  readonly taille = input.required<number>();
  readonly count = input.required<number>();
  readonly sizes = input<number[]>([20, 50, 100]);
  readonly changed = output<number>();
  readonly sizeChanged = output<number>();
  protected readonly page = computed(() => Math.floor(this.debut() / this.taille()) + 1);
  protected readonly range = computed(() =>
    this.count() ? `${this.debut() + 1}–${this.debut() + this.count()}` : 'Aucun résultat',
  );
}
