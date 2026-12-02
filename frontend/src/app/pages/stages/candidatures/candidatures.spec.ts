import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { Candidatures } from './candidatures';
import { AuthService } from '../../../services/auth.service';
import { ApplicationTracking } from '../../../models/application-tracking.model';

const item = (id: number, status: ApplicationTracking['status'], title: string): ApplicationTracking => ({
  id, title, company: 'Acme', location: 'Oujda', url: `https://x/${id}`, source: 'Jooble', externalId: null,
  snippet: null, postedDate: null, status, appliedAt: status === 'TO_REVIEW' ? null : '2026-11-30',
  nextStepAt: null, notes: null, createdAt: '2026-11-29T10:00:00', updatedAt: '2026-11-29T10:00:00',
});

describe('PGDI2026-102 : page Mes candidatures', () => {
  let fixture: ComponentFixture<Candidatures>;
  let component: Candidatures;
  let httpMock: HttpTestingController;

  const setup = async (role: string | null) => {
    await TestBed.configureTestingModule({
      imports: [Candidatures],
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { currentRole: () => role, currentUser: () => null, isLoggedIn: () => !!role } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(Candidatures);
    component = fixture.componentInstance;
    httpMock = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  };

  afterEach(() => httpMock.verify());

  it('charge les offres suivies de l’étudiant et affiche le pipeline', async () => {
    await setup('ETUDIANT');
    httpMock.expectOne('/api/stages/favoris').flush([item(1, 'TO_REVIEW', 'Stage Java'), item(2, 'SENT', 'Stage Data')]);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelectorAll('article.item').length).toBe(2);
    expect(el.querySelector('.pipeline .stage.all strong')?.textContent).toBe('2');
    expect(component.appliedCount()).toBe(1);
  });

  it('« J’ai postulé » envoie un PATCH et met la carte à jour', async () => {
    await setup('ETUDIANT');
    httpMock.expectOne('/api/stages/favoris').flush([item(1, 'TO_REVIEW', 'Stage Java')]);
    fixture.detectChanges();

    component.changeStatus(component.items()[0], 'SENT');
    const req = httpMock.expectOne('/api/stages/favoris/1');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ status: 'SENT' });
    req.flush(item(1, 'SENT', 'Stage Java'));

    expect(component.items()[0].status).toBe('SENT');
    expect(component.counts().SENT).toBe(1);
  });

  it('n’appelle pas l’API pour un compte non étudiant', async () => {
    await setup('ENSEIGNANT');
    httpMock.expectNone('/api/stages/favoris');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('réservé aux comptes');
  });
});
