import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { AuthService } from '../../services/auth.service';
import { AssistantWidget } from './assistant-widget';

describe('AssistantWidget', () => {
  let fixture: ComponentFixture<AssistantWidget>;
  let widget: AssistantWidget;
  let http: HttpTestingController;
  const user = signal<any>({ email: 'etu@pgdi.test', firstName: 'Sara', lastName: 'Idrissi', role: 'ETUDIANT' });

  beforeEach(async () => {
    user.set({ email: 'etu@pgdi.test', firstName: 'Sara', lastName: 'Idrissi', role: 'ETUDIANT' });
    await TestBed.configureTestingModule({
      imports: [AssistantWidget],
      providers: [provideHttpClient(), provideHttpClientTesting(), {
        provide: AuthService,
        useValue: { currentUser: () => user(), currentRole: () => user()?.role ?? null, isLoggedIn: () => !!user() }
      }]
    }).compileComponents();
    fixture = TestBed.createComponent(AssistantWidget);
    widget = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  const el = () => fixture.nativeElement as HTMLElement;

  const openWidget = () => {
    widget.toggle();
    http.expectOne('/api/ai/chat/profil').flush({
      role: 'ETUDIANT', configured: true,
      suggestions: ['Quelle est ma moyenne du semestre S3 ?'], capabilities: ['Relevé de notes', 'Mes absences']
    });
    fixture.detectChanges();
  };

  it('s’ouvre avec un message d’accueil, les données accessibles et les suggestions du rôle', () => {
    expect(el().querySelector('.panel')).toBeNull();
    openWidget();
    expect(el().querySelector('.welcome')?.textContent).toContain('Bonjour Sara');
    expect(el().querySelector('.welcome')?.textContent).toContain('Relevé de notes, Mes absences');
    expect(el().querySelectorAll('.chip').length).toBe(1);
  });

  it('envoie une suggestion, affiche l’attente puis la réponse mise en forme', () => {
    openWidget();
    (el().querySelector('.chip') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el().querySelector('.typing')).not.toBeNull();

    const req = http.expectOne('/api/ai/chat');
    expect(req.request.body).toEqual({ message: 'Quelle est ma moyenne du semestre S3 ?', history: [] });
    req.flush({ reply: 'Ta moyenne est de **13,25/20**.\n- Génie logiciel : 14,5', toolsUsed: ['Relevé de notes'], model: 'test' });
    fixture.detectChanges();

    expect(el().querySelector('.typing')).toBeNull();
    expect(el().querySelector('.bubble.user')?.textContent).toContain('moyenne du semestre S3');
    const bot = el().querySelectorAll('.bubble.bot');
    const last = bot[bot.length - 1];
    expect(last.querySelector('strong')?.textContent).toBe('13,25/20');
    expect(last.querySelectorAll('li').length).toBe(1);
    expect(last.querySelector('.sources')?.textContent).toContain('Relevé de notes');
  });

  it('renvoie l’historique au message suivant et affiche les erreurs avec « Réessayer »', () => {
    openWidget();
    widget.draft = 'Bonjour';
    widget.send();
    http.expectOne('/api/ai/chat').flush({ reply: 'Bonjour Sara !', toolsUsed: [], model: 'test' });

    widget.draft = 'Mes absences ?';
    widget.send();
    const second = http.expectOne('/api/ai/chat');
    expect(second.request.body.history).toEqual([
      { role: 'user', content: 'Bonjour' }, { role: 'assistant', content: 'Bonjour Sara !' }
    ]);
    second.flush({ message: 'Limite de 20 demandes IA atteinte.' }, { status: 429, statusText: 'Too Many Requests' });
    fixture.detectChanges();

    const error = el().querySelector('.bubble.bot.error');
    expect(error?.textContent).toContain('Limite de 20 demandes IA atteinte.');
    (error?.querySelector('.link') as HTMLButtonElement).click();
    const retried = http.expectOne('/api/ai/chat');
    expect(retried.request.body.message).toBe('Mes absences ?');
    expect(retried.request.body.history.length).toBe(2);
    retried.flush({ reply: 'Aucune absence.', toolsUsed: ['Mes absences'], model: 'test' });
  });

  it('n’envoie pas un message vide et vide la conversation quand l’utilisateur change', () => {
    openWidget();
    widget.draft = '   ';
    widget.send();
    http.expectNone('/api/ai/chat');

    widget.draft = 'Bonjour';
    widget.send();
    http.expectOne('/api/ai/chat').flush({ reply: 'Salut', toolsUsed: [], model: 'test' });
    expect(widget.entries().length).toBe(2);

    user.set({ email: 'prof@pgdi.test', firstName: 'Karim', lastName: 'Alaoui', role: 'ENSEIGNANT' });
    fixture.detectChanges();
    expect(widget.entries().length).toBe(0);
    expect(widget.open()).toBe(false);
  });
});
