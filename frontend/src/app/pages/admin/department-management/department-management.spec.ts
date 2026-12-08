import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { DepartmentManagement } from './department-management';

describe('DepartmentManagement (PGDI2026-107)', () => {
  let fixture: ComponentFixture<DepartmentManagement>;
  let component: DepartmentManagement;
  let http: HttpTestingController;

  const flushLists = (filieres: unknown[] = []) => {
    http.expectOne('/api/filieres').flush(filieres);
    http.expectOne('/api/modules').flush([]);
    http.expectOne('/api/academic-years').flush([]);
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DepartmentManagement],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    fixture = TestBed.createComponent(DepartmentManagement);
    component = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    flushLists();
    http.expectOne(request => request.url === '/api/teachers' && request.params.get('actifs') === 'true').flush([
      { id: 4, userId: 700, firstName: 'Nadia', lastName: 'Alami', employeeNumber: 'ENS-004' },
    ]);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('creates a filiere through the existing API and refreshes the list', () => {
    component.filiereForm.code = 'MINFO';
    component.filiereForm.nom = 'Master Informatique';
    component.filiereForm.niveau = 'MASTER';
    component.saveFiliere();

    const request = http.expectOne('/api/filieres');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toMatchObject({ code: 'MINFO', nom: 'Master Informatique', niveau: 'MASTER' });
    request.flush({ id: 3, code: 'MINFO', nom: 'Master Informatique', niveau: 'MASTER' });
    flushLists([{ id: 3, code: 'MINFO', nom: 'Master Informatique', niveau: 'MASTER' }]);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('MINFO');
  });

  it('sends the teacher user ID when creating a module assignment', () => {
    component.moduleForm.code = 'BD101';
    component.moduleForm.nom = 'Bases de données';
    component.moduleForm.semestre = 'S1';
    component.moduleForm.volumeHoraire = 36;
    component.moduleForm.filiereId = 3;
    component.moduleForm.enseignantId = 700;
    component.saveModule();

    const request = http.expectOne('/api/modules');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toMatchObject({ filiereId: 3, enseignantId: 700 });
    request.flush({ id: 9, code: 'BD101', nom: 'Bases de données', filiereId: 3, enseignantId: 700 });
    flushLists();
  });
});
