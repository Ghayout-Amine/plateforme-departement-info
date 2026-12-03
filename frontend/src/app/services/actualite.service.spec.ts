import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActualiteService } from './actualite.service';

describe('ActualiteService (PGDI2026-99)', () => {
  let service: ActualiteService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ActualiteService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('envoie le fichier en multipart sur /departement/{id}/media', () => {
    const file = new File(['GIF89a'], 'affiche.gif', { type: 'image/gif' });
    service.uploadMedia(7, file).subscribe();
    const req = http.expectOne('/api/actualites/departement/7/media');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toBeInstanceOf(FormData);
    expect(req.request.body.get('file')).toBe(file);
    req.flush({});
  });

  it('retire le média et envoie le lien externe avec l’annonce', () => {
    service.removeMedia(7).subscribe();
    const remove = http.expectOne('/api/actualites/departement/7/media');
    expect(remove.request.method).toBe('DELETE');
    remove.flush({});

    service.createAnnouncement({
      title: 'JPO', content: 'Programme', priority: 'IMPORTANTE', pinned: true,
      mediaType: 'VIDEO', mediaUrl: 'https://youtu.be/dQw4w9WgXcQ'
    }).subscribe();
    const create = http.expectOne('/api/actualites/departement');
    expect(create.request.method).toBe('POST');
    expect(create.request.body.mediaUrl).toBe('https://youtu.be/dQw4w9WgXcQ');
    expect(create.request.body.mediaType).toBe('VIDEO');
    create.flush({});
  });
});
