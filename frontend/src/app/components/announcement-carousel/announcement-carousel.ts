import { Component, DestroyRef, computed, inject, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Announcement, PRIORITY_LABELS } from '../../models/actualite.model';
import { excerpt, mediaKind } from '../../utils/annonces-media';
import { AnnouncementMedia } from '../announcement-media/announcement-media';

// PGDI2026-99 : bannière animée des annonces importantes (accueil et /actualites).
// Défilement automatique toutes les 6 s, mis en pause au survol, au focus clavier, avec le bouton pause
// ou si l'utilisateur a demandé à réduire les animations (prefers-reduced-motion).
@Component({
  selector: 'app-announcement-carousel',
  standalone: true,
  imports: [DatePipe, RouterLink, AnnouncementMedia],
  templateUrl: './announcement-carousel.html',
  styleUrl: './announcement-carousel.css'
})
export class AnnouncementCarousel {
  static readonly INTERVAL_MS = 6000;
  static readonly TICK_MS = 100;

  readonly announcements = input.required<Announcement[]>();
  // Lien « Voir l'annonce » (accueil) ; null sur la page /actualites elle-même
  readonly moreLink = input<string | null>(null);

  readonly priorityLabels = PRIORITY_LABELS;
  readonly excerpt = excerpt;
  readonly mediaKind = mediaKind;

  private readonly current = signal(0);
  // Temps écoulé sur la diapositive affichée (gelé pendant une pause, remis à 0 à chaque changement)
  readonly elapsed = signal(0);
  readonly progress = computed(() => Math.min(100, (this.elapsed() / AnnouncementCarousel.INTERVAL_MS) * 100));
  private readonly hovered = signal(false);
  readonly userPaused = signal(false);
  readonly reducedMotion = signal(
    typeof window !== 'undefined' && !!window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
  );

  // L'index reste valide même si la liste change (suppression d'une annonce, par exemple)
  readonly index = computed(() => {
    const count = this.announcements().length;
    return count === 0 ? 0 : this.current() % count;
  });

  readonly playing = computed(() =>
    this.announcements().length > 1 && !this.userPaused() && !this.hovered() && !this.reducedMotion()
  );

  constructor() {
    const timer = setInterval(() => this.tick(), AnnouncementCarousel.TICK_MS);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  tick(): void {
    if (!this.playing()) return;
    const elapsed = this.elapsed() + AnnouncementCarousel.TICK_MS;
    if (elapsed >= AnnouncementCarousel.INTERVAL_MS) {
      this.next();
    } else {
      this.elapsed.set(elapsed);
    }
  }

  next(): void {
    const count = this.announcements().length;
    if (count > 0) this.goTo((this.index() + 1) % count);
  }

  previous(): void {
    const count = this.announcements().length;
    if (count > 0) this.goTo((this.index() - 1 + count) % count);
  }

  goTo(i: number): void {
    this.current.set(i);
    this.elapsed.set(0);
  }

  togglePause(): void {
    this.userPaused.update(p => !p);
  }

  setHovered(value: boolean): void {
    this.hovered.set(value);
  }

  onKeydown(event: KeyboardEvent): void {
    if (event.key === 'ArrowRight') {
      this.next();
      event.preventDefault();
    } else if (event.key === 'ArrowLeft') {
      this.previous();
      event.preventDefault();
    }
  }
}
