import { Component, booleanAttribute, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/** Empty / error state with an optional call-to-action (projected content). */
@Component({
  selector: 'sw-empty-state',
  imports: [MatIconModule],
  template: `
    <div class="es" [class.error]="tone() === 'error'" [class.compact]="compact()" [attr.role]="tone() === 'error' ? 'alert' : null">
      <span class="es-icon"><mat-icon>{{ icon() }}</mat-icon></span>
      <h3>{{ title() }}</h3>
      @if (message()) { <p>{{ message() }}</p> }
      <div class="es-actions"><ng-content /></div>
    </div>
  `,
  styles: `
    .es { display: flex; flex-direction: column; align-items: center; text-align: center; gap: 6px; padding: 48px 24px; }
    .compact { padding: 24px 16px; }
    .es-icon { display: grid; place-items: center; width: 52px; height: 52px; border-radius: 14px; margin-bottom: 6px;
      background: var(--sw-surface-2); border: 1px solid var(--sw-border); color: var(--sw-muted); }
    .compact .es-icon { width: 40px; height: 40px; }
    .error .es-icon { color: var(--sw-crit); background: var(--sw-crit-bg); border-color: var(--sw-crit-border); }
    h3 { margin: 0; font-size: 15px; font-weight: 600; }
    p { margin: 0; color: var(--sw-muted); max-width: 420px; font-size: 13px; }
    .es-actions { margin-top: 10px; display: flex; gap: 8px; }
    .es-actions:empty { display: none; }
  `,
})
export class EmptyStateComponent {
  readonly icon = input('inbox');
  readonly title = input.required<string>();
  readonly message = input<string>();
  readonly tone = input<'default' | 'error'>('default');
  readonly compact = input(false, { transform: booleanAttribute });
}
