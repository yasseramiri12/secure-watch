import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL, params } from './api-base';
import { AlerteDto, OffsetPage, SeveriteAlerte } from './models';

/** /api/alertes (AlerteResource) */
@Injectable({ providedIn: 'root' })
export class AlertesApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL);

  list(filter: { severite?: SeveriteAlerte | null } & OffsetPage) {
    return this.http.get<AlerteDto[]>(`${this.base}/alertes`, {
      params: params({ severite: filter.severite, debut: filter.debut, taille: filter.taille }),
    });
  }

  get(id: number, context?: HttpContext) {
    return this.http.get<AlerteDto>(`${this.base}/alertes/${id}`, { context });
  }

  stats() {
    return this.http.get<Partial<Record<SeveriteAlerte, number>>>(`${this.base}/alertes/statistiques`);
  }
}
