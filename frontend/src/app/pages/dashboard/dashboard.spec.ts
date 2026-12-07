import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { Dashboard } from './dashboard';

describe('Dashboard', () => {
  let component: Dashboard;
  let fixture: ComponentFixture<Dashboard>;
  let httpMock: HttpTestingController;

  const setup = async (role: string | null) => {
    await TestBed.configureTestingModule({
      imports: [Dashboard],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: {
            currentRole: () => role,
            currentUser: () =>
              role ? { firstName: 'Karim', lastName: 'El Fassi', role } : null,
            isLoggedIn: () => role !== null,
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(Dashboard);
    component = fixture.componentInstance;
    httpMock = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  };

  afterEach(() => {
    httpMock.match(() => true).forEach(req => req.flush([]));
  });

  it('should create and show welcome header', async () => {
    await setup(null);
    expect(component).toBeTruthy();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('h1')?.textContent).toContain('Tableau de bord');
  });

  it('affiche le planning hebdomadaire et les spécialités enseignants pour le chef', async () => {
    await setup('CHEF_DEPARTEMENT');
    httpMock.expectOne('/api/dashboard/stats').flush({
      role: 'CHEF_DEPARTEMENT',
      kpis: [],
      applicationsByStatus: {},
      internshipsByStatus: {},
      studentsTrackingOffers: 0,
      upcomingSteps: [],
      generatedAt: '2026-12-07T10:00:00',
    });
    httpMock.expectOne('/api/stats').flush({ totalEtudiants: 120, totalEnseignants: 8, totalFilieres: 3, totalModules: 14 });
    httpMock.expectOne('/api/actualites/departement').flush([]);
    httpMock.expectOne('/api/internships').flush([]);
    httpMock.expectOne(req => req.url === '/api/examens').flush([]);
    httpMock.expectOne('/api/salles').flush([
      { id: 1, code: 'A1', name: 'Amphi A', capacity: 120, roomType: 'AMPHI', isActive: true },
      { id: 2, code: 'TP1', name: 'Labo Info 1', capacity: 30, roomType: 'LAB', isActive: true },
    ]);
    httpMock.expectOne('/api/groupes').flush([]);
    httpMock.expectOne('/api/enrollments').flush([
      { id: 1, filiereCode: 'M2I-ISI', filiereNom: 'ISI' },
      { id: 2, filiereCode: 'M2I-IA', filiereNom: 'IA' },
    ]);
    httpMock.expectOne('/api/filieres').flush([]);
    httpMock.expectOne('/api/teachers?actifs=true').flush([
      { id: 1, employeeNumber: 'E1', userId: 10, userEmail: 'a@t.ma', firstName: 'Nadia', lastName: 'Alami', specialty: 'Intelligence Artificielle', academicTitle: 'Professeure' },
      { id: 2, employeeNumber: 'E2', userId: 11, userEmail: 'b@t.ma', firstName: 'Youssef', lastName: 'Bennani', specialty: 'Génie Logiciel', academicTitle: 'Professeur' },
    ]);
    httpMock.expectOne(req => req.url === '/api/plannings').flush([
      { id: 1, sessionDate: '2026-12-07', startTime: '08:30', endTime: '10:30', sessionType: 'CM', status: 'PLANNED', moduleCode: 'INF1', moduleNom: 'Java', salleCode: 'A1' },
    ]);
    httpMock.expectOne('/api/ressources').flush([
      { id: 1, title: 'Cours Spring', published: true, type: 'COURS' },
    ]);
    httpMock.expectOne(req => req.url === '/api/contact').flush({ page: { totalElements: 2 } });

    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Scolarité, Étudiants & Examens');
    expect(text).toContain('Répartition des inscriptions par filière');
    expect(text).toContain('Corps professoral, Planning & Ressources');
    expect(text).toContain('Planning hebdomadaire & Ressources');
    expect(text).toContain('Corps professoral par spécialité');
    expect(text).toContain('Intelligence Artificielle');
    expect(text).toContain('Génie Logiciel');
    expect(text).toContain('Stages, PFE & Insertion professionnelle');
    expect(text).toContain('Infrastructure, Salles & Communication');
    expect(text).toContain('150 places actives');

    // Filtrage par pôle
    component.setPole('teachers');
    fixture.detectChanges();
    const filteredText = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(filteredText).toContain('Corps professoral, Planning & Ressources');
    expect(filteredText).not.toContain('Scolarité, Étudiants & Examens');
    expect(filteredText).not.toContain('Infrastructure, Salles & Communication');
  });
});
