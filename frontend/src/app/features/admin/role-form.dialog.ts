import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ErrorStateMatcher, ShowOnDirtyErrorStateMatcher } from '@angular/material/core';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { Observable } from 'rxjs';
import { RolesApi } from '../../core/api/admin.api';
import { RoleDto } from '../../core/api/models';
import { ApiError } from '../../core/http/error.interceptor';
import { silent } from '../../core/http/http-context';
import { ROLE_CODE_PATTERN, uniqueValue } from '../../core/util/validators';

export interface RoleFormData {
  role: RoleDto | null;
  existingCodes: string[];
}

@Component({
  selector: 'sw-role-form',
  imports: [ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule, MatProgressSpinnerModule],
  providers: [{ provide: ErrorStateMatcher, useClass: ShowOnDirtyErrorStateMatcher }],
  template: `
    <h2 mat-dialog-title class="sw-dialog-title"><mat-icon>admin_panel_settings</mat-icon>{{ role ? 'Modifier le rôle' : 'Nouveau rôle' }}</h2>
    <mat-dialog-content>
      @if (error()) { <div class="sw-banner error" role="alert"><mat-icon>error</mat-icon><span>{{ error() }}</span></div> }
      <form [formGroup]="form" id="roleForm" (ngSubmit)="submit()" class="col">
        <mat-form-field>
          <mat-label>Code</mat-label>
          <input matInput formControlName="code" class="sw-mono" required maxlength="50" (input)="upper()" autocomplete="off" spellcheck="false" [attr.cdkFocusInitial]="role ? null : ''" />
          <mat-hint>{{ role ? 'Le code n’est pas modifiable.' : 'Majuscules, chiffres et _ ; 3 à 50 caractères, commence par une lettre (ex. SOC_N2)' }}</mat-hint>
          @if (form.controls.code.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
          @else if (form.controls.code.hasError('pattern')) { <mat-error>Format attendu : ^[A-Z][A-Z0-9_]{{ '{' }}2,49{{ '}' }}$</mat-error> }
          @else if (form.controls.code.hasError('notUnique')) { <mat-error>Ce code de rôle existe déjà.</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>Libellé</mat-label>
          <input matInput formControlName="libelle" required maxlength="255" />
          @if (form.controls.libelle.hasError('required') || form.controls.libelle.hasError('blank')) { <mat-error>Le libellé ne peut pas être vide.</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>Description</mat-label>
          <textarea matInput formControlName="description" rows="3" maxlength="255"></textarea>
        </mat-form-field>
      </form>
      @if (!role) { <p class="sw-muted small">Le rôle est créé sans permission : attribuez-les ensuite dans la matrice.</p> }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button type="submit" form="roleForm" [disabled]="form.invalid || saving() || (role && form.pristine)">
        @if (saving()) { <mat-spinner diameter="16" /> } {{ role ? 'Enregistrer' : 'Créer le rôle' }}
      </button>
    </mat-dialog-actions>
  `,
  styles: `.col { display: flex; flex-direction: column; padding-top: 8px; } .sw-banner { margin-bottom: 12px; } .small { font-size: 12px; }
    mat-spinner { display: inline-block; margin-right: 6px; }`,
})
export class RoleFormDialog {
  private readonly data = inject<RoleFormData>(MAT_DIALOG_DATA);
  protected readonly role = this.data.role;
  private readonly ref = inject<MatDialogRef<RoleFormDialog, RoleDto>>(MatDialogRef);
  private readonly api = inject(RolesApi);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly form = inject(NonNullableFormBuilder).group({
    code: [
      { value: this.role?.code ?? '', disabled: !!this.role },
      [Validators.required, Validators.pattern(ROLE_CODE_PATTERN), uniqueValue(() => this.data.existingCodes)],
    ],
    libelle: [this.role?.libelle ?? '', [Validators.required, Validators.maxLength(255), Validators.pattern(/\S/)]],
    description: [this.role?.description ?? '', Validators.maxLength(255)],
  });

  protected upper(): void {
    const c = this.form.controls.code;
    const v = c.value.toUpperCase().replace(/[\s-]+/g, '_');
    if (v !== c.value) c.setValue(v);
  }

  submit(): void {
    if (this.form.invalid || this.saving()) return;
    const v = this.form.getRawValue();
    const description = v.description.trim() || null;
    this.saving.set(true);
    this.error.set(null);
    const call: Observable<RoleDto> = this.role
      ? this.api.update(this.role.id, { libelle: v.libelle.trim(), description }, silent())
      : this.api.create({ code: v.code, libelle: v.libelle.trim(), description }, silent());
    call.subscribe({
      next: (r) => this.ref.close(r),
      error: (e: unknown) => {
        this.saving.set(false);
        if (e instanceof ApiError && e.status === 409) this.form.controls.code.setErrors({ notUnique: true });
        this.error.set(e instanceof ApiError ? e.message : 'Enregistrement impossible.');
      },
    });
  }
}

export function openRoleForm(dialog: MatDialog, data: RoleFormData) {
  return dialog.open<RoleFormDialog, RoleFormData, RoleDto>(RoleFormDialog, { data, width: '520px', maxWidth: '95vw' });
}
