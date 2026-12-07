import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { InternshipService } from './internship.service';

describe('InternshipService : soutenances (PGDI2026-100)', () => {
  let service: InternshipService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(InternshipService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('planifie la soutenance avec le jury en PUT /api/internships/{id}/defense', () => {
    service
      .planDefense(5, {
        defenseDate: '2026-12-20',
        startTime: '10:00',
        endTime: '11:00',
        mode: 'ONSITE',
        salleId: 3,
        jury: [
          { teacherId: 8, role: 'PRESIDENT' },
          { teacherId: 9, role: 'EXAMINER' },
        ],
      })
      .subscribe();
    const req = http.expectOne('/api/internships/5/defense');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body.jury.length).toBe(2);
    expect(req.request.body.jury[0]).toEqual({ teacherId: 8, role: 'PRESIDENT' });
    req.flush({});
  });

  it('envoie la note finale en PUT /defense/result', () => {
    service.recordDefenseResult(5, 15.5).subscribe();
    const req = http.expectOne('/api/internships/5/defense/result');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ finalScore: 15.5 });
    req.flush({});
  });

  it('annule la soutenance en DELETE', () => {
    service.cancelDefense(5).subscribe();
    const req = http.expectOne('/api/internships/5/defense');
    expect(req.request.method).toBe('DELETE');
    req.flush({});
  });

  it('télécharge les PDF par HttpClient avec les en-têtes de fichier', () => {
    service.downloadDefensePv(5).subscribe(response =>
      expect(response.headers.get('Content-Disposition')).toContain('PV_soutenance_PFE_5.pdf'));
    const pv = http.expectOne('/api/internships/5/defense/export/pv');
    expect(pv.request.responseType).toBe('blob');
    pv.flush(new Blob(['%PDF']), { headers: { 'Content-Disposition': 'attachment; filename="PV_soutenance_PFE_5.pdf"' } });

    service.downloadDefenseAttestation(5).subscribe(response =>
      expect(response.headers.get('Content-Disposition')).toContain('Attestation_soutenance_PFE_5.pdf'));
    const attestation = http.expectOne('/api/internships/5/defense/export/attestation');
    attestation.flush(new Blob(['%PDF']), { headers: { 'Content-Disposition': 'attachment; filename="Attestation_soutenance_PFE_5.pdf"' } });
  });

  it('lit les stages encadrés par l’enseignant connecté', () => {
    service.getSupervised().subscribe((list) => expect(list.length).toBe(0));
    const req = http.expectOne('/api/internships/supervised');
    expect(req.request.method).toBe('GET');
    req.flush([]);
  });
});
