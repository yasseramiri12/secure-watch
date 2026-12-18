import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from './api-base';
import { RegleDetectionDto, RegleDetectionRequest, SystemeDto, SystemeRequest } from './models';

/** /api/systemes (SystemeResource) */
@Injectable({ providedIn: 'root' })
export class SystemesApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL);
  list() {
    return this.http.get<SystemeDto[]>(`${this.base}/systemes`);
  }
  get(id: number, context?: HttpContext) {
    return this.http.get<SystemeDto>(`${this.base}/systemes/${id}`, { context });
  }
  create(body: SystemeRequest, context?: HttpContext) {
    return this.http.post<SystemeDto>(`${this.base}/systemes`, body, { context });
  }
  update(id: number, body: SystemeRequest, context?: HttpContext) {
    return this.http.put<SystemeDto>(`${this.base}/systemes/${id}`, body, { context });
  }
}

/** /api/regles (RegleDetectionResource) */
@Injectable({ providedIn: 'root' })
export class ReglesApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL);
  list() {
    return this.http.get<RegleDetectionDto[]>(`${this.base}/regles`);
  }
  get(id: number, context?: HttpContext) {
    return this.http.get<RegleDetectionDto>(`${this.base}/regles/${id}`, { context });
  }
  create(body: RegleDetectionRequest, context?: HttpContext) {
    return this.http.post<RegleDetectionDto>(`${this.base}/regles`, body, { context });
  }
  update(id: number, body: RegleDetectionRequest, context?: HttpContext) {
    return this.http.put<RegleDetectionDto>(`${this.base}/regles/${id}`, body, { context });
  }
  setActive(id: number, active: boolean) {
    return this.http.post<void>(`${this.base}/regles/${id}/${active ? 'activer' : 'desactiver'}`, null);
  }
  delete(id: number) {
    return this.http.delete<void>(`${this.base}/regles/${id}`);
  }
}
