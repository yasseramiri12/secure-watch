import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { EmptyStateComponent } from '../shared/empty-state';

@Component({
  selector: 'sw-forbidden',
  imports: [RouterLink, MatButtonModule, EmptyStateComponent],
  template: `
    <div class="sw-card">
      <sw-empty-state icon="block" tone="error" title="Accès refusé"
        message="Votre rôle ne donne pas accès à cette page. Contactez un administrateur si vous pensez que c’est une erreur.">
        <a mat-flat-button routerLink="/">Retour au tableau de bord</a>
      </sw-empty-state>
    </div>
  `,
})
export class ForbiddenPage {}
