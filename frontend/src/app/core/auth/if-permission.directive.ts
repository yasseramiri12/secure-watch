import { Directive, TemplateRef, ViewContainerRef, effect, inject, input } from '@angular/core';
import { AuthStore } from './auth.store';
import { Permission } from './permissions';

/**
 * Structural directive: renders its content only if the user holds ALL listed permissions.
 *   <button *swIfPermission="P.INCIDENT_CLOSE">Clôturer</button>
 *   <section *swIfPermission="[P.INCIDENT_ASSIGN, P.USER_READ]">…</section>
 */
@Directive({ selector: '[swIfPermission]' })
export class IfPermissionDirective {
  readonly swIfPermission = input.required<Permission | Permission[]>();
  private readonly auth = inject(AuthStore);
  private readonly tpl = inject(TemplateRef<unknown>);
  private readonly vcr = inject(ViewContainerRef);
  private shown = false;

  constructor() {
    effect(() => {
      const value = this.swIfPermission();
      const ok = this.auth.has(...(Array.isArray(value) ? value : [value]));
      if (ok && !this.shown) this.vcr.createEmbeddedView(this.tpl);
      if (!ok && this.shown) this.vcr.clear();
      this.shown = ok;
    });
  }
}
