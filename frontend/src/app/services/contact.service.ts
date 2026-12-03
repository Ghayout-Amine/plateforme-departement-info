import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  ContactMessage,
  ContactMessageStatus,
  PageResponse,
  ReceivedContactMessage
} from '../models/contact.model';

@Injectable({ providedIn: 'root' })
export class ContactService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/contact';

  envoyer(message: ContactMessage): Observable<unknown> {
    return this.http.post(this.apiUrl, message);
  }

  // PGDI2026-99 : GET /api/contact (ADMIN, CHEF_DEPARTEMENT), les plus récents d'abord
  getMessages(status: ContactMessageStatus | null, page = 0, size = 10): Observable<PageResponse<ReceivedContactMessage>> {
    let params = new HttpParams()
      .set('page', page)
      .set('size', size)
      .set('sort', 'createdAt,desc');
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<PageResponse<ReceivedContactMessage>>(this.apiUrl, { params });
  }

  // PGDI2026-99 : PUT /api/contact/{id}/read
  markAsRead(id: number): Observable<ReceivedContactMessage> {
    return this.http.put<ReceivedContactMessage>(`${this.apiUrl}/${id}/read`, {});
  }
}
