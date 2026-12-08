import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../../services/auth.service';
import { ContactMessages } from './contact-messages';

const message = (id: number, status: 'NEW' | 'READ') => ({
  id, fullName: 'Sara Idrissi', email: 'sara@exemple.ma', subject: 'Inscription Master',
  message: 'Bonjour, quelles sont les dates d’inscription ?', status, createdAt: '2026-12-02T10:30:00'
});

describe('ContactMessages (PGDI2026-99)', () => {
  let fixture: ComponentFixture<ContactMessages>;
  let http: HttpTestingController;

  const setup = async (role: string) => {
    await TestBed.configureTestingModule({
      imports: [ContactMessages],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { currentRole: () => role, isLoggedIn: () => true } }]
    }).compileComponents();
    fixture = TestBed.createComponent(ContactMessages);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  };

  afterEach(() => http.verify());

  it('liste les messages et marque un message comme lu', async () => {
    await setup('CHEF_DEPARTEMENT');
    http.expectOne(r => r.url === '/api/contact' && r.params.get('size') === '10')
      .flush({ content: [message(1, 'NEW')], totalElements: 1, totalPages: 1, number: 0, size: 10 });
    http.expectOne(r => r.url === '/api/contact' && r.params.get('size') === '1')
      .flush({ content: [], totalElements: 1, totalPages: 1, number: 0, size: 1 });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Inscription Master');
    expect(el.querySelector('.unread')?.textContent).toContain('1 non lu');

    (el.querySelector('.summary') as HTMLButtonElement).click();
    fixture.detectChanges();
    (el.querySelector('.actions .primary-button') as HTMLButtonElement).click();
    const put = http.expectOne('/api/contact/1/read');
    expect(put.request.method).toBe('PUT');
    put.flush(message(1, 'READ'));
    fixture.detectChanges();

    expect(el.querySelector('.status')?.textContent).toContain('Lu');
    expect(el.querySelector('.unread')?.textContent).toContain('0 non lu');
  });

  it('PGDI2026-105 : suggère une réponse IA, affiche la catégorie et prépare un e-mail modifiable', async () => {
    await setup('ADMIN');
    http.expectOne(r => r.url === '/api/contact' && r.params.get('size') === '10')
      .flush({ content: [message(1, 'NEW')], totalElements: 1, totalPages: 1, number: 0, size: 10 });
    http.expectOne(r => r.url === '/api/contact' && r.params.get('size') === '1')
      .flush({ content: [], totalElements: 1, totalPages: 1, number: 0, size: 1 });
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    (el.querySelector('.summary') as HTMLButtonElement).click();
    fixture.detectChanges();
    (el.querySelector('.actions .ai-action') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.querySelector('app-ai-panel .ai-loading')).not.toBeNull();

    http.expectOne(r => r.method === 'POST' && r.url === '/api/ai/advisor/contact/1/suggestion').flush({
      messageId: 1, category: 'INSCRIPTION', categoryLabel: 'Inscription & admission', priority: 'HAUTE',
      summary: 'Demande des dates d’inscription.', replySubject: 'Re : Inscription Master',
      replyDraft: 'Bonjour Sara,\nLes inscriptions ouvrent bientôt.', model: 'llama-test', cached: false,
      generatedAt: '2026-12-08T10:00:00'
    });
    fixture.detectChanges();

    expect(el.querySelector('.subject .ai-cat')?.textContent).toContain('Inscription & admission');
    expect((el.querySelector('.ai-draft') as HTMLTextAreaElement).value).toContain('Bonjour Sara');
    const gmail = el.querySelector('app-ai-panel a.primary-button') as HTMLAnchorElement;
    expect(gmail.getAttribute('href')).toContain('https://mail.google.com/mail/?view=cm');
    expect(gmail.getAttribute('href')).toContain('to=' + encodeURIComponent('sara@exemple.ma'));
    expect(gmail.getAttribute('target')).toBe('_blank');

    // le brouillon modifié est repris dans les liens de rédaction
    const draft = el.querySelector('.ai-draft') as HTMLTextAreaElement;
    draft.value = 'Bonjour Sara, texte relu.';
    draft.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(gmail.getAttribute('href')).toContain(encodeURIComponent('Bonjour Sara, texte relu.'));
    const links = Array.from(el.querySelectorAll('app-ai-panel a')).map(a => a.getAttribute('href') ?? '');
    expect(links.some(h => h.startsWith('mailto:sara@exemple.ma'))).toBe(true);
    expect(links.some(h => h.startsWith('https://outlook.office.com/'))).toBe(true);
  });

  it('refuse l’accès aux étudiants sans appeler l’API', async () => {
    await setup('ETUDIANT');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('réservée à l’administration');
  });
});
