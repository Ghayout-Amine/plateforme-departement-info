import { signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { Header } from './header';

describe('Header', () => {
  let component: Header;
  let fixture: ComponentFixture<Header>;
  let router: Router;
  const loggedIn = signal(false);

  beforeEach(async () => {
    loggedIn.set(false);
    await TestBed.configureTestingModule({
      imports: [Header],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([
          { path: '', component: Header },
          { path: 'dashboard', component: Header },
          { path: 'teachers', component: Header },
        ]),
        {
          provide: AuthService,
          useValue: {
            isLoggedIn: loggedIn,
            currentRole: () => (loggedIn() ? 'CHEF_DEPARTEMENT' : null),
            currentUser: () =>
              loggedIn() ? { firstName: 'Karim', lastName: 'El Fassi', role: 'CHEF_DEPARTEMENT' } : null,
            logout: () => {},
          },
        },
      ],
    }).compileComponents();

    router = TestBed.inject(Router);
    fixture = TestBed.createComponent(Header);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('affiche le bouton Retour hors du tableau de bord', async () => {
    loggedIn.set(true);

    await router.navigateByUrl('/dashboard');
    fixture.detectChanges();
    expect(component.showBack()).toBe(false);
    expect((fixture.nativeElement as HTMLElement).querySelector('.btn-back')).toBeNull();

    await router.navigateByUrl('/teachers');
    fixture.detectChanges();
    expect(component.showBack()).toBe(true);
    const backBtn = (fixture.nativeElement as HTMLElement).querySelector('.btn-back') as HTMLButtonElement | null;
    expect(backBtn).not.toBeNull();
    expect(backBtn?.textContent).toContain('Retour');
  });
});
