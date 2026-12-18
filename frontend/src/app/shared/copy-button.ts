import { Component, inject, input } from '@angular/core';
import { Clipboard } from '@angular/cdk/clipboard';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Notifier } from '../core/http/notifier';

@Component({
  selector: 'sw-copy',
  imports: [MatIconModule, MatButtonModule, MatTooltipModule],
  template: `
    <button mat-icon-button class="copy" type="button" [matTooltip]="'Copier ' + (what() || '')"
            [attr.aria-label]="'Copier ' + (what() || 'la valeur')" (click)="copy($event)">
      <mat-icon>content_copy</mat-icon>
    </button>
  `,
  styles: `
    :host { display: inline-flex; }
    .copy { --mat-icon-button-state-layer-size: 28px; width: 28px; height: 28px; padding: 4px; color: var(--sw-muted); }
    .copy mat-icon { font-size: 16px; width: 16px; height: 16px; }
  `,
})
export class CopyButtonComponent {
  readonly value = input.required<string | null | undefined>();
  readonly what = input('');
  private readonly clipboard = inject(Clipboard);
  private readonly notifier = inject(Notifier);

  copy(e: Event): void {
    e.stopPropagation();
    const v = this.value();
    if (v && this.clipboard.copy(v)) this.notifier.info(`${this.what() || 'Valeur'} copié(e) dans le presse-papiers.`);
  }
}
