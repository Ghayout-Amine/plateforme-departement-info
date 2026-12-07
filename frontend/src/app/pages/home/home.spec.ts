import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { Home } from './home';

describe('Home (PGDI2026-103)', () => {
  let fixture: ComponentFixture<Home>;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Home],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    fixture = TestBed.createComponent(Home);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('affiche les chiffres du département, les offres et les annonces', () => {
    http.expectOne('/api/stats').flush({
      totalEtudiants: 180,
      totalEnseignants: 16,
      totalFilieres: 4,
      totalModules: 32,
    });
    http.expectOne('/api/actualites/departement').flush([
      {
        id: 1,
        title: 'Ouverture des soutenances PFE',
        content: 'Calendrier publié.',
        priority: 'URGENTE',
        pinned: true,
        publishedAt: '2026-12-07T09:00:00',
        authorName: 'Chef Dept',
        mediaUrl: null,
        mediaType: null,
        mediaUploaded: false,
      },
      {
        id: 2,
        title: 'Séminaire IA',
        content: 'Vendredi amphi A.',
        priority: 'NORMALE',
        pinned: false,
        publishedAt: '2026-12-06T09:00:00',
        authorName: 'Chef Dept',
        mediaUrl: null,
        mediaType: null,
        mediaUploaded: false,
      },
    ]);
    http.expectOne('/api/stages/offres-externes/apercu?limit=6').flush([
      {
        id: 'j1',
        title: 'Stage Angular / Spring Boot',
        company: 'TechOujda',
        location: 'Oujda',
        url: 'https://example.com',
        snippet: 'Développement fullstack',
        source: 'Jooble',
        postedDate: '2026-12-07',
      },
    ]);

    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('180');
    expect(text).toContain('16');
    expect(text).toContain('Stage Angular / Spring Boot');
    expect(text).toContain('Ouverture des soutenances PFE');
    expect(text).toContain('Séminaire IA');
  });
});
