import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AssistantService } from './assistant.service';

describe('AssistantService', () => {
  let service: AssistantService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(AssistantService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('envoie la question et l’historique sur POST /api/ai/chat', () => {
    const history = [{ role: 'user' as const, content: 'Bonjour' }, { role: 'assistant' as const, content: 'Bonjour !' }];
    service.chat('Ma moyenne du S3 ?', history).subscribe(r => expect(r.reply).toBe('13,25/20'));
    const req = http.expectOne('/api/ai/chat');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ message: 'Ma moyenne du S3 ?', history });
    req.flush({ reply: '13,25/20', toolsUsed: ['Relevé de notes'], model: 'test' });
  });

  it('lit le profil du rôle connecté', () => {
    service.profile().subscribe(p => expect(p.capabilities).toContain('Tableau de bord'));
    const req = http.expectOne('/api/ai/chat/profil');
    expect(req.request.method).toBe('GET');
    req.flush({ role: 'ADMIN', configured: true, suggestions: [], capabilities: ['Tableau de bord'] });
  });
});
