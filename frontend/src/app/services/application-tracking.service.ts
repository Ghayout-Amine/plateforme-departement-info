import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  ApplicationStatus,
  ApplicationTracking,
  ApplicationTrackingRequest,
  ApplicationTrackingUpdate,
} from '../models/application-tracking.model';

// PGDI2026-102 (US67) : favoris et suivi des candidatures de l'étudiant connecté
@Injectable({ providedIn: 'root' })
export class ApplicationTrackingService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/stages/favoris';

  getMine(status?: ApplicationStatus): Observable<ApplicationTracking[]> {
    const params = status ? new HttpParams().set('status', status) : undefined;
    return this.http.get<ApplicationTracking[]>(this.apiUrl, { params });
  }

  /** Ajoute une offre (201) ; si la même URL est déjà suivie, le serveur renvoie l'existante (200). */
  add(request: ApplicationTrackingRequest): Observable<ApplicationTracking> {
    return this.http.post<ApplicationTracking>(this.apiUrl, request);
  }

  update(id: number, changes: ApplicationTrackingUpdate): Observable<ApplicationTracking> {
    return this.http.patch<ApplicationTracking>(`${this.apiUrl}/${id}`, changes);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
