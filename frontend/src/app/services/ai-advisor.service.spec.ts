import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AiAdvisorService, aiErrorMessage } from './ai-advisor.service';

describe('AiAdvisorService (PGDI2026-105)', () => {
  let service: AiAdvisorService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(AiAdvisorService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('appelle les 4 actions IA sur /api/ai/advisor', () => {
    service.summarizeArticle({ link: 'https://dev.to/a', title: 'A', source: 'Dev.to' }).subscribe();
    const summary = http.expectOne('/api/ai/advisor/veille/resume');
    expect(summary.request.method).toBe('POST');
    expect(summary.request.body.link).toBe('https://dev.to/a');
    summary.flush({});

    service.suggestContactReply(42).subscribe();
    http.expectOne(r => r.method === 'POST' && r.url === '/api/ai/advisor/contact/42/suggestion').flush({});

    service.analyzeOffer({ title: 'Stage Java' }).subscribe();
    http.expectOne(r => r.method === 'POST' && r.url === '/api/ai/advisor/offres/compatibilite').flush({});

    service.suggestStaffing(7, { defenseDate: '2026-12-15', startTime: '09:00', endTime: '10:30' }).subscribe();
    const staffing = http.expectOne('/api/ai/advisor/stages/7/encadrement');
    expect(staffing.request.body.startTime).toBe('09:00');
    staffing.flush({});
  });

  it('traduit les erreurs HTTP en messages lisibles', () => {
    expect(aiErrorMessage({ status: 429, error: { message: 'Limite atteinte. Réessayez dans 3 minutes.' } }))
      .toBe('Limite atteinte. Réessayez dans 3 minutes.');
    expect(aiErrorMessage({ status: 503 })).toContain('indisponible');
    expect(aiErrorMessage({ status: 403 })).toContain('pas disponible');
    expect(aiErrorMessage({ status: 0 })).toContain('injoignable');
    expect(aiErrorMessage(undefined)).toContain('Serveur injoignable');
  });
});
