import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ContactService } from './contact.service';

describe('ContactService (PGDI2026-99)', () => {
  let service: ContactService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ContactService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lit les messages reçus avec le statut, la page et le tri', () => {
    service.getMessages('NEW', 2, 10).subscribe(page => expect(page.totalElements).toBe(0));
    const req = http.expectOne(r => r.url === '/api/contact');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('status')).toBe('NEW');
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('size')).toBe('10');
    expect(req.request.params.get('sort')).toBe('createdAt,desc');
    req.flush({ content: [], totalElements: 0, totalPages: 0, number: 2, size: 10 });
  });

  it('n’envoie pas de statut pour « tous les messages »', () => {
    service.getMessages(null).subscribe();
    const req = http.expectOne(r => r.url === '/api/contact');
    expect(req.request.params.has('status')).toBe(false);
    req.flush({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 10 });
  });

  it('marque un message comme lu avec PUT /api/contact/{id}/read', () => {
    service.markAsRead(5).subscribe();
    const req = http.expectOne('/api/contact/5/read');
    expect(req.request.method).toBe('PUT');
    req.flush({});
  });
});
