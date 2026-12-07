import { Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { StatsService } from '../../services/stats.service';
import { Stats } from '../../models/stats.model';
import { JobOfferService } from '../../services/job-offer.service';
import { AuthService } from '../../services/auth.service';
import { JobOffer } from '../../models/job-offer.model';
import { relativeDate } from '../stages/offres-externes/offres-externes.utils';
import { ActualiteService } from '../../services/actualite.service';
import { Announcement, PRIORITY_LABELS } from '../../models/actualite.model';
import { AnnouncementCarousel } from '../../components/announcement-carousel/announcement-carousel';
import { AnnouncementMedia } from '../../components/announcement-media/announcement-media';
import { excerpt, featuredAnnouncements } from '../../utils/annonces-media';

@Component({
  selector: 'app-home',
  imports: [RouterLink, DatePipe, AnnouncementCarousel, AnnouncementMedia],
  templateUrl: './home.html',
  styleUrl: './home.css',
})
export class Home {
  private readonly statsService = inject(StatsService);
  private readonly jobOfferService = inject(JobOfferService);
  private readonly actualiteService = inject(ActualiteService);
  protected readonly auth = inject(AuthService);
  readonly relativeDate = relativeDate;

  // Chiffres réels lus dans la base via GET /api/stats ; null tant que la réponse n'est pas arrivée
  readonly stats = signal<Stats | null>(null);
  readonly animatedStats = signal<Stats | null>(null);
  readonly statsError = signal(false);

  // PGDI2026-102 (US56) : aperçu public des dernières offres de stage IT (sans lien : connexion requise pour postuler)
  readonly offers = signal<JobOffer[]>([]);
  readonly offersLoading = signal(true);
  readonly offersError = signal(false);

  // PGDI2026-99 : vraies annonces du département (GET /api/actualites/departement), plus de texte codé en dur
  readonly priorityLabels = PRIORITY_LABELS;
  readonly excerpt = excerpt;
  readonly announcements = signal<Announcement[]>([]);
  readonly announcementsLoading = signal(true);
  readonly announcementsError = signal(false);
  readonly featured = computed(() => featuredAnnouncements(this.announcements()));
  // Les 3 annonces les plus récentes qui ne sont pas déjà dans le carrousel
  readonly latest = computed(() => {
    const shown = new Set(this.featured().map(a => a.id));
    return this.announcements()
      .filter(a => !shown.has(a.id))
      .sort((a, b) => (b.publishedAt ?? '').localeCompare(a.publishedAt ?? ''))
      .slice(0, 3);
  });

  constructor() {
    this.statsService.getStats().subscribe({
      next: (data) => {
        this.stats.set(data);
        this.animateStats(data);
      },
      error: () => this.statsError.set(true),
    });
    this.loadAnnouncements();
    this.jobOfferService.preview(6).subscribe({
      next: (list) => {
        this.offers.set(list);
        this.offersLoading.set(false);
      },
      error: () => {
        this.offersError.set(true);
        this.offersLoading.set(false);
      },
    });
  }

  loadAnnouncements(): void {
    this.announcementsLoading.set(true);
    this.announcementsError.set(false);
    this.actualiteService.getAnnouncements().subscribe({
      next: (list) => {
        this.announcements.set(list);
        this.announcementsLoading.set(false);
      },
      error: () => {
        this.announcementsError.set(true);
        this.announcementsLoading.set(false);
      },
    });
  }

  /** Les offres d'exemple (aucune clé d'API côté serveur) sont signalées comme telles. */
  isExample(offer: JobOffer): boolean {
    return offer.source === 'Exemple';
  }

  /** PGDI2026-103 : animation progressive des 4 compteurs (instantanée si prefers-reduced-motion). */
  private animateStats(target: Stats): void {
    const reduceMotion =
      typeof window === 'undefined' ||
      typeof requestAnimationFrame !== 'function' ||
      typeof window.matchMedia !== 'function' ||
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (reduceMotion) {
      this.animatedStats.set(target);
      return;
    }
    const duration = 1050;
    const start = performance.now();
    this.animatedStats.set({ totalEtudiants: 0, totalEnseignants: 0, totalFilieres: 0, totalModules: 0 });
    const step = (now: number) => {
      const progress = Math.min(1, (now - start) / duration);
      const eased = 1 - Math.pow(1 - progress, 3);
      this.animatedStats.set({
        totalEtudiants: Math.round(target.totalEtudiants * eased),
        totalEnseignants: Math.round(target.totalEnseignants * eased),
        totalFilieres: Math.round(target.totalFilieres * eased),
        totalModules: Math.round(target.totalModules * eased),
      });
      if (progress < 1) {
        requestAnimationFrame(step);
      } else {
        this.animatedStats.set(target);
      }
    };
    requestAnimationFrame(step);
  }
}
