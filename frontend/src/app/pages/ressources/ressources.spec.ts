import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { Ressources } from './ressources';

describe('Ressources (PGDI2026-101)', () => {
  let fixture: ComponentFixture<Ressources>;
  let http: HttpTestingController;

  const setup = async (role: string) => {
    await TestBed.configureTestingModule({
      imports: [Ressources],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { currentRole: () => role, currentUser: () => null, isLoggedIn: () => true } }]
    }).compileComponents();
    fixture = TestBed.createComponent(Ressources);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  };

  afterEach(() => http.verify());

  it('offers deposit, filters, and management actions to a teacher', async () => {
    await setup('ENSEIGNANT');
    http.expectOne('/api/ressources/modules').flush([{ id: 1, code: 'INF1', nom: 'Algorithmique' }]);
    http.expectOne('/api/ressources').flush([]);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('#upload-title')).toBeTruthy();
    expect(el.querySelector('input[type=file]')).toBeTruthy();
    expect(el.querySelectorAll('.filters select').length).toBe(2);
  });

  it('shows the student list without deposit or delete controls', async () => {
    await setup('ETUDIANT');
    http.expectOne('/api/ressources/modules').flush([{ id: 1, code: 'INF1', nom: 'Algorithmique' }]);
    http.expectOne('/api/ressources').flush([]);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('#upload-title')).toBeNull();
    expect(el.querySelector('button.danger')).toBeNull();
  });
});
