import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL, params } from './api-base';
import {
  CommentaireDto,
  CreerIncidentRequest,
  HistoriqueIncidentDto,
  IncidentDto,
  OffsetPage,
  PrioriteIncident,
  StatutIncident,
} from './models';

/** /api/incidents (IncidentResource) */
@Injectable({ providedIn: 'root' })
export class IncidentsApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL);
  private url(id?: number, sub = '') {
    return `${this.base}/incidents${id !== undefined ? `/${id}` : ''}${sub}`;
  }

  list(filter: { statut?: StatutIncident | null } & OffsetPage) {
    return this.http.get<IncidentDto[]>(this.url(), {
      params: params({ statut: filter.statut, debut: filter.debut, taille: filter.taille }),
    });
  }
  get(id: number, context?: HttpContext) {
    return this.http.get<IncidentDto>(this.url(id), { context });
  }
  create(body: CreerIncidentRequest, context?: HttpContext) {
    return this.http.post<IncidentDto>(this.url(), body, { context });
  }
  assign(id: number, analysteId: number) {
    return this.http.put<void>(this.url(id, '/assignation'), { analysteId });
  }
  setStatus(id: number, statut: StatutIncident) {
    return this.http.put<void>(this.url(id, '/statut'), { statut });
  }
  setPriority(id: number, priorite: PrioriteIncident) {
    return this.http.put<void>(this.url(id, '/priorite'), { priorite });
  }
  close(id: number) {
    return this.http.post<void>(this.url(id, '/cloturer'), null);
  }
  comments(id: number) {
    return this.http.get<CommentaireDto[]>(this.url(id, '/commentaires'));
  }
  addComment(id: number, contenu: string) {
    return this.http.post<CommentaireDto>(this.url(id, '/commentaires'), { contenu });
  }
  history(id: number) {
    return this.http.get<HistoriqueIncidentDto[]>(this.url(id, '/historique'));
  }
  stats() {
    return this.http.get<Partial<Record<StatutIncident, number>>>(this.url(undefined, '/statistiques'));
  }
}
