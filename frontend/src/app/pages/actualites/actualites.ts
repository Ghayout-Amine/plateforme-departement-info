import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable, of, switchMap } from 'rxjs';
import { ActualiteService } from '../../services/actualite.service';
import { AuthService } from '../../services/auth.service';
import { UiFeedbackService } from '../../services/ui-feedback.service';
import { AiAdvisorService, aiErrorMessage } from '../../services/ai-advisor.service';
import { ArticleSummary } from '../../models/ai-advisor.model';
import { AiPanel } from '../../components/ai-panel/ai-panel';
import { AiState, aiDone, aiFailed, aiLoading, withoutKey } from '../../utils/ai-state';
import {
  Announcement,
  AnnouncementMediaType,
  AnnouncementPriority,
  AnnouncementRequest,
  PRIORITY_LABELS,
  TechArticle
} from '../../models/actualite.model';
import { AnnouncementCarousel } from '../../components/announcement-carousel/announcement-carousel';
import { AnnouncementMedia } from '../../components/announcement-media/announcement-media';
import {
  ACCEPTED_MEDIA,
  checkMediaFile,
  featuredAnnouncements,
  guessMediaType,
  isHttpUrl,
  mediaTypeOfFile
} from '../../utils/annonces-media';

type MediaMode = 'NONE' | 'FILE' | 'URL';

// PGDI2026-88 / PGDI2026-89 : page publique /actualites
// - annonces officielles du département (épinglées en tête), gérées par l'admin et le chef de département ;
// - veille technologique externe (Dev.to, Le Monde Informatique).
// PGDI2026-99 : carrousel des annonces importantes et médias (image, GIF, vidéo) sur les annonces.
@Component({
  selector: 'app-actualites',
  standalone: true,
  imports: [FormsModule, DatePipe, RouterLink, AnnouncementCarousel, AnnouncementMedia, AiPanel],
  templateUrl: './actualites.html',
  styleUrl: './actualites.css'
})
export class Actualites implements OnInit {
  private readonly actualiteService = inject(ActualiteService);
  private readonly auth = inject(AuthService);
  private readonly ui = inject(UiFeedbackService);
  private readonly aiAdvisor = inject(AiAdvisorService);

  readonly priorityLabels = PRIORITY_LABELS;
  readonly priorities = Object.keys(PRIORITY_LABELS) as AnnouncementPriority[];

  readonly canManage = computed(() => {
    const role = this.auth.currentRole();
    return this.auth.isLoggedIn() && (role === 'ADMIN' || role === 'CHEF_DEPARTEMENT');
  });

  // PGDI2026-105 : résumés IA des articles de veille (un état par lien d'article)
  readonly isLoggedIn = computed(() => this.auth.isLoggedIn());
  readonly summaries = signal<Record<string, AiState<ArticleSummary>>>({});

  // Annonces
  readonly announcements = signal<Announcement[]>([]);
  readonly announcementsLoading = signal(true);
  readonly announcementsError = signal('');
  readonly expanded = signal<Set<number>>(new Set());
  // PGDI2026-99 : annonces épinglées, importantes ou urgentes mises en avant dans le carrousel
  readonly featured = computed(() => featuredAnnouncements(this.announcements()));

  // Formulaire (création ou modification)
  readonly showForm = signal(false);
  readonly editingId = signal<number | null>(null);
  readonly saving = signal(false);
  readonly formError = signal('');
  formTitle = '';
  formContent = '';
  formPriority: AnnouncementPriority = 'NORMALE';
  formPinned = false;

  // PGDI2026-99 : média du formulaire
  readonly acceptedMedia = ACCEPTED_MEDIA;
  readonly mediaMode = signal<MediaMode>('NONE');
  readonly selectedFile = signal<File | null>(null);
  readonly filePreview = signal<string | null>(null);
  // Annonce en cours de modification (pour montrer le média déjà enregistré)
  readonly editedAnnouncement = signal<Announcement | null>(null);
  formMediaUrl = '';
  formMediaType: AnnouncementMediaType = 'IMAGE';

  constructor() {
    inject(DestroyRef).onDestroy(() => this.clearPreview());
  }

  // Veille
  readonly articles = signal<TechArticle[]>([]);
  readonly unavailableSources = signal<string[]>([]);
  readonly watchLoading = signal(true);
  readonly watchError = signal(false);
  readonly searchQuery = signal('');
  readonly selectedSource = signal('ALL');

  readonly availableSources = computed(() => {
    const counts = new Map<string, number>();
    for (const art of this.articles()) {
      counts.set(art.source, (counts.get(art.source) ?? 0) + 1);
    }
    return Array.from(counts.entries()).map(([name, count]) => ({ name, count }));
  });

  readonly filteredArticles = computed(() => {
    const query = this.normalizeText(this.searchQuery().trim());
    const source = this.selectedSource();
    const terms = query ? query.split(/\s+/).filter(Boolean) : [];
    return this.articles().filter(art => {
      if (source !== 'ALL' && art.source !== source) {
        return false;
      }
      if (terms.length === 0) {
        return true;
      }
      const haystack = this.normalizeText(`${art.title} ${art.summary ?? ''} ${art.source}`);
      return terms.every(term => haystack.includes(term));
    });
  });

  ngOnInit(): void {
    this.loadAnnouncements();
    this.loadTechWatch();
  }

  loadAnnouncements(): void {
    this.announcementsLoading.set(true);
    this.announcementsError.set('');
    this.actualiteService.getAnnouncements().subscribe({
      next: data => {
        this.announcements.set(data);
        this.announcementsLoading.set(false);
      },
      error: err => {
        console.error('Erreur de chargement des annonces:', err);
        this.announcementsError.set('Impossible de charger les annonces du département.');
        this.announcementsLoading.set(false);
      }
    });
  }

  loadTechWatch(): void {
    this.watchLoading.set(true);
    this.watchError.set(false);
    this.actualiteService.getTechWatch(40).subscribe({
      next: data => {
        this.articles.set(data.articles);
        this.unavailableSources.set(data.unavailableSources ?? []);
        this.watchLoading.set(false);
      },
      error: err => {
        console.error('Erreur de chargement de la veille:', err);
        this.watchError.set(true);
        this.watchLoading.set(false);
      }
    });
  }

  onSearchInput(event: Event): void {
    this.searchQuery.set((event.target as HTMLInputElement).value);
  }

  clearFilters(): void {
    this.searchQuery.set('');
    this.selectedSource.set('ALL');
  }

  private normalizeText(value: string): string {
    return value
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase();
  }

  // Texte long : on affiche un extrait, « Lire la suite » déplie l'annonce
  isLong(a: Announcement): boolean {
    return a.content.length > 260;
  }

  isExpanded(a: Announcement): boolean {
    return this.expanded().has(a.id);
  }

  toggleExpand(a: Announcement): void {
    this.expanded.update(set => {
      const next = new Set(set);
      next.has(a.id) ? next.delete(a.id) : next.add(a.id);
      return next;
    });
  }

  openCreate(): void {
    this.editingId.set(null);
    this.formTitle = '';
    this.formContent = '';
    this.formPriority = 'NORMALE';
    this.formPinned = false;
    this.resetMedia(null);
    this.formError.set('');
    this.showForm.set(true);
  }

  openEdit(a: Announcement): void {
    this.editingId.set(a.id);
    this.formTitle = a.title;
    this.formContent = a.content;
    this.formPriority = a.priority;
    this.formPinned = a.pinned;
    this.resetMedia(a);
    this.formError.set('');
    this.showForm.set(true);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  cancelForm(): void {
    this.showForm.set(false);
    this.editingId.set(null);
    this.resetMedia(null);
  }

  // ---------- PGDI2026-99 : média ----------

  private resetMedia(a: Announcement | null): void {
    this.clearPreview();
    this.selectedFile.set(null);
    this.editedAnnouncement.set(a);
    this.formMediaUrl = '';
    this.formMediaType = 'IMAGE';
    if (a?.mediaUploaded) {
      this.mediaMode.set('FILE');
    } else if (a?.mediaUrl) {
      this.mediaMode.set('URL');
      this.formMediaUrl = a.mediaUrl;
      this.formMediaType = a.mediaType ?? 'IMAGE';
    } else {
      this.mediaMode.set('NONE');
    }
  }

  setMediaMode(mode: MediaMode): void {
    this.mediaMode.set(mode);
    this.formError.set('');
  }

  // Le type suit le lien saisi (lien YouTube ou .mp4 : vidéo ; .gif, .png… : image), modifiable ensuite
  onMediaUrlChange(value: string): void {
    this.formMediaUrl = value;
    const guessed = guessMediaType(value);
    if (guessed) this.formMediaType = guessed;
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    this.clearPreview();
    this.selectedFile.set(null);
    if (!file) return;
    const problem = checkMediaFile(file);
    if (problem) {
      this.formError.set(problem);
      input.value = '';
      return;
    }
    this.formError.set('');
    this.selectedFile.set(file);
    this.filePreview.set(URL.createObjectURL(file));
  }

  isVideoFile(file: File | null): boolean {
    return !!file && mediaTypeOfFile(file) === 'VIDEO';
  }

  // Un aperçu basé sur le fichier choisi, pour réutiliser le composant d'affichage
  previewAnnouncement(): Announcement | null {
    const file = this.selectedFile();
    const url = this.filePreview();
    if (!file || !url) return null;
    return {
      id: 0, title: this.formTitle || 'Aperçu', content: '', priority: this.formPriority, pinned: false,
      publishedAt: '', mediaType: mediaTypeOfFile(file), mediaUrl: url, mediaUploaded: true
    };
  }

  private clearPreview(): void {
    const url = this.filePreview();
    if (url) URL.revokeObjectURL(url);
    this.filePreview.set(null);
  }

  save(): void {
    this.formError.set('');
    if (!this.formTitle.trim() || !this.formContent.trim()) {
      this.formError.set('Le titre et le contenu sont obligatoires.');
      return;
    }

    const mode = this.mediaMode();
    const id = this.editingId();
    const file = this.selectedFile();
    const request: AnnouncementRequest = {
      title: this.formTitle.trim(),
      content: this.formContent.trim(),
      priority: this.formPriority,
      pinned: this.formPinned,
      removeMedia: mode === 'NONE'
    };

    if (mode === 'URL') {
      if (!isHttpUrl(this.formMediaUrl)) {
        this.formError.set('Le lien du média doit être une adresse valide commençant par http:// ou https://.');
        return;
      }
      request.mediaUrl = this.formMediaUrl.trim();
      request.mediaType = this.formMediaType;
    }
    if (mode === 'FILE' && !file && !this.editedAnnouncement()?.mediaUploaded) {
      this.formError.set('Choisissez une image, un GIF ou une vidéo, ou sélectionnez « Aucun média ».');
      return;
    }

    const save$: Observable<Announcement> = id === null
      ? this.actualiteService.createAnnouncement(request)
      : this.actualiteService.updateAnnouncement(id, request);

    // Le fichier est envoyé une fois l'annonce enregistrée (il faut son id)
    let saved: Announcement | null = null;
    this.saving.set(true);
    save$.pipe(
      switchMap(result => {
        saved = result;
        return mode === 'FILE' && file ? this.actualiteService.uploadMedia(result.id, file) : of(result);
      })
    ).subscribe({
      next: () => {
        this.saving.set(false);
        this.showForm.set(false);
        this.editingId.set(null);
        this.resetMedia(null);
        this.ui.success(id === null ? 'Annonce publiée.' : 'Annonce mise à jour.');
        this.loadAnnouncements();
      },
      error: err => {
        console.error('Erreur d’enregistrement de l’annonce:', err);
        this.saving.set(false);
        const done = saved as Announcement | null;
        if (done) {
          // L'annonce existe déjà : le formulaire passe en modification pour pouvoir renvoyer le fichier
          this.editingId.set(done.id);
          this.editedAnnouncement.set(done);
          this.formError.set('Annonce enregistrée, mais le média n’a pas pu être envoyé : '
            + this.httpMessage(err, 'erreur inconnue.'));
          this.loadAnnouncements();
        } else {
          this.formError.set(this.httpMessage(err, 'La publication a échoué.'));
        }
      }
    });
  }

  togglePin(a: Announcement): void {
    this.actualiteService.togglePin(a.id).subscribe({
      next: () => {
        this.loadAnnouncements();
        this.ui.success(a.pinned ? 'Annonce désépinglée.' : 'Annonce épinglée en tête.');
      },
      error: err => this.ui.error(this.httpMessage(err, 'L’épinglage a échoué.'))
    });
  }

  async remove(a: Announcement): Promise<void> {
    const confirmed = await this.ui.confirm({
      title: 'Supprimer l’annonce',
      message: `Supprimer l’annonce « ${a.title} » ?`,
      confirmText: 'Supprimer'
    });
    if (!confirmed) return;
    this.actualiteService.deleteAnnouncement(a.id).subscribe({
      next: () => {
        this.announcements.update(list => list.filter(x => x.id !== a.id));
        this.ui.success('Annonce supprimée.');
      },
      error: err => this.ui.error(this.httpMessage(err, 'La suppression a échoué.'))
    });
  }

  // Une image de veille qui ne se charge pas est masquée (la carte garde son bandeau de couleur)
  hideImage(event: Event): void {
    (event.target as HTMLImageElement).style.display = 'none';
  }

  private httpMessage(err: any, fallback: string): string {
    if (err.status === 401) return 'Votre session a expiré. Veuillez vous reconnecter.';
    if (err.status === 403) return 'Vous ne disposez pas des droits nécessaires.';
    if (err.status === 413) return 'Fichier trop volumineux (20 Mo maximum).';
    if (err.status === 400 && err.error?.errors) return Object.values(err.error.errors).join(' ');
    if (err.error?.message) return err.error.message;
    return fallback;
  }

  // ---------- PGDI2026-105 : « Résumer en français (IA) » ----------

  summarize(art: TechArticle): void {
    if (this.summaries()[art.link]?.loading) return;
    this.summaries.update(m => ({ ...m, [art.link]: aiLoading<ArticleSummary>() }));
    this.aiAdvisor
      .summarizeArticle({ link: art.link, title: art.title, summary: art.summary, source: art.source })
      .subscribe({
        next: data => this.summaries.update(m => ({ ...m, [art.link]: aiDone(data) })),
        error: err => this.summaries.update(m => ({ ...m, [art.link]: aiFailed<ArticleSummary>(aiErrorMessage(err)) })),
      });
  }

  closeSummary(link: string): void {
    this.summaries.update(m => withoutKey(m, link));
  }
}
