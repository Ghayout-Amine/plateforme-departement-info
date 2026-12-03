import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ResourceService } from './resource.service';

describe('ResourceService (PGDI2026-101)', () => {
  let service: ResourceService;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ResourceService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('loads resources with module and type filters', () => {
    service.list(12, 'TP').subscribe(items => expect(items).toEqual([]));
    const req = http.expectOne(request => request.url === '/api/ressources' && request.params.get('moduleId') === '12' && request.params.get('type') === 'TP');
    expect(req.request.method).toBe('GET');
    req.flush([]);
  });

  it('submits a multipart upload with visibility, filters, and file', () => {
    const file = new File(['%PDF-1.7'], 'cours.pdf', { type: 'application/pdf' });
    service.create({ title: 'Cours', description: '', type: 'COURSE', moduleId: 4, published: false, file, externalUrl: '' }).subscribe();
    const req = http.expectOne('/api/ressources');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toBeInstanceOf(FormData);
    expect(req.request.body.get('moduleId')).toBe('4');
    expect(req.request.body.get('published')).toBe('false');
    expect(req.request.body.get('file')).toBe(file);
    req.flush({});
  });

  it('downloads blobs and supports metadata update and delete', () => {
    service.download(9).subscribe(blob => expect(blob.size).toBe(3));
    const download = http.expectOne('/api/ressources/9/download');
    expect(download.request.responseType).toBe('blob');
    download.flush(new Blob(['pdf']));

    service.update(9, { title: 'Nouveau titre', description: null, type: 'TD', published: true }).subscribe();
    const update = http.expectOne('/api/ressources/9');
    expect(update.request.method).toBe('PUT');
    update.flush({});

    service.delete(9).subscribe();
    const remove = http.expectOne('/api/ressources/9');
    expect(remove.request.method).toBe('DELETE');
    remove.flush(null);
  });
});
