import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ErrorStateMatcher, ShowOnDirtyErrorStateMatcher } from '@angular/material/core';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { Observable } from 'rxjs';
import { SystemesApi } from '../../core/api/referentiel.api';
import { SystemeDto, SystemeRequest } from '../../core/api/models';
import { ApiError } from '../../core/http/error.interceptor';
import { silent } from '../../core/http/http-context';
import { uniqueValue } from '../../core/util/validators';

/** Free text on the backend (Systeme.typeSysteme, 50 chars); the UI proposes a controlled list. */
export const TYPES_SYSTEME = ['LINUX_SERVER', 'WINDOWS_SERVER', 'NETWORK_DEVICE', 'FIREWALL', 'DATABASE', 'APPLICATION', 'AUTRE'];
export const TYPE_LABELS: Record<string, { label: string; icon: string }> = {
  LINUX_SERVER: { label: 'Serveur Linux', icon: 'terminal' },
  WINDOWS_SERVER: { label: 'Serveur Windows', icon: 'desktop_windows' },
  NETWORK_DEVICE: { label: 'Équipement réseau', icon: 'router' },
  FIREWALL: { label: 'Pare-feu', icon: 'security' },
  DATABASE: { label: 'Base de données', icon: 'database' },
  APPLICATION: { label: 'Application', icon: 'apps' },
  AUTRE: { label: 'Autre', icon: 'devices_other' },
};
export function typeInfo(t: string): { label: string; icon: string } {
  return TYPE_LABELS[t] ?? { label: t, icon: 'dns' };
}
const IPV4 = /^(25[0-5]|2[0-4]\d|1?\d?\d)(\.(25[0-5]|2[0-4]\d|1?\d?\d)){3}$/;
const IPV6 = /^[0-9a-fA-F:]{2,39}$/;
export const IP_PATTERN = new RegExp(`(${IPV4.source})|(${IPV6.source})`);
/** RFC 1123-ish host name (Systeme lowercases it server-side). */
const HOSTNAME = /^[A-Za-z0-9]([A-Za-z0-9-]{0,62})(\.[A-Za-z0-9]([A-Za-z0-9-]{0,62}))*$/;

export interface SystemeFormData {
  systeme: SystemeDto | null;
  /** Host names already used by other systems (uniqueness hint; the server answers 409 on conflict). */
  existingHosts: string[];
}

@Component({
  selector: 'sw-systeme-form',
  imports: [
    ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatIconModule,
    MatProgressSpinnerModule,
  ],
  providers: [{ provide: ErrorStateMatcher, useClass: ShowOnDirtyErrorStateMatcher }],
  template: `
    <h2 mat-dialog-title class="sw-dialog-title"><mat-icon>dns</mat-icon>{{ s ? 'Modifier le système' : 'Nouveau système surveillé' }}</h2>
    <mat-dialog-content>
      @if (error()) { <div class="sw-banner error" role="alert"><mat-icon>error</mat-icon><span>{{ error() }}</span></div> }
      <form [formGroup]="form" class="sw-form-grid" id="systemeForm" (ngSubmit)="submit()">
        <mat-form-field>
          <mat-label>Nom</mat-label>
          <input matInput formControlName="nom" required maxlength="100" cdkFocusInitial />
          @if (form.controls.nom.hasError('required')) { <mat-error>Le nom est obligatoire.</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>Type</mat-label>
          <mat-select formControlName="typeSysteme" required>
            @for (t of types; track t) { <mat-option [value]="t"><mat-icon>{{ info(t).icon }}</mat-icon>{{ info(t).label }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Nom d’hôte</mat-label>
          <input matInput formControlName="nomHote" required maxlength="255" class="sw-mono" spellcheck="false" autocapitalize="none" />
          <mat-hint>Doit correspondre au champ « source » Graylog (enregistré en minuscules)</mat-hint>
          @if (form.controls.nomHote.hasError('required')) { <mat-error>Le nom d’hôte est obligatoire.</mat-error> }
          @else if (form.controls.nomHote.hasError('notUnique')) { <mat-error>Ce nom d’hôte est déjà utilisé par un autre système.</mat-error> }
          @else if (form.controls.nomHote.hasError('pattern')) { <mat-error>Nom d’hôte invalide (lettres, chiffres, tirets, points).</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>Adresse IP</mat-label>
          <input matInput formControlName="adresseIP" maxlength="45" class="sw-mono" placeholder="10.0.0.12" spellcheck="false" />
          @if (form.controls.adresseIP.hasError('pattern')) { <mat-error>Adresse IPv4 ou IPv6 invalide.</mat-error> }
        </mat-form-field>
        <mat-form-field class="sw-span-all">
          <mat-label>Description</mat-label>
          <textarea matInput rows="2" formControlName="description" maxlength="255"></textarea>
        </mat-form-field>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button type="submit" form="systemeForm" [disabled]="form.invalid || saving()">
        @if (saving()) { <mat-spinner diameter="16" /> } {{ s ? 'Enregistrer' : 'Ajouter le système' }}
      </button>
    </mat-dialog-actions>
  `,
  styles: `
    form { padding-top: 8px; }
    .sw-banner { margin-bottom: 12px; }
    mat-option mat-icon { margin-right: 8px; }
    mat-spinner { display: inline-block; margin-right: 6px; }
  `,
})
export class SystemeFormDialog {
  private readonly data = inject<SystemeFormData>(MAT_DIALOG_DATA);
  protected readonly s = this.data.systeme;
  private readonly ref = inject<MatDialogRef<SystemeFormDialog, SystemeDto>>(MatDialogRef);
  private readonly api = inject(SystemesApi);
  protected readonly types = this.s && !TYPES_SYSTEME.includes(this.s.typeSysteme) ? [...TYPES_SYSTEME, this.s.typeSysteme] : TYPES_SYSTEME;
  protected readonly info = typeInfo;
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = inject(NonNullableFormBuilder).group({
    nom: [this.s?.nom ?? '', [Validators.required, Validators.maxLength(100)]],
    nomHote: [
      this.s?.nomHote ?? '',
      [Validators.required, Validators.maxLength(255), Validators.pattern(HOSTNAME), uniqueValue(() => this.data.existingHosts)],
    ],
    adresseIP: [this.s?.adresseIP ?? '', [Validators.maxLength(45), Validators.pattern(IP_PATTERN)]],
    typeSysteme: [this.s?.typeSysteme ?? 'LINUX_SERVER', Validators.required],
    description: [this.s?.description ?? '', Validators.maxLength(255)],
  });

  submit(): void {
    if (this.form.invalid || this.saving()) return;
    const v = this.form.getRawValue();
    const body: SystemeRequest = {
      nom: v.nom.trim(),
      nomHote: v.nomHote.trim().toLowerCase(),
      adresseIP: v.adresseIP.trim() || null,
      typeSysteme: v.typeSysteme,
      description: v.description.trim() || null,
    };
    this.saving.set(true);
    this.error.set(null);
    const call: Observable<SystemeDto> = this.s ? this.api.update(this.s.id, body, silent()) : this.api.create(body, silent());
    call.subscribe({
      next: (saved) => this.ref.close(saved),
      error: (e: unknown) => {
        this.saving.set(false);
        if (e instanceof ApiError && e.status === 409) {
          this.form.controls.nomHote.setErrors({ notUnique: true });
          this.form.controls.nomHote.markAsDirty();
        }
        this.error.set(e instanceof ApiError ? e.message : 'Enregistrement impossible.');
      },
    });
  }
}

export function openSystemeForm(dialog: MatDialog, data: SystemeFormData) {
  return dialog.open<SystemeFormDialog, SystemeFormData, SystemeDto>(SystemeFormDialog, { data, width: '640px', maxWidth: '95vw' });
}
