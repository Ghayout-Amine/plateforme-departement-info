import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../../services/auth.service';
import { Encadrements } from './encadrements';

describe('Encadrements (PGDI2026-100)', () => {
  let fixture: ComponentFixture<Encadrements>;
  let http: HttpTestingController;

  const setup = async (role: string) => {
    await TestBed.configureTestingModule({
      imports: [Encadrements],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { currentRole: () => role, currentUser: () => null, isLoggedIn: () => true } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(Encadrements);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  };

  afterEach(() => http.verify());

  it('bloque l’appel API pour un rôle non enseignant', async () => {
    await setup('ETUDIANT');
    http.expectNone('/api/internships/supervised');
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('réservée aux comptes enseignant');
  });

  it('charge et affiche les PFE encadrés ou jurys pour un enseignant', async () => {
    await setup('ENSEIGNANT');
    http.expectOne('/api/internships/supervised').flush([
      {
        id: 1,
        subject: 'Portail PFE',
        internshipType: 'PFE',
        companyName: 'TechMaroc',
        companyCity: 'Oujda',
        companyCountry: 'MA',
        startDate: '2026-02-01',
        endDate: '2026-06-30',
        status: 'IN_PROGRESS',
        companyTutorName: null,
        companyTutorEmail: null,
        companyTutorPhone: null,
        declaredAt: '2026-02-01T10:00:00',
        validationComment: null,
        validatedAt: null,
        studentId: 10,
        studentNumber: 'ETU2026-001',
        studentName: 'Omar Tazi',
        supervisorId: 3,
        supervisorName: 'Nadia Alami',
        defense: {
          id: 5,
          internshipId: 1,
          defenseDate: '2026-12-20',
          startTime: '10:00:00',
          endTime: '11:00:00',
          mode: 'ONSITE',
          meetingLink: null,
          salleId: 2,
          salleName: 'Amphi A',
          finalScore: null,
          mention: null,
          status: 'PLANNED',
          jury: [
            { teacherId: 4, teacherName: 'Youssef Bennani', role: 'PRESIDENT' },
            { teacherId: 3, teacherName: 'Nadia Alami', role: 'SUPERVISOR' },
          ],
        },
      },
    ]);
    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Portail PFE');
    expect(text).toContain('Amphi A');
    expect(text).toContain('Youssef Bennani');
  });
});
