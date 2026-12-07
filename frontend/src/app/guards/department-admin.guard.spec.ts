import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, UrlTree } from '@angular/router';
import { AuthService } from '../services/auth.service';
import { UiFeedbackService } from '../services/ui-feedback.service';
import { departmentAdminGuard } from './department-admin.guard';

describe('departmentAdminGuard (PGDI2026-107)', () => {
  it('allows administrators and department heads', () => {
    let role = 'ADMIN';
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { currentRole: () => role } },
        { provide: UiFeedbackService, useValue: { error: () => undefined } },
      ],
    });
    const invoke = () => TestBed.runInInjectionContext(() => departmentAdminGuard({} as any, {} as any));

    expect(invoke()).toBe(true);
    role = 'CHEF_DEPARTEMENT';
    expect(invoke()).toBe(true);
  });

  it('redirects other roles and informs the user', () => {
    const messages: string[] = [];
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { currentRole: () => 'ETUDIANT' } },
        { provide: UiFeedbackService, useValue: { error: (message: string) => messages.push(message) } },
      ],
    });
    const result = TestBed.runInInjectionContext(() => departmentAdminGuard({} as any, {} as any));

    expect(result instanceof UrlTree).toBe(true);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/dashboard');
    expect(messages).toEqual(['Accès réservé à l’administration du département.']);
  });
});
