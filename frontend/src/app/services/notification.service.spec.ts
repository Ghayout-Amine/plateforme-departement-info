import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { NotificationService } from './notification.service';

describe('NotificationService (PGDI2026-106)', () => {
  let service: NotificationService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(NotificationService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('liste paginée : appelle /api/notifications et met à jour le badge', () => {
    service.list(2, 10).subscribe();
    const req = http.expectOne((r) => r.url === '/api/notifications');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('size')).toBe('10');
    req.flush({ content: [], page: 2, size: 10, totalElements: 0, totalPages: 0, unreadCount: 5 });
    expect(service.unreadCount()).toBe(5);
  });

  it('refreshUnread : lit le compteur de non lues', () => {
    service.refreshUnread();
    http.expectOne('/api/notifications/unread-count').flush({ count: 3 });
    expect(service.unreadCount()).toBe(3);
  });

  it('refreshUnread : une erreur réseau garde la dernière valeur', () => {
    service.refreshUnread();
    http.expectOne('/api/notifications/unread-count').flush({ count: 2 });
    service.refreshUnread();
    http.expectOne('/api/notifications/unread-count').flush('erreur', { status: 500, statusText: 'KO' });
    expect(service.unreadCount()).toBe(2);
  });

  it('markRead : PATCH sur la notification puis rafraîchit le badge', () => {
    service.markRead(12).subscribe();
    const req = http.expectOne('/api/notifications/12/read');
    expect(req.request.method).toBe('PATCH');
    req.flush({ id: 12, read: true });
    http.expectOne('/api/notifications/unread-count').flush({ count: 0 });
    expect(service.unreadCount()).toBe(0);
  });

  it('markAllRead : PATCH /read-all et badge remis à zéro', () => {
    service.refreshUnread();
    http.expectOne('/api/notifications/unread-count').flush({ count: 4 });
    service.markAllRead().subscribe();
    const req = http.expectOne('/api/notifications/read-all');
    expect(req.request.method).toBe('PATCH');
    req.flush({ updated: 4 });
    expect(service.unreadCount()).toBe(0);
  });

  it('reset : vide le badge (changement d\'utilisateur)', () => {
    service.refreshUnread();
    http.expectOne('/api/notifications/unread-count').flush({ count: 9 });
    service.reset();
    expect(service.unreadCount()).toBe(0);
  });
});
