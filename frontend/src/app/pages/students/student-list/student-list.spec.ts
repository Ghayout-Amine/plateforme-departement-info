import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../../services/auth.service';
import { StudentList } from './student-list';

describe('StudentList CSV export access (PGDI2026-107)', () => {
  let fixture: ComponentFixture<StudentList>;
  let http: HttpTestingController;
  let role = 'ENSEIGNANT';

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [StudentList],
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { currentRole: () => role } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(StudentList);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne(request => request.url === '/api/students').flush({
      content: [], page: { size: 10, number: 0, totalElements: 0, totalPages: 0 },
    });
  });

  afterEach(() => http.verify());

  it('shows the CSV export only to administrators and department heads', () => {
    expect(fixture.nativeElement.querySelector('button.add-button')).toBeNull();
    role = 'CHEF_DEPARTEMENT';
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('button.add-button')?.textContent).toContain('Exporter CSV');
  });
});
