import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { StagesValidation } from './stages-validation';
import { Internship } from '../../../models/internship.model';
import { AuthService } from '../../../services/auth.service';

describe('StagesValidation (PGDI2026-100)', () => {
  let fixture: ComponentFixture<StagesValidation>;
  let http: HttpTestingController;
  let component: StagesValidation;
  let role = 'ADMIN';

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [StagesValidation],
      providers: [
        provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { currentRole: () => role } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(StagesValidation);
    component = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/internships?status=PENDING_VALIDATION').flush([]);
    http.expectOne('/api/teachers?actifs=true').flush([
      { id: 3, userId: 30, firstName: 'Nadia', lastName: 'Alami', email: 'n@pgdi.test', grade: 'PA', specialty: 'IA', office: 'B1', phone: '', active: true },
      { id: 4, userId: 40, firstName: 'Youssef', lastName: 'Bennani', email: 'y@pgdi.test', grade: 'PES', specialty: 'SI', office: 'B2', phone: '', active: true },
      { id: 5, userId: 50, firstName: 'Salma', lastName: 'Chakir', email: 's@pgdi.test', grade: 'PH', specialty: 'BD', office: 'B3', phone: '', active: true },
    ]);
    http.expectOne('/api/salles?active=true').flush([
      { id: 2, name: 'Amphi A', capacity: 80, building: 'Info', equipment: null, active: true },
    ]);
  });

  afterEach(() => http.verify());

  it('pré-remplit la replanification et affiche l’indication de date future', () => {
    const futureDate = '2099-06-15';
    const item: Internship = {
      id: 1,
      subject: 'Système PFE',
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
        defenseDate: futureDate,
        startTime: '10:00:00',
        endTime: '11:30:00',
        mode: 'ONSITE',
        meetingLink: null,
        salleId: 2,
        salleName: 'Amphi A',
        finalScore: null,
        mention: null,
        status: 'PLANNED',
        jury: [
          { teacherId: 4, teacherName: 'Youssef Bennani', role: 'PRESIDENT' },
          { teacherId: 5, teacherName: 'Salma Chakir', role: 'EXAMINER' },
          { teacherId: 3, teacherName: 'Nadia Alami', role: 'SUPERVISOR' },
        ],
      },
    };

    component.statusFilter = 'IN_PROGRESS';
    component.load();
    http.expectOne('/api/internships?status=IN_PROGRESS').flush([item]);
    fixture.detectChanges();

    expect(component.selectedTeacher[1]).toBeNull();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('La note finale pourra être saisie à partir du 15/06/2099.');
    expect(component.canScore(item)).toBe(false);
    expect(component.canDownloadDefenseDocuments(item)).toBe(false);
    const completed = { ...item, defense: { ...item.defense!, status: 'DONE' as const, finalScore: 16 } };
    expect(component.canDownloadDefenseDocuments(completed)).toBe(true);
    role = 'ENSEIGNANT';
    expect(component.canDownloadDefenseDocuments(completed)).toBe(false);
    role = 'ADMIN';

    component.openPlanning(item);
    fixture.detectChanges();

    expect(component.plan.defenseDate).toBe(futureDate);
    expect(component.plan.startTime).toBe('10:00');
    expect(component.plan.endTime).toBe('11:30');
    expect(component.plan.salleId).toBe(2);
    expect(component.plan.president).toBe(4);
    expect(component.plan.examiner).toBe(5);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Replanifier la soutenance');
  });
});
