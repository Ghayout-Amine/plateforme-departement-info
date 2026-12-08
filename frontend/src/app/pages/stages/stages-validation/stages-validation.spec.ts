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

  it('PGDI2026-105 : suggère le jury pour le créneau saisi puis pré-remplit le formulaire', () => {
    const item = {
      id: 2, subject: 'Application web Spring Boot', internshipType: 'PFE', companyName: 'Atlas', companyCity: 'Oujda',
      companyCountry: 'MA', startDate: '2026-02-01', endDate: '2026-06-30', status: 'IN_PROGRESS',
      companyTutorName: null, companyTutorEmail: null, companyTutorPhone: null, declaredAt: '2026-02-01T10:00:00',
      validationComment: null, validatedAt: null, studentId: 11, studentNumber: 'ETU2026-002', studentName: 'Sara Idrissi',
      supervisorId: 3, supervisorName: 'Nadia Alami', defense: null,
    } as unknown as Internship;
    component.statusFilter = 'IN_PROGRESS';
    component.load();
    http.expectOne('/api/internships?status=IN_PROGRESS').flush([item]);
    fixture.detectChanges();

    component.openPlanning(item);
    component.plan.defenseDate = '2099-06-20';
    component.plan.startTime = '09:00';
    component.plan.endTime = '10:30';
    component.suggestStaffing(item);
    const req = http.expectOne('/api/ai/advisor/stages/2/encadrement');
    expect(req.request.body).toEqual({ defenseDate: '2099-06-20', startTime: '09:00', endTime: '10:30' });
    req.flush({
      internshipId: 2,
      supervisor: { teacherId: 3, name: 'Nadia Alami', specialty: 'IA', role: 'SUPERVISOR', reason: 'Déjà affectée', supervisions: 1, matchScore: 35 },
      supervisorAlreadyAssigned: true,
      jury: [
        { teacherId: 4, name: 'Youssef Bennani', specialty: 'SI', role: 'PRESIDENT', reason: 'PES', supervisions: 0, matchScore: 45 },
        { teacherId: 5, name: 'Salma Chakir', specialty: 'BD', role: 'EXAMINER', reason: 'BD', supervisions: 2, matchScore: 20 },
      ],
      unavailable: [{ teacherId: 9, name: 'Omar Tazi', reason: 'cours « Java » de 09:00 à 10:30' }],
      slotChecked: true, summary: 'Jury équilibré.', warnings: [], aiGenerated: true, model: 'llama-test',
      generatedAt: '2026-12-08T10:00:00',
    });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Jury équilibré.');
    expect(el.textContent).toContain('créneau vérifié');
    expect(el.textContent).toContain('1 enseignant(s) écarté(s)');

    const suggestion = component.staffing()[2].data!;
    component.useJury(item, suggestion);
    expect(component.plan.president).toBe(4);
    expect(component.plan.examiner).toBe(5);
    expect(component.plan.rapporteur).toBeNull();
    expect(component.plan.defenseDate).toBe('2099-06-20');
  });

  it('PGDI2026-105 : la suggestion est effacée après l’affectation de l’encadrant', () => {
    const item = {
      id: 3, subject: 'Sujet', internshipType: 'PFE', companyName: 'Atlas', companyCity: null, companyCountry: 'MA',
      startDate: '2027-02-01', endDate: '2027-06-30', status: 'VALIDATED', companyTutorName: null, companyTutorEmail: null,
      companyTutorPhone: null, declaredAt: '2026-12-08T00:02:00', validationComment: null, validatedAt: null, studentId: 12,
      studentNumber: 'ETU2026-101', studentName: 'Sara Bennani', supervisorId: null, supervisorName: null, defense: null,
    } as unknown as Internship;
    component.staffing.set({ '3': { loading: false, error: null, data: null } });
    component.selectedTeacher[3] = 4;
    component.assignSupervisor(item);
    http.expectOne('/api/internships/3/supervisor').flush({ ...item, status: 'IN_PROGRESS', supervisorId: 4, supervisorName: 'Youssef Bennani' });
    http.expectOne('/api/internships?status=PENDING_VALIDATION').flush([]);
    expect(component.staffing()['3']).toBeUndefined();
  });
});
