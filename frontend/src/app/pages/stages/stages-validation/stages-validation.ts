import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { InternshipService } from '../../../services/internship.service';
import { AuthService } from '../../../services/auth.service';
import {
  DefenseMode,
  DefenseRequest,
  JuryRole,
  INTERNSHIP_STATUS_LABELS,
  INTERNSHIP_TYPE_LABELS,
  Internship,
  InternshipStatus,
} from '../../../models/internship.model';
import { SalleService } from '../../../services/salle.service';
import { UiFeedbackService } from '../../../services/ui-feedback.service';
import { DefenseInfo } from '../../../components/defense-info/defense-info';
import { Salle } from '../../../models/salle.model';
import { TeacherService } from '../../../services/teacher.service';
import { Teacher } from '../../../models/teacher.model';
import { getCountryName } from '../../../models/country.model';
import { today as localToday } from '../../../utils/dates';
import { AiAdvisorService, aiErrorMessage } from '../../../services/ai-advisor.service';
import { STAFFING_ROLE_LABELS, StaffingSuggestion } from '../../../models/ai-advisor.model';
import { AiPanel } from '../../../components/ai-panel/ai-panel';
import { AiState, aiDone, aiFailed, aiLoading, withoutKey } from '../../../utils/ai-state';
import { juryToPlan, knownTeacherIds, slotFromPlan } from '../../../utils/ai-advisor.utils';
import { downloadResponse } from '../../../utils/download-response';
import { httpErrorMessage } from '../../../utils/http-error-message';

// PGDI2026-80 (US66/US21) : le département examine les conventions,
// les valide ou les refuse (motif obligatoire en cas de refus).
@Component({
  selector: 'app-stages-validation',
  imports: [FormsModule, DatePipe, DefenseInfo, AiPanel],
  templateUrl: './stages-validation.html',
  styleUrl: './stages-validation.css',
})
export class StagesValidation implements OnInit {
  private readonly internshipService = inject(InternshipService);
  private readonly teacherService = inject(TeacherService);
  private readonly salleService = inject(SalleService);
  private readonly ui = inject(UiFeedbackService);
  private readonly aiAdvisor = inject(AiAdvisorService);
  private readonly auth = inject(AuthService);
  readonly downloadingDefenseId = signal<number | null>(null);

  readonly statusLabels = INTERNSHIP_STATUS_LABELS;
  readonly typeLabels = INTERNSHIP_TYPE_LABELS;
  readonly statuses = Object.keys(INTERNSHIP_STATUS_LABELS) as InternshipStatus[];
  readonly getCountryName = getCountryName;

  readonly internships = signal<Internship[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly notice = signal('');

  // PGDI2026-87 : enseignants actifs proposés comme encadrants, choix par dossier
  readonly teachers = signal<Teacher[]>([]);
  readonly selectedTeacher: Record<number, number | null> = {};

  // PGDI2026-100 : planification de la soutenance (un seul formulaire ouvert à la fois)
  readonly salles = signal<Salle[]>([]);
  readonly planningId = signal<number | null>(null);
  readonly resultId = signal<number | null>(null);
  readonly today = localToday();
  plan = this.emptyPlan();
  score: number | null = null;

  statusFilter: InternshipStatus | '' = 'PENDING_VALIDATION';

  // Refus en cours de saisie : un seul dossier à la fois
  readonly rejectingId = signal<number | null>(null);
  rejectReason = '';
  readonly rejectError = signal('');

  // PGDI2026-105 : suggestions IA encadrant & jury (une par dossier)
  readonly roleLabels = STAFFING_ROLE_LABELS;
  readonly staffing = signal<Record<string, AiState<StaffingSuggestion>>>({});

  ngOnInit(): void {
    this.load();
    this.teacherService.getAll(true).subscribe({
      next: (list) => this.teachers.set(list),
      error: () => this.error.set('Liste des enseignants indisponible.'),
    });
    this.salleService.getAll({ active: true }).subscribe({
      next: (list) => this.salles.set(list),
      error: () => this.ui.error('Liste des salles indisponible.'),
    });
  }

  // ---------- PGDI2026-100 : soutenance ----------

  private emptyPlan() {
    return {
      defenseDate: '',
      startTime: '',
      endTime: '',
      mode: 'ONSITE' as DefenseMode,
      salleId: null as number | null,
      meetingLink: '',
      president: null as number | null,
      examiner: null as number | null,
      rapporteur: null as number | null,
    };
  }

  /** PFE en cours dont la soutenance reste à planifier (jamais planifiée, annulée ou reportée). */
  canPlan(item: Internship): boolean {
    return (
      item.internshipType === 'PFE' &&
      item.status === 'IN_PROGRESS' &&
      (!item.defense || item.defense.status === 'CANCELLED' || item.defense.status === 'POSTPONED')
    );
  }

  canReplan(item: Internship): boolean {
    return item.status === 'IN_PROGRESS' && item.defense?.status === 'PLANNED';
  }

  /** La note ne se saisit qu'à partir du jour de la soutenance. */
  canScore(item: Internship): boolean {
    return (
      item.status === 'IN_PROGRESS' &&
      item.defense?.status === 'PLANNED' &&
      item.defense.defenseDate <= this.today
    );
  }

  /** Enseignants proposés pour le jury : tous sauf l'encadrant (déjà membre d'office). */
  juryCandidates(item: Internship): Teacher[] {
    return this.teachers().filter((t) => t.id !== item.supervisorId);
  }

  openPlanning(item: Internship): void {
    this.resultId.set(null);
    const d = item.defense;
    if (d && d.status !== 'CANCELLED') {
      const roleId = (role: JuryRole) => d.jury.find((m) => m.role === role)?.teacherId ?? null;
      this.plan = {
        defenseDate: d.defenseDate,
        startTime: d.startTime.slice(0, 5),
        endTime: (d.endTime ?? '').slice(0, 5),
        mode: d.mode,
        salleId: d.salleId,
        meetingLink: d.meetingLink ?? '',
        president: roleId('PRESIDENT'),
        examiner: roleId('EXAMINER'),
        rapporteur: roleId('RAPPORTEUR'),
      };
    } else {
      this.plan = this.emptyPlan();
    }
    this.planningId.set(item.id);
  }

  closePlanning(): void {
    this.planningId.set(null);
  }

  submitPlanning(item: Internship): void {
    const p = this.plan;
    if (!p.defenseDate || !p.startTime || !p.endTime) {
      this.ui.error('Renseignez la date, l\'heure de début et l\'heure de fin.');
      return;
    }
    if (!p.president || !p.examiner) {
      this.ui.error('Choisissez au moins un président et un examinateur pour le jury.');
      return;
    }
    const jury: { teacherId: number; role: JuryRole }[] = [
      { teacherId: Number(p.president), role: 'PRESIDENT' },
      { teacherId: Number(p.examiner), role: 'EXAMINER' },
    ];
    if (p.rapporteur) {
      jury.push({ teacherId: Number(p.rapporteur), role: 'RAPPORTEUR' });
    }
    const request: DefenseRequest = {
      defenseDate: p.defenseDate,
      startTime: p.startTime,
      endTime: p.endTime,
      mode: p.mode,
      salleId: p.mode === 'ONSITE' ? p.salleId : null,
      meetingLink: p.mode === 'ONLINE' ? p.meetingLink : undefined,
      jury,
    };
    this.internshipService.planDefense(item.id, request).subscribe({
      next: () => {
        this.planningId.set(null);
        this.ui.success('Soutenance planifiée.');
        this.load();
      },
      error: (err) => this.ui.error(err?.error?.message ?? 'Planification impossible pour le moment.'),
    });
  }

  openResult(item: Internship): void {
    this.planningId.set(null);
    this.score = null;
    this.resultId.set(item.id);
  }

  closeResult(): void {
    this.resultId.set(null);
  }

  submitResult(item: Internship): void {
    if (this.score === null || this.score < 0 || this.score > 20) {
      this.ui.error('La note finale doit être comprise entre 0 et 20.');
      return;
    }
    this.internshipService.recordDefenseResult(item.id, this.score).subscribe({
      next: () => {
        this.resultId.set(null);
        this.ui.success('Note enregistrée : le PFE est terminé.');
        this.load();
      },
      error: (err) => this.ui.error(err?.error?.message ?? 'Saisie de la note impossible.'),
    });
  }

  async cancelDefense(item: Internship): Promise<void> {
    const ok = await this.ui.confirm({
      title: 'Annuler la soutenance',
      message: `Annuler la soutenance de ${item.studentName} ? Le PFE reste en cours et pourra être replanifié.`,
      confirmText: 'Annuler la soutenance',
      cancelText: 'Garder',
    });
    if (!ok) return;
    this.internshipService.cancelDefense(item.id).subscribe({
      next: () => {
        this.ui.success('Soutenance annulée.');
        this.load();
      },
      error: (err) => this.ui.error(err?.error?.message ?? 'Annulation impossible.'),
    });
  }

  assignSupervisor(item: Internship): void {
    const teacherId = this.selectedTeacher[item.id];
    if (!teacherId) {
      this.error.set('Choisissez un enseignant encadrant.');
      return;
    }
    this.notice.set('');
    this.error.set('');
    this.internshipService.assignSupervisor(item.id, Number(teacherId)).subscribe({
      next: (updated) => {
        this.notice.set(`Encadrant affecté : ${updated.supervisorName}. Le stage est en cours.`);
        // PGDI2026-105 : la suggestion affichée date d'avant l'affectation → on l'efface
        this.closeStaffing(item);
        this.load();
      },
      error: (err) => this.error.set(err?.error?.message ?? 'Affectation impossible pour le moment.'),
    });
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.internshipService.getAll(this.statusFilter).subscribe({
      next: (list) => {
        for (const item of list) {
          this.selectedTeacher[item.id] ??= null;
        }
        this.internships.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(err?.error?.message ?? 'Impossible de charger les stages (accès réservé au département).');
      },
    });
  }

  approve(item: Internship): void {
    this.decide(item, { approved: true });
  }

  startReject(item: Internship): void {
    this.rejectingId.set(item.id);
    this.rejectReason = '';
    this.rejectError.set('');
  }

  cancelReject(): void {
    this.rejectingId.set(null);
  }

  confirmReject(item: Internship): void {
    if (!this.rejectReason.trim()) {
      this.rejectError.set('Indiquez le motif du refus.');
      return;
    }
    this.decide(item, { approved: false, comment: this.rejectReason.trim() });
  }

  openAgreement(item: Internship): void {
    this.internshipService.getAgreement(item.id).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        window.open(url, '_blank');
        setTimeout(() => URL.revokeObjectURL(url), 60_000);
      },
      error: (err) => this.error.set(err?.error?.message ?? 'Convention indisponible.'),
    });
  }

  downloadDefenseDocument(item: Internship, kind: 'pv' | 'attestation'): void {
    if (!this.canDownloadDefenseDocuments(item) || this.downloadingDefenseId() !== null) return;
    this.downloadingDefenseId.set(item.id);
    const request = kind === 'pv'
      ? this.internshipService.downloadDefensePv(item.id)
      : this.internshipService.downloadDefenseAttestation(item.id);
    request.subscribe({
      next: response => {
        this.downloadingDefenseId.set(null);
        if (downloadResponse(response, `${kind === 'pv' ? 'PV' : 'Attestation'}_soutenance_PFE_${item.id}.pdf`))
          this.ui.success(kind === 'pv' ? 'Procès-verbal téléchargé.' : 'Attestation téléchargée.');
        else this.ui.error('Le document de soutenance est vide.');
      },
      error: err => {
        this.downloadingDefenseId.set(null);
        void httpErrorMessage(err, 'Document de soutenance indisponible.').then(message => this.ui.error(message));
      },
    });
  }

  canDownloadDefenseDocuments(item: Internship): boolean {
    const role = this.auth.currentRole();
    return (role === 'ADMIN' || role === 'CHEF_DEPARTEMENT')
      && item.defense?.status === 'DONE'
      && item.defense.finalScore != null;
  }

  private decide(item: Internship, decision: { approved: boolean; comment?: string }): void {
    this.notice.set('');
    this.error.set('');
    this.internshipService.validate(item.id, decision).subscribe({
      next: () => {
        this.rejectingId.set(null);
        this.notice.set(decision.approved ? 'Convention validée.' : 'Convention refusée.');
        this.load();
      },
      error: (err) => this.error.set(err?.error?.message ?? 'Décision impossible pour le moment.'),
    });
  }

  // ---------- PGDI2026-105 : « Suggérer encadrant & jury » ----------

  /** Un dossier validé ou en cours peut recevoir des suggestions. */
  canSuggest(item: Internship): boolean {
    return item.status === 'VALIDATED' || item.status === 'IN_PROGRESS';
  }

  /**
   * Demande une suggestion. Si le formulaire de soutenance de ce dossier est ouvert avec un créneau complet,
   * le serveur écarte les enseignants déjà pris (cours ou autre soutenance) sur ce créneau.
   */
  suggestStaffing(item: Internship): void {
    if (this.staffing()[item.id]?.loading) return;
    const slot = this.planningId() === item.id ? slotFromPlan(this.plan) : null;
    this.staffing.update(s => ({ ...s, [item.id]: aiLoading<StaffingSuggestion>() }));
    this.aiAdvisor.suggestStaffing(item.id, slot ?? {}).subscribe({
      next: data => this.staffing.update(s => ({ ...s, [item.id]: aiDone(data) })),
      error: err => this.staffing.update(s => ({ ...s, [item.id]: aiFailed<StaffingSuggestion>(aiErrorMessage(err)) })),
    });
  }

  closeStaffing(item: Internship): void {
    this.staffing.update(s => withoutKey(s, item.id));
  }

  /** Pré-remplit la liste « Affecter un encadrant » (l'affectation reste à valider par le bouton existant). */
  useSupervisor(item: Internship, suggestion: StaffingSuggestion): void {
    if (!suggestion.supervisor || !this.isKnown(suggestion)) return;
    this.selectedTeacher[item.id] = suggestion.supervisor.teacherId;
    this.ui.success(`Encadrant pré-sélectionné : ${suggestion.supervisor.name}. Cliquez sur « Affecter » pour confirmer.`);
  }

  /** Pré-remplit le jury dans le formulaire de soutenance (ouvert si besoin, créneau conservé). */
  useJury(item: Internship, suggestion: StaffingSuggestion): void {
    if (!suggestion.jury.length || !this.isKnown(suggestion)) return;
    if (this.planningId() !== item.id) {
      this.openPlanning(item);
    }
    this.plan = { ...this.plan, ...juryToPlan(suggestion.jury) };
    this.ui.success('Jury pré-rempli : vérifiez le créneau puis enregistrez la soutenance.');
  }

  canUseJury(item: Internship): boolean {
    return this.canPlan(item) || this.canReplan(item);
  }

  private isKnown(suggestion: StaffingSuggestion): boolean {
    if (knownTeacherIds(suggestion, this.teachers().map(t => t.id))) return true;
    this.ui.error('La liste des enseignants a changé : rechargez la page puis relancez la suggestion.');
    return false;
  }
}
