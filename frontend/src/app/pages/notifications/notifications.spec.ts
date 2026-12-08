import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { Notifications } from './notifications';

const page = (overrides: object = {}) => ({
  content: [
    { id: 1, type: 'DEFENSE_PLANNED', title: 'Soutenance de PFE planifiée', message: 'Le 20/12/2026', link: '/stages', read: false, createdAt: '2026-12-08T10:00:00' },
    { id: 2, type: 'GRADE_PUBLISHED', title: 'Nouvelle note publiée', message: 'Module Algo', link: '/grades', read: true, createdAt: '2026-12-07T09:00:00' },
  ],
  page: 0, size: 15, totalElements: 2, totalPages: 1, unreadCount: 1,
  ...overrides,
});

describe('Notifications page (PGDI2026-106)', () => {
  let fixture: ComponentFixture<Notifications>;
  let http: HttpTestingController;
  let router: Router;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Notifications],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    fixture = TestBed.createComponent(Notifications);
    fixture.detectChanges();
  });

  const root = () => fixture.nativeElement as HTMLElement;
  const flushList = (body = page()) => {
    http.expectOne((r) => r.url === '/api/notifications').flush(body);
    fixture.detectChanges();
  };

  it('affiche les notifications, les non lues en évidence', () => {
    flushList();
    const items = root().querySelectorAll('.item');
    expect(items.length).toBe(2);
    expect(items[0].classList.contains('unread')).toBe(true);
    expect(items[1].classList.contains('unread')).toBe(false);
    expect(root().textContent).toContain('1 notification non lue');
  });

  it('affiche un état vide', () => {
    flushList(page({ content: [], totalElements: 0, unreadCount: 0 }));
    expect(root().querySelector('.empty')?.textContent).toContain('Aucune notification');
  });

  it('clic sur une non lue : la marque lue puis ouvre la page liée', async () => {
    flushList();
    const navigate = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    (root().querySelector('.item') as HTMLButtonElement).click();

    http.expectOne('/api/notifications/1/read').flush({ id: 1, read: true });
    http.expectOne('/api/notifications/unread-count').flush({ count: 0 });
    fixture.detectChanges();

    expect(navigate).toHaveBeenCalledWith('/stages');
    expect(root().querySelector('.item')?.classList.contains('unread')).toBe(false);
  });

  it('ne suit jamais un lien externe', () => {
    flushList(page({
      content: [{ id: 3, type: 'URGENT_ANNOUNCEMENT', title: 'T', message: 'M', link: 'https://evil.example', read: true, createdAt: '2026-12-08T10:00:00' }],
    }));
    const navigate = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    (root().querySelector('.item') as HTMLButtonElement).click();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('« Tout marquer comme lu » appelle /read-all et vide les non lues', () => {
    flushList();
    const btn = root().querySelector('.btn-all') as HTMLButtonElement;
    expect(btn.disabled).toBe(false);
    btn.click();
    http.expectOne('/api/notifications/read-all').flush({ updated: 1 });
    fixture.detectChanges();
    expect(root().querySelectorAll('.item.unread').length).toBe(0);
    expect((root().querySelector('.btn-all') as HTMLButtonElement).disabled).toBe(true);
  });

  it('pagination : page suivante demandée au serveur', () => {
    flushList(page({ totalPages: 2, totalElements: 20 }));
    const buttons = root().querySelectorAll('.pager .btn-all');
    (buttons[1] as HTMLButtonElement).click();
    const req = http.expectOne((r) => r.url === '/api/notifications');
    expect(req.request.params.get('page')).toBe('1');
    req.flush(page({ page: 1, totalPages: 2, totalElements: 20 }));
  });

  it('erreur de chargement : message et bouton Réessayer', () => {
    http.expectOne((r) => r.url === '/api/notifications').flush('KO', { status: 500, statusText: 'KO' });
    fixture.detectChanges();
    expect(root().querySelector('.state.error')).not.toBeNull();
  });
});
