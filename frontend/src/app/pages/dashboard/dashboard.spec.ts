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

  it('affiche l’évolution académique semestrielle pour l’étudiant', async () => {
    await setup('ETUDIANT');
    httpMock.expectOne('/api/dashboard/stats').flush({
      role: 'ETUDIANT', kpis: [], applicationsByStatus: {}, internshipsByStatus: {},
      studentsTrackingOffers: 0, upcomingSteps: [], generatedAt: '2026-12-15T10:00:00',
    });
    httpMock.expectOne('/api/stats').flush({ totalEtudiants: 6, totalEnseignants: 5, totalFilieres: 3, totalModules: 8 });
    httpMock.expectOne('/api/actualites/departement').flush([]);
    for (const sem of ['S1', 'S2', 'S3', 'S4', 'S5', 'S6']) {
      httpMock.expectOne(`/api/notes/releve/me?semester=${sem}`).flush(
        sem === 'S2' || sem === 'S3'
          ? {
              semester: sem,
              semesterAverage: sem === 'S2' ? 12.1 : 13.08,
              decision: 'ADMIS',
              mention: 'Assez Bien',
              modules: [{ code: 'GL501', name: 'Génie Logiciel', score: 15, status: 'VALIDE' }],
            }
          : { semester: sem, semesterAverage: 0, decision: '', modules: [] }
      );
    }
    httpMock.expectOne('/api/absences/me').flush([]);
    httpMock.expectOne('/api/internships/me').flush([]);
    httpMock.expectOne(req => req.url === '/api/plannings/me').flush([]);
    httpMock.expectOne(req => req.url === '/api/examens/me').flush([]);

    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Mon Évolution Académique & Assiduité');
    expect(text).toContain('Évolution des moyennes par semestre');
    expect(text).toContain('S3 vs S2 : +0.98 pts');
  });

  it('affiche le tableau de bord pédagogique et encadrements pour l’enseignant', async () => {
    await setup('ENSEIGNANT');
    httpMock.expectOne('/api/dashboard/stats').flush({
      role: 'ENSEIGNANT', kpis: [], applicationsByStatus: {}, internshipsByStatus: {},
      studentsTrackingOffers: 0, upcomingSteps: [], generatedAt: '2026-12-15T10:00:00',
    });
    httpMock.expectOne('/api/stats').flush({ totalEtudiants: 6, totalEnseignants: 5, totalFilieres: 3, totalModules: 8 });
    httpMock.expectOne('/api/actualites/departement').flush([]);
    httpMock.expectOne(req => req.url === '/api/plannings/me').flush([
      { id: 1, sessionDate: '2026-12-15', startTime: '08:30', endTime: '10:30', sessionType: 'CM', status: 'PLANNED', moduleCode: 'INF1', moduleNom: 'Java', salleCode: 'A1' },
    ]);
    httpMock.expectOne(req => req.url === '/api/examens/me').flush([]);
    httpMock.expectOne('/api/internships/supervised').flush([
      { id: 1, subject: 'Cloud DevOps', studentName: 'Omar Tazi', companyName: 'Capgemini', status: 'IN_PROGRESS' },
    ]);
    httpMock.expectOne('/api/ressources').flush([
      { id: 1, title: 'Cours', type: 'COURSE', published: true },
    ]);

    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Mon Activité Pédagogique & Ressources');
    expect(text).toContain('Mes Encadrements PFE, Planning & Annonces');
    expect(text).toContain('Cloud DevOps');
  });
});
