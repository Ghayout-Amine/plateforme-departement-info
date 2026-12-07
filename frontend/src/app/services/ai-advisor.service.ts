import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  AiStatus,
  ArticleSummary,
  ArticleSummaryRequest,
  ContactReplySuggestion,
  OfferAnalysis,
  OfferAnalysisRequest,
  StaffingRequest,
  StaffingSuggestion,
} from '../models/ai-advisor.model';

// PGDI2026-105 : actions IA en un clic (AiAdvisorController)
@Injectable({ providedIn: 'root' })
export class AiAdvisorService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/ai/advisor';

  status(): Observable<AiStatus> {
    return this.http.get<AiStatus>(`${this.apiUrl}/status`);
  }

  summarizeArticle(article: ArticleSummaryRequest): Observable<ArticleSummary> {
    return this.http.post<ArticleSummary>(`${this.apiUrl}/veille/resume`, article);
  }

  suggestContactReply(messageId: number): Observable<ContactReplySuggestion> {
    return this.http.post<ContactReplySuggestion>(`${this.apiUrl}/contact/${messageId}/suggestion`, {});
  }

  analyzeOffer(offer: OfferAnalysisRequest): Observable<OfferAnalysis> {
    return this.http.post<OfferAnalysis>(`${this.apiUrl}/offres/compatibilite`, offer);
  }

  suggestStaffing(internshipId: number, slot: StaffingRequest = {}): Observable<StaffingSuggestion> {
    return this.http.post<StaffingSuggestion>(`${this.apiUrl}/stages/${internshipId}/encadrement`, slot);
  }
}

/** Message lisible pour une erreur d'appel IA (quota, service non configuré, droits…). */
export function aiErrorMessage(err: { status?: number; error?: { message?: string } } | null | undefined): string {
  const status = err?.status ?? 0;
  const serverMessage = err?.error?.message;
  if (status === 401) return 'Connectez-vous pour utiliser l’assistant IA.';
  if (status === 403) return 'Cette action IA n’est pas disponible pour votre profil.';
  if (status === 429) return serverMessage ?? 'Trop de demandes IA : réessayez dans quelques minutes.';
  if (status === 503) return serverMessage ?? 'Le service IA est momentanément indisponible.';
  if (status === 0) return 'Serveur injoignable : vérifiez votre connexion.';
  return serverMessage ?? 'L’analyse IA a échoué. Réessayez.';
}
