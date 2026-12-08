import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  AssistantChatResponse,
  AssistantProfile,
  ChatTurn
} from '../models/assistant.model';

// Assistant PGDI : le rôle et l'utilisateur sont lus côté serveur dans le JWT
@Injectable({ providedIn: 'root' })
export class AssistantService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/ai/chat';

  profile(): Observable<AssistantProfile> {
    return this.http.get<AssistantProfile>(`${this.apiUrl}/profil`);
  }

  chat(message: string, history: ChatTurn[]): Observable<AssistantChatResponse> {
    return this.http.post<AssistantChatResponse>(this.apiUrl, { message, history });
  }
}
