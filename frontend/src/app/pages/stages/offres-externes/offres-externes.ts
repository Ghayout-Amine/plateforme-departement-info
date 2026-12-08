import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { JobOfferService } from '../../../services/job-offer.service';
import { ApplicationTrackingService } from '../../../services/application-tracking.service';
import { AuthService } from '../../../services/auth.service';
import { UiFeedbackService } from '../../../services/ui-feedback.service';
import { AiAdvisorService, aiErrorMessage } from '../../../services/ai-advisor.service';
import { OfferAnalysis } from '../../../models/ai-advisor.model';
import { AiPanel } from '../../../components/ai-panel/ai-panel';
import { AiState, aiDone, aiFailed, aiLoading, withoutKey } from '../../../utils/ai-state';
import { scoreTone, wordCount } from '../../../utils/ai-advisor.utils';
import { APPLICATION_STATUS_LABELS, ApplicationStatus, ApplicationTracking } from '../../../models/application-tracking.model';
import { frDate, indexByUrl, isApplied, toTrackingRequest } from '../candidatures/candidatures.utils';
import { JobOffer, JobOfferSort, QUICK_SEARCHES, SUGGESTED_LOCATIONS } from '../../../models/job-offer.model';
import { filterOffers, relativeDate, sortOffers, sourcesOf } from './offres-externes.utils';

const PAGE_SIZE = 10;

// PGDI2026-93 : recherche et filtrage des offres de stage des API externes (Jooble / JSearch, PGDI2026-86).
// La recherche interroge le serveur (mis en cache 30 min) ; les filtres et le tri s'appliquent ensuite
// dans le navigateur, sans nouvel appel. Les critères sont gardés dans l'URL (?q=...&lieu=...).
@Component({
  selector: 'app-offres-externes',
  imports: [FormsModule, RouterLink, AiPanel],
  templateUrl: './offres-externes.html',
  styleUrl: './offres-externes.css',
})
export class OffresExternes implements OnInit {
  private readonly jobOfferService = inject(JobOfferService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly trackingService = inject(ApplicationTrackingService);
  private readonly auth = inject(AuthService);
  private readonly ui = inject(UiFeedbackService);
  private readonly aiAdvisor = inject(AiAdvisorService);

  readonly quickSearches = QUICK_SEARCHES;
  readonly locations = SUGGESTED_LOCATIONS;
  readonly relativeDate = relativeDate;
  readonly statusLabels = APPLICATION_STATUS_LABELS;
  readonly frDate = frDate;
  readonly scoreTone = scoreTone;
  readonly wordCount = wordCount;

  // PGDI2026-105 : analyse IA de compatibilité offre / profil (une par offre), lettre modifiable
  readonly analyses = signal<Record<string, AiState<OfferAnalysis>>>({});
  readonly letters = signal<Record<string, string>>({});

  // critères envoyés au serveur
  keyword = 'stage informatique';
  location = 'Maroc';

  // filtres locaux
  readonly textFilter = signal('');
  readonly sourceFilter = signal('');
  readonly sort = signal<JobOfferSort>('recent');
  readonly shown = signal(PAGE_SIZE);

  readonly offers = signal<JobOffer[]>([]);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly searched = signal(false);
  readonly lastSearch = signal('');

  readonly sources = computed(() => sourcesOf(this.offers()));
  readonly filtered = computed(() =>
    sortOffers(filterOffers(this.offers(), this.textFilter(), this.sourceFilter()), this.sort())
      .filter((o) => !this.onlyFavorites() || (!!o.url && this.tracked().has(o.url))));
  readonly visible = computed(() => this.filtered().slice(0, this.shown()));
  // PGDI2026-102 : favoris et candidatures (étudiant uniquement)
  readonly isStudent = computed(() => this.auth.currentRole() === 'ETUDIANT');
  readonly tracked = signal<Map<string, ApplicationTracking>>(new Map());
  readonly pending = signal<string | null>(null);
  readonly trackedCount = computed(() => this.tracked().size);
  readonly onlyFavorites = signal(false);

  readonly onlyExamples = computed(() => this.offers().length > 0 && this.offers().every((o) => o.source === 'Exemple'));

  ngOnInit(): void {
    const q = this.route.snapshot.queryParamMap;
    this.keyword = q.get('q') ?? this.keyword;
    this.location = q.get('lieu') ?? this.location;
    this.search();
    if (this.isStudent()) this.loadTracked();
  }

  /** Offres déjà suivies par l'étudiant (★ et « Postulé » sur les cartes). */
  loadTracked(): void {
    this.trackingService.getMine().subscribe({
      next: (list) => this.tracked.set(indexByUrl(list)),
      error: () => this.tracked.set(new Map()),
    });
  }

  trackingOf(offer: JobOffer): ApplicationTracking | undefined {
    return offer.url ? this.tracked().get(offer.url) : undefined;
  }

  /** ☆ → ajoute l'offre « À voir » ; ★ (encore « À voir ») → la retire. Une candidature envoyée n'est pas retirée ici. */
  toggleFavorite(offer: JobOffer): void {
    const current = this.trackingOf(offer);
    if (current && isApplied(current.status)) {
      this.router.navigate(['/stages/candidatures']);
      return;
    }
    if (!offer.url || this.pending()) return;
    this.pending.set(offer.id);
    if (current) {
      this.trackingService.delete(current.id).subscribe({
        next: () => {
          this.setTracked(offer.url!, null);
          this.ui.toast('Offre retirée de vos favoris.');
        },
        error: (err) => this.fail(err),
      });
      return;
    }
    this.save(offer, 'TO_REVIEW', 'Offre ajoutée à vos favoris (« À voir »).');
  }

  /** « J'ai postulé » : crée le suivi ou fait passer le favori à « Postulé ». */
  markApplied(offer: JobOffer): void {
    if (!offer.url || this.pending()) return;
    const current = this.trackingOf(offer);
    if (current && isApplied(current.status)) return;
    this.pending.set(offer.id);
    if (current) {
      this.trackingService.update(current.id, { status: 'SENT' }).subscribe({
        next: (t) => this.done(t, 'Candidature enregistrée : suivez-la dans « Mes candidatures ».'),
        error: (err) => this.fail(err),
      });
      return;
    }
    this.save(offer, 'SENT', 'Candidature enregistrée : suivez-la dans « Mes candidatures ».');
  }

  private save(offer: JobOffer, status: ApplicationStatus, message: string): void {
    this.trackingService.add(toTrackingRequest(offer, status)).subscribe({
      next: (t) => this.done(t, message),
      error: (err) => this.fail(err),
    });
  }

  private done(t: ApplicationTracking, message: string): void {
    if (t.url) this.setTracked(t.url, t);
    this.ui.success(message);
  }

  private fail(err: { error?: { message?: string } }): void {
    this.pending.set(null);
    this.ui.error(err?.error?.message ?? 'Action impossible pour le moment. Réessayez.');
  }

  private setTracked(url: string, t: ApplicationTracking | null): void {
    this.tracked.update((map) => {
      const copy = new Map(map);
      if (t) copy.set(url, t); else copy.delete(url);
      return copy;
    });
    this.pending.set(null);
  }

  search(): void {
    const keyword = this.keyword.trim();
    const location = this.location.trim();
    this.loading.set(true);
    this.error.set('');
    this.shown.set(PAGE_SIZE);
    this.router.navigate([], { queryParams: { q: keyword || null, lieu: location || null }, replaceUrl: true });

    this.jobOfferService.search(keyword, location).subscribe({
      next: (list) => {
        this.offers.set(list);
        this.sourceFilter.set('');
        this.searched.set(true);
        this.lastSearch.set([keyword || 'stage informatique', location || 'Maroc'].join(' · '));
        this.loading.set(false);
      },
      error: (err) => {
        this.offers.set([]);
        this.searched.set(true);
        this.error.set(
          err?.status === 400 && err?.error?.message
            ? err.error.message
            : 'Le service des offres externes ne répond pas. Réessayez dans quelques instants.');
        this.loading.set(false);
      },
    });
  }

  quickSearch(keyword: string): void {
    this.keyword = keyword;
    this.search();
  }

  resetFilters(): void {
    this.onlyFavorites.set(false);
    this.textFilter.set('');
    this.sourceFilter.set('');
    this.sort.set('recent');
  }

  showMore(): void {
    this.shown.update((n) => n + PAGE_SIZE);
  }

  initials(company: string): string {
    const words = (company || '?').replace(/\(.*?\)/g, '').trim().split(/\s+/);
    return words.slice(0, 2).map((w) => w[0]?.toUpperCase() ?? '').join('') || '?';
  }

  // ---------- PGDI2026-105 : « Analyser compatibilité & message de candidature » ----------

  analyze(offer: JobOffer): void {
    if (this.analyses()[offer.id]?.loading) return;
    this.analyses.update(a => ({ ...a, [offer.id]: aiLoading<OfferAnalysis>() }));
    this.aiAdvisor
      .analyzeOffer({
        title: offer.title,
        company: offer.company || null,
        location: offer.location || null,
        snippet: offer.snippet || null,
        url: offer.url,
        source: offer.source || null,
      })
      .subscribe({
        next: data => {
          this.analyses.update(a => ({ ...a, [offer.id]: aiDone(data) }));
          this.letters.update(l => ({ ...l, [offer.id]: data.coverLetter }));
        },
        error: err => this.analyses.update(a => ({ ...a, [offer.id]: aiFailed<OfferAnalysis>(aiErrorMessage(err)) })),
      });
  }

  closeAnalysis(offer: JobOffer): void {
    this.analyses.update(a => withoutKey(a, offer.id));
    this.letters.update(l => withoutKey(l, offer.id));
  }

  letterOf(offer: JobOffer): string {
    return this.letters()[offer.id] ?? '';
  }

  editLetter(offer: JobOffer, value: string): void {
    this.letters.update(l => ({ ...l, [offer.id]: value }));
  }

  async copyLetter(offer: JobOffer): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.letterOf(offer));
      this.ui.success('Message de candidature copié.');
    } catch {
      this.ui.error('Copie impossible : sélectionnez le texte manuellement.');
    }
  }
}
