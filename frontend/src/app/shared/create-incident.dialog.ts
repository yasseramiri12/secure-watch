import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormControl, NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { of } from 'rxjs';
import { IncidentsApi } from '../core/api/incidents.api';
import { UtilisateursApi } from '../core/api/admin.api';
import { AlerteDto, IncidentDto, PRIORITES_INCIDENT, PrioriteIncident, SeveriteAlerte } from '../core/api/models';
import { AuthStore } from '../core/auth/auth.store';
import { P } from '../core/auth/permissions';
import { silent } from '../core/http/http-context';
import { ApiError } from '../core/http/error.interceptor';
import { BadgeComponent, enumLabel } from './badges';

/** Default priority proposed from the alert severity (same mapping as the automatic CRITIQUE -> URGENTE). */
export const PRIORITE_PAR_SEVERITE: Record<SeveriteAlerte, PrioriteIncident> = {
  FAIBLE: 'BASSE', MOYENNE: 'NORMALE', ELEVEE: 'HAUTE', CRITIQUE: 'URGENTE',
};

/** POST /api/incidents from an alert (INCIDENT_CREATE); optional assignee if INCIDENT_ASSIGN + USER_READ. */
@Component({
  selector: 'sw-create-incident',
  imports: [ReactiveFormsModule, MatDialogModule, MatButtonModule, MatIconModule, MatFormFieldModule, MatSelectModule, MatProgressSpinnerModule, BadgeComponent],
  template: `
    <h2 mat-dialog-title class="sw-dialog-title"><mat-icon>add_moderator</mat-icon>Créer un incident</h2>
    <mat-dialog-content>
      <div class="src">
        <sw-badge [value]="alerte.severite" />
        <div><strong>{{ alerte.titre }}</strong><span class="sw-muted"> · Alerte #{{ alerte.id }} · {{ alerte.systemeNom ?? '—' }}</span></div>
      </div>
      @if (error()) { <div class="sw-banner error" role="alert"><mat-icon>error</mat-icon>{{ error() }}</div> }
      <form [formGroup]="form" id="createIncident" (ngSubmit)="submit()" class="sw-form-grid">
        <mat-form-field>
          <mat-label>Priorité</mat-label>
          <mat-select formControlName="priorite">
            @for (p of priorites; track p) { <mat-option [value]="p">{{ label(p) }}</mat-option> }
          </mat-select>
          <mat-hint>Proposée d’après la sévérité de l’alerte</mat-hint>
        </mat-form-field>
        @if (canAssign) {
          <mat-form-field>
            <mat-label>Assigner à (optionnel)</mat-label>
            <mat-select formControlName="assigneAId">
              <mat-option [value]="null">Non assigné</mat-option>
              @for (u of activeUsers(); track u.id) { <mat-option [value]="u.id">{{ u.nomUtilisateur }}</mat-option> }
            </mat-select>
          </mat-form-field>
        }
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close [disabled]="saving()">Annuler</button>
      <button mat-flat-button type="submit" form="createIncident" [disabled]="form.invalid || saving()">
        @if (saving()) { <mat-spinner diameter="18" /> } @else { <mat-icon>add</mat-icon> } Créer l’incident
      </button>
    </mat-dialog-actions>
  `,
  styles: `
    .src { display: flex; gap: 12px; align-items: center; padding: 12px; margin-bottom: 16px; border-radius: 10px;
      background: var(--sw-surface-2); border: 1px solid var(--sw-border); }
    .sw-banner { margin-bottom: 12px; }
    mat-spinner { display: inline-block; margin-right: 6px; }
  `,
})
export class CreateIncidentDialog {
  protected readonly alerte = inject<AlerteDto>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<CreateIncidentDialog, IncidentDto>>(MatDialogRef);
  private readonly api = inject(IncidentsApi);
  private readonly usersApi = inject(UtilisateursApi);
  protected readonly canAssign = inject(AuthStore).has(P.INCIDENT_ASSIGN, P.USER_READ);
  protected readonly priorites = PRIORITES_INCIDENT;
  protected readonly label = enumLabel;
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = inject(NonNullableFormBuilder).group({
    priorite: [PRIORITE_PAR_SEVERITE[this.alerte.severite], Validators.required],
    assigneAId: new FormControl<number | null>(null),
  });

  private readonly users = rxResource({ stream: () => (this.canAssign ? this.usersApi.list() : of([])) });
  protected readonly activeUsers = computed(() => (this.users.value() ?? []).filter((u) => u.actif));

  submit(): void {
    if (this.form.invalid || this.saving()) return;
    this.saving.set(true);
    this.error.set(null);
    const v = this.form.getRawValue();
    this.api.create({ alerteId: this.alerte.id, priorite: v.priorite, assigneAId: v.assigneAId }, silent()).subscribe({
      next: (incident) => this.ref.close(incident),
      error: (e: unknown) => {
        this.saving.set(false);
        this.error.set(e instanceof ApiError ? e.message : 'Création impossible.');
      },
    });
  }
}

export function openCreateIncident(dialog: MatDialog, alerte: AlerteDto) {
  return dialog.open<CreateIncidentDialog, AlerteDto, IncidentDto>(CreateIncidentDialog, { data: alerte, width: '560px' });
}
