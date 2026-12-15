import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { NotificationBell } from './notification-bell';

describe('NotificationBell (PGDI2026-106)', () => {
  let fixture: ComponentFixture<NotificationBell>;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [NotificationBell],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: AuthService, useValue: { isLoggedIn: () => true } },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(NotificationBell);
    fixture.detectChanges();
  });

  const root = () => fixture.nativeElement as HTMLElement;

  it('charge le compteur à l\'ouverture et affiche le badge', () => {
    http.expectOne('/api/notifications/unread-count').flush({ count: 3 });
    fixture.detectChanges();
    expect(root().querySelector('.badge')?.textContent?.trim()).toBe('3');
    expect(root().querySelector('a')?.getAttribute('aria-label')).toContain('3 non lues');
  });

  it('n\'affiche pas de badge quand tout est lu', () => {
    http.expectOne('/api/notifications/unread-count').flush({ count: 0 });
    fixture.detectChanges();
    expect(root().querySelector('.badge')).toBeNull();
  });

  it('plafonne le badge à 99+', () => {
    http.expectOne('/api/notifications/unread-count').flush({ count: 250 });
    fixture.detectChanges();
    expect(root().querySelector('.badge')?.textContent?.trim()).toBe('99+');
  });

  it('pointe vers la page /notifications', () => {
    http.expectOne('/api/notifications/unread-count').flush({ count: 1 });
    fixture.detectChanges();
    expect(root().querySelector('a')?.getAttribute('href')).toBe('/notifications');
  });
});
