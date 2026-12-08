import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
import { AppNotification, NotificationPage } from '../models/notification.model';

// PGDI2026-106 : l'utilisateur est lu côté serveur dans le JWT, on n'envoie jamais d'identifiant d'utilisateur
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/notifications';

  private readonly unreadSignal = signal(0);
  /** Compteur du badge de la cloche. */
  readonly unreadCount = this.unreadSignal.asReadonly();

  list(page = 0, size = 20): Observable<NotificationPage> {
    return this.http
      .get<NotificationPage>(this.apiUrl, { params: { page, size } })
      .pipe(tap((result) => this.unreadSignal.set(result.unreadCount)));
  }

  /** Met à jour le badge ; une erreur réseau est ignorée (la cloche reste sur sa dernière valeur). */
  refreshUnread(): void {
    this.http.get<{ count: number }>(`${this.apiUrl}/unread-count`).subscribe({
      next: (res) => this.unreadSignal.set(res.count),
      error: () => {},
    });
  }

  markRead(id: number): Observable<AppNotification> {
    return this.http
      .patch<AppNotification>(`${this.apiUrl}/${id}/read`, {})
      .pipe(tap(() => this.refreshUnread()));
  }

  markAllRead(): Observable<{ updated: number }> {
    return this.http
      .patch<{ updated: number }>(`${this.apiUrl}/read-all`, {})
      .pipe(tap(() => this.unreadSignal.set(0)));
  }

  /** À la déconnexion : le prochain utilisateur ne doit pas voir le badge du précédent. */
  reset(): void {
    this.unreadSignal.set(0);
  }
}
