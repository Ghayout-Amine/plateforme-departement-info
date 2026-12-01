import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApplicationTrackingService } from '../../../services/application-tracking.service';
import { AuthService } from '../../../services/auth.service';
import { UiFeedbackService } from '../../../services/ui-feedback.service';
import {
  APPLICATION_STATUS_COLORS,
  APPLICATION_STATUS_LABELS,
  APPLICATION_STATUSES,
  ApplicationStatus,
  ApplicationTracking,
  ApplicationTrackingRequest,
  ApplicationTrackingUpdate,
} from '../../../models/application-tracking.model';
import { today } from '../../../utils/dates';
import {
  TrackingFilter,
  countByStatus,
  dueLabel,
  filterTrackings,
  frDate,
  isApplied,
  responseRate,
  upcomingSteps,
} from './candidatures.utils';

interface ManualForm {
  title: string;
  company: string;
  location: string;
  url: string;
  status: ApplicationStatus;
  notes: string;
}

const EMPTY_FORM: ManualForm = { title: '', company: '', location: '', url: '', status: 'SENT', notes: '' };

// PGDI2026-102 (US67) : « Mes candidatures » — offres en favori (À voir) et suivi des candidatures envoyées
@Component({
  selector: 'app-candidatures',
  imports: [FormsModule, RouterLink],
  templateUrl: './candidatures.html',
  styleUrl: './candidatures.css',
})
export class Candidatures implements OnInit {
  private readonly trackingService = inject(ApplicationTrackingService);
  private readonly ui = inject(UiFeedbackService);
  protected readonly auth = inject(AuthService);

  readonly statuses = APPLICATION_STATUSES;
  readonly labels = APPLICATION_STATUS_LABELS;
  readonly colors = APPLICATION_STATUS_COLORS;
  readonly frDate = frDate;
  readonly todayIso = today();

  readonly isStudent = computed(() => this.auth.currentRole() === 'ETUDIANT');

  readonly items = signal<ApplicationTracking[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly filter = signal<TrackingFilter>('ALL');
  readonly query = signal('');
  readonly saving = signal<number | null>(null);
  /** Notes en cours de saisie, par id (sauvegardées avec le bouton « Enregistrer »). */
  readonly drafts = signal<Record<number, string>>({});

  readonly showForm = signal(false);
  readonly submitting = signal(false);
  form: ManualForm = { ...EMPTY_FORM };

  readonly counts = computed(() => countByStatus(this.items()));
  readonly appliedCount = computed(() => this.items().filter((t) => isApplied(t.status)).length);
  readonly rate = computed(() => responseRate(this.counts()));
  readonly visible = computed(() => filterTrackings(this.items(), this.filter(), this.query()));
  readonly upcoming = computed(() => upcomingSteps(this.items(), this.todayIso, 4));

  ngOnInit(): void {
    if (!this.isStudent()) {
      this.loading.set(false);
      return;
    }
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.trackingService.getMine().subscribe({
      next: (list) => {
        this.items.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(err?.error?.message ?? 'Impossible de charger vos candidatures. Réessayez dans quelques instants.');
        this.loading.set(false);
      },
    });
  }

  setFilter(f: TrackingFilter): void {
    this.filter.set(this.filter() === f && f !== 'ALL' ? 'ALL' : f);
  }

  changeStatus(t: ApplicationTracking, status: ApplicationStatus): void {
    if (status === t.status) return;
    this.patch(t, { status }, `« ${t.title} » : ${APPLICATION_STATUS_LABELS[status]}`);
  }

  changeNextStep(t: ApplicationTracking, value: string): void {
    if ((value || null) === t.nextStepAt) return;
    this.patch(t, value ? { nextStepAt: value } : { clearNextStep: true }, value ? 'Prochaine étape enregistrée' : 'Prochaine étape retirée');
  }

  noteDraft(t: ApplicationTracking): string {
    return this.drafts()[t.id] ?? t.notes ?? '';
  }

  editNote(t: ApplicationTracking, value: string): void {
    this.drafts.update((d) => ({ ...d, [t.id]: value }));
  }

  noteDirty(t: ApplicationTracking): boolean {
    const draft = this.drafts()[t.id];
    return draft !== undefined && draft.trim() !== (t.notes ?? '');
  }

  saveNote(t: ApplicationTracking): void {
    this.patch(t, { notes: this.noteDraft(t).trim() }, 'Note enregistrée', () =>
      this.drafts.update((d) => {
        const { [t.id]: _, ...rest } = d;
        return rest;
      }));
  }

  async remove(t: ApplicationTracking): Promise<void> {
    const ok = await this.ui.confirm({
      title: 'Retirer cette offre ?',
      message: `« ${t.title} » (${t.company}) ne sera plus suivie. Cette action est définitive.`,
      confirmText: 'Retirer',
    });
    if (!ok) return;
    this.trackingService.delete(t.id).subscribe({
      next: () => {
        this.items.update((list) => list.filter((x) => x.id !== t.id));
        this.ui.success('Offre retirée de votre suivi.');
      },
      error: (err) => this.ui.error(err?.error?.message ?? 'Suppression impossible.'),
    });
  }

  toggleForm(): void {
    this.showForm.update((v) => !v);
    if (!this.showForm()) this.form = { ...EMPTY_FORM };
  }

  submitManual(): void {
    if (!this.form.title.trim() || this.submitting()) return;
    const request: ApplicationTrackingRequest = {
      title: this.form.title.trim(),
      company: this.form.company.trim() || null,
      location: this.form.location.trim() || null,
      url: this.form.url.trim() || null,
      status: this.form.status,
      notes: this.form.notes.trim() || null,
    };
    this.submitting.set(true);
    this.trackingService.add(request).subscribe({
      next: (created) => {
        this.items.update((list) => [created, ...list.filter((x) => x.id !== created.id)]);
        this.submitting.set(false);
        this.form = { ...EMPTY_FORM };
        this.showForm.set(false);
        this.ui.success('Candidature ajoutée à votre suivi.');
      },
      error: (err) => {
        this.submitting.set(false);
        this.ui.error(err?.error?.message ?? "Ajout impossible : vérifiez l'intitulé et le lien.");
      },
    });
  }

  due(t: ApplicationTracking): string {
    return dueLabel(t.nextStepAt, this.todayIso);
  }

  overdue(t: ApplicationTracking): boolean {
    return !!t.nextStepAt && t.nextStepAt < this.todayIso;
  }

  private patch(t: ApplicationTracking, changes: ApplicationTrackingUpdate, message: string, done?: () => void): void {
    this.saving.set(t.id);
    this.trackingService.update(t.id, changes).subscribe({
      next: (updated) => {
        this.items.update((list) => list.map((x) => (x.id === updated.id ? updated : x)));
        this.saving.set(null);
        done?.();
        this.ui.success(message);
      },
      error: (err) => {
        this.saving.set(null);
        this.ui.error(err?.error?.message ?? 'Modification impossible. Réessayez.');
      },
    });
  }
}
