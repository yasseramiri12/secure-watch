import { Component, inject } from '@angular/core';
import { MAT_SNACK_BAR_DATA, MatSnackBarRef } from '@angular/material/snack-bar';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';

export interface ToastData {
  kind: 'success' | 'error' | 'info';
  message: string;
  title?: string;
}

const ICONS = { success: 'check_circle', error: 'error', info: 'info' } as const;

@Component({
  selector: 'sw-toast',
  imports: [MatIconModule, MatButtonModule],
  template: `
    <div class="toast" [attr.role]="data.kind === 'error' ? 'alert' : 'status'">
      <mat-icon [class]="data.kind">{{ icon }}</mat-icon>
      <div class="text">
        @if (data.title) { <strong>{{ data.title }}</strong> }
        <span>{{ data.message }}</span>
      </div>
      <button mat-icon-button aria-label="Fermer la notification" (click)="ref.dismiss()"><mat-icon>close</mat-icon></button>
    </div>
  `,
  styles: `
    .toast { display: flex; align-items: flex-start; gap: 12px; }
    .text { display: flex; flex-direction: column; gap: 2px; flex: 1; padding-top: 2px; line-height: 1.4; }
    strong { color: var(--sw-text-strong); font-weight: 600; }
    .success { color: var(--sw-ok); } .error { color: var(--sw-crit); } .info { color: var(--sw-accent); }
    button { margin: -8px -8px -8px 0; }
  `,
})
export class ToastComponent {
  protected readonly data = inject<ToastData>(MAT_SNACK_BAR_DATA);
  protected readonly ref = inject(MatSnackBarRef);
  protected readonly icon = ICONS[this.data.kind];
}
