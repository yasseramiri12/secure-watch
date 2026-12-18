import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from './api-base';
import {
  CreerRoleRequest,
  CreerUtilisateurRequest,
  ModifierProfilRequest,
  ModifierRoleRequest,
  PermissionDto,
  RoleDto,
  UtilisateurDto,
} from './models';

/** /api/utilisateurs (UserResource) */
@Injectable({ providedIn: 'root' })
export class UtilisateursApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL);
  private url(id?: number, sub = '') {
    return `${this.base}/utilisateurs${id !== undefined ? `/${id}` : ''}${sub}`;
  }

  /** USER_READ */
  list() {
    return this.http.get<UtilisateurDto[]>(this.url());
  }
  /** USER_READ */
  get(id: number) {
    return this.http.get<UtilisateurDto>(this.url(id));
  }
  /** USER_CREATE — 201 + UtilisateurDto */
  create(body: CreerUtilisateurRequest, context?: HttpContext) {
    return this.http.post<UtilisateurDto>(this.url(), body, { context });
  }
  /** USER_UPDATE */
  updateProfile(id: number, body: ModifierProfilRequest, context?: HttpContext) {
    return this.http.put<UtilisateurDto>(this.url(id, '/profil'), body, { context });
  }
  /** USER_UPDATE — the server refuses to deactivate oneself or the last administrator. */
  setActive(id: number, actif: boolean) {
    return this.http.post<void>(this.url(id, actif ? '/activer' : '/desactiver'), null);
  }
  /** USER_ROLE_ASSIGN — the server refuses changes to one's own roles. */
  assignRole(id: number, codeRole: string) {
    return this.http.post<void>(this.url(id, '/roles'), { codeRole });
  }
  /** USER_ROLE_ASSIGN */
  removeRole(id: number, codeRole: string) {
    return this.http.delete<void>(this.url(id, `/roles/${encodeURIComponent(codeRole)}`));
  }
}

/** /api/roles (RoleResource) */
@Injectable({ providedIn: 'root' })
export class RolesApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL);

  /** ROLE_READ */
  list() {
    return this.http.get<RoleDto[]>(`${this.base}/roles`);
  }
  /** ROLE_MANAGE — 201 + RoleDto */
  create(body: CreerRoleRequest, context?: HttpContext) {
    return this.http.post<RoleDto>(`${this.base}/roles`, body, { context });
  }
  /** ROLE_MANAGE */
  update(id: number, body: ModifierRoleRequest, context?: HttpContext) {
    return this.http.put<RoleDto>(`${this.base}/roles/${id}`, body, { context });
  }
  /** ROLE_MANAGE — system roles and roles still assigned cannot be deleted. */
  delete(id: number) {
    return this.http.delete<void>(`${this.base}/roles/${id}`);
  }
  /** ROLE_MANAGE — full replacement of the role's permission codes. */
  setPermissions(id: number, permissions: string[], context?: HttpContext) {
    return this.http.put<RoleDto>(`${this.base}/roles/${id}/permissions`, { permissions }, { context });
  }
}

/** /api/permissions (PermissionResource) */
@Injectable({ providedIn: 'root' })
export class PermissionsApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL);

  /** PERMISSION_READ */
  list() {
    return this.http.get<PermissionDto[]>(`${this.base}/permissions`);
  }
}
