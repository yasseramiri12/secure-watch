import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from './api-base';
import { silent } from '../http/http-context';
import { ChangerMotDePasseRequest, ConnexionRequest, ConnexionResponse, UtilisateurDto } from './models';

/** /api/auth (AuthResource) */
@Injectable({ providedIn: 'root' })
export class AuthApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL);

  login(body: ConnexionRequest) {
    return this.http.post<ConnexionResponse>(`${this.base}/auth/login`, body, { context: silent() });
  }

  me() {
    return this.http.get<UtilisateurDto>(`${this.base}/auth/me`);
  }

  /** Requires the backend endpoint GET /api/auth/me/permissions (added with this front-end). */
  myPermissions() {
    return this.http.get<string[]>(`${this.base}/auth/me/permissions`);
  }

  /** PUT /api/utilisateurs/me/mot-de-passe — errors are rendered inline by the profile page. */
  changePassword(body: ChangerMotDePasseRequest) {
    return this.http.put<void>(`${this.base}/utilisateurs/me/mot-de-passe`, body, { context: silent() });
  }
}
