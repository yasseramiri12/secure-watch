import { Injectable, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ToastComponent, ToastData } from './toast';

/** Non-intrusive toasts (bottom-right, auto-dismiss, errors announced as alerts). */
@Injectable({ providedIn: 'root' })
export class Notifier {
  private readonly snack = inject(MatSnackBar);

  success(message: string, title?: string): void {
    this.open({ kind: 'success', message, title }, 4000);
  }

  info(message: string, title?: string): void {
    this.open({ kind: 'info', message, title }, 4000);
  }

  error(message: string, title?: string): void {
    this.open({ kind: 'error', message, title }, 8000);
  }

  private open(data: ToastData, duration: number): void {
    this.snack.openFromComponent(ToastComponent, {
      data,
      duration,
      horizontalPosition: 'end',
      verticalPosition: 'bottom',
      panelClass: ['sw-toast', `sw-toast-${data.kind}`],
    });
  }
}
