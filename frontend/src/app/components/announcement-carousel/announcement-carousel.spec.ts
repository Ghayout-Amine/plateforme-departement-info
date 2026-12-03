import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Announcement } from '../../models/actualite.model';
import { AnnouncementCarousel } from './announcement-carousel';

const annonce = (id: number, extra: Partial<Announcement> = {}): Announcement => ({
  id, title: `Annonce ${id}`, content: 'Contenu de l’annonce', priority: 'IMPORTANTE', pinned: false,
  publishedAt: '2026-12-01T09:00:00', ...extra
});

describe('AnnouncementCarousel (PGDI2026-99)', () => {
  let fixture: ComponentFixture<AnnouncementCarousel>;
  let carousel: AnnouncementCarousel;

  const setup = async (list: Announcement[]) => {
    await TestBed.configureTestingModule({
      imports: [AnnouncementCarousel],
      providers: [provideRouter([])]
    }).compileComponents();
    fixture = TestBed.createComponent(AnnouncementCarousel);
    carousel = fixture.componentInstance;
    fixture.componentRef.setInput('announcements', list);
    carousel.reducedMotion.set(false);
    fixture.detectChanges();
  };

  const activeTitle = () =>
    (fixture.nativeElement as HTMLElement).querySelector('.slide.active h3')?.textContent?.trim();

  it('affiche une diapositive par annonce et navigue avec les flèches', async () => {
    await setup([annonce(1), annonce(2), annonce(3)]);
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelectorAll('.slide').length).toBe(3);
    expect(activeTitle()).toBe('Annonce 1');

    carousel.next();
    fixture.detectChanges();
    expect(activeTitle()).toBe('Annonce 2');

    carousel.previous();
    carousel.previous();
    fixture.detectChanges();
    expect(activeTitle()).toBe('Annonce 3');
  });

  it('avance tout seul après 6 secondes et s’arrête en pause', async () => {
    await setup([annonce(1), annonce(2)]);
    const ticks = AnnouncementCarousel.INTERVAL_MS / AnnouncementCarousel.TICK_MS;

    for (let i = 0; i < ticks; i++) carousel.tick();
    expect(carousel.index()).toBe(1);

    carousel.togglePause();
    for (let i = 0; i < ticks * 2; i++) carousel.tick();
    expect(carousel.index()).toBe(1);
  });

  it('ne montre ni contrôles ni défilement pour une seule annonce', async () => {
    await setup([annonce(1)]);
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.controls')).toBeNull();
    expect(carousel.playing()).toBe(false);
  });

  it('n’affiche rien sans annonce', async () => {
    await setup([]);
    expect((fixture.nativeElement as HTMLElement).querySelector('.carousel')).toBeNull();
  });
});
