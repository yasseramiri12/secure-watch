import { Component, inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Observable } from 'rxjs';

export interface ConfirmData {
  title: string;
  message: string;
  confirm?: string;
  danger?: boolean;
  icon?: string;
}

@Component({
  selector: 'sw-confirm-dialog',
  imports: [MatDialogModule, MatButtonModule, MatIconModule],
  template: `
    <h2 mat-dialog-title class="sw-dialog-title">
      <mat-icon [class.danger]="data.danger">{{ data.icon ?? (data.danger ? 'warning' : 'help') }}</mat-icon>{{ data.title }}
    </h2>
    <mat-dialog-content><p class="msg">{{ data.message }}</p></mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button [mat-dialog-close]="false">Annuler</button>
      <button mat-flat-button cdkFocusInitial [mat-dialog-close]="true" [class.sw-danger-btn]="data.danger">{{ data.confirm ?? 'Confirmer' }}</button>
    </mat-dialog-actions>
  `,
  styles: `.danger { color: var(--sw-crit); } .msg { margin: 0; color: var(--sw-text); }`,
})
export class ConfirmDialog {
  protected readonly data = inject<ConfirmData>(MAT_DIALOG_DATA);
}

export function confirm(dialog: MatDialog, data: ConfirmData): Observable<boolean | undefined> {
  return dialog.open<ConfirmDialog, ConfirmData, boolean>(ConfirmDialog, { data, width: '440px' }).afterClosed();
}
