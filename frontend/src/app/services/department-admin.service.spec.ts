import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { DepartmentAdminService } from './department-admin.service';

describe('DepartmentAdminService (PGDI2026-107)', () => {
  let service: DepartmentAdminService;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(DepartmentAdminService); http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('uses the academic-year CRUD API and current-year endpoint', () => {
    service.updateAcademicYear(4, { label: '2026-2027', startDate: '2026-09-01', endDate: '2027-07-01', current: true }).subscribe();
    const update = http.expectOne('/api/academic-years/4');
    expect(update.request.method).toBe('PUT'); update.flush({});
    service.setCurrentYear(4).subscribe();
    const current = http.expectOne('/api/academic-years/4/current');
    expect(current.request.method).toBe('PUT'); current.flush({});
  });

  it('requests authenticated CSV blobs and applies export filters', () => {
    service.exportGrades(8).subscribe(response => expect(response.body?.size).toBeGreaterThan(0));
    const grades = http.expectOne(r => r.url === '/api/exports/grades' && r.params.get('moduleId') === '8');
    expect(grades.request.responseType).toBe('blob'); grades.flush(new Blob(['csv']));
    service.exportAbsences(8, '2026-01-01', '2026-12-31').subscribe();
    const absences = http.expectOne(r => r.url === '/api/exports/absences' && r.params.get('moduleId') === '8' && r.params.get('from') === '2026-01-01');
    absences.flush(new Blob(['csv']));
  });
});
