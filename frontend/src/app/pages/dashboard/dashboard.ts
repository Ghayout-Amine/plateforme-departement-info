import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe, NgTemplateOutlet } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, map, of } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { StatsService } from '../../services/stats.service';
import { ActualiteService } from '../../services/actualite.service';
import { InternshipService } from '../../services/internship.service';
import { ExamenService } from '../../services/examen.service';
import { PlanningService } from '../../services/planning.service';
import { GradeService } from '../../services/grade.service';
import { AbsenceService } from '../../services/absence.service';
import { SalleService } from '../../services/salle.service';
import { GroupeService } from '../../services/groupe.service';
import { EnrollmentService } from '../../services/enrollment.service';
import { FiliereService } from '../../services/filiere.service';
import { TeacherService } from '../../services/teacher.service';
import { ResourceService } from '../../services/resource.service';
import { DashboardStatsService } from '../../services/dashboard-stats.service';
import { DashboardStats } from '../../models/dashboard-stats.model';
import { Teacher } from '../../models/teacher.model';
import { LearningResource } from '../../models/resource.model';
import {
  APPLICATION_STATUS_COLORS,
  APPLICATION_STATUS_LABELS,
  APPLICATION_STATUSES,
} from '../../models/application-tracking.model';
import { Stats } from '../../models/stats.model';
import { Announcement, PRIORITY_LABELS } from '../../models/actualite.model';
import { Internship, INTERNSHIP_STATUS_LABELS } from '../../models/internship.model';
import { Examen, EXAM_TYPE_LABELS } from '../../models/examen.model';
import { Planning, SESSION_TYPE_LABELS } from '../../models/planning.model';
import { ReleveNotes } from '../../models/grade.model';
import { Absence } from '../../models/absence.model';
import { Enrollment } from '../../models/enrollment.model';
import { ROOM_TYPE_LABELS, Salle } from '../../models/salle.model';
import { hhmm, shortDate, today } from '../../utils/dates';

type DashboardPole = 'all' | 'students' | 'teachers' | 'stages' | 'infra';

type KpiIcon =
  | 'students'
  | 'teachers'
  | 'stages'
  | 'examens'
  | 'planning'
  | 'resources'
  | 'grades'
  | 'modules'
  | 'absences';

interface KpiCard {
  label: string;
  value: string;
  sub: string;
  tone: 'blue' | 'teal' | 'amber' | 'violet' | 'red' | 'green';
  icon: KpiIcon;
  route: string;
}

interface DonutSegment {
  label: string;
  count: number;
  pct: number;
  color: string;
  dashArray: string;
  dashOffset: number;
  route?: string;
}

interface BarMetric {
  label: string;
  valueText: string;
  percent: number;
  color: string;
  hint?: string;
}

const CIRCUMFERENCE = 2 * Math.PI * 52;

const ROLE_TITLES: Record<string, string> = {
  ADMIN: 'Espace Administrateur',
  CHEF_DEPARTEMENT: 'Espace Chef de département',
  ENSEIGNANT: 'Espace Enseignant',
  ETUDIANT: 'Espace Étudiant',
};

// PGDI2026-98 (US60/US61) : Tableau de bord analytique multi-rôles avec KPI, graphiques SVG et raccourcis
@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink, DatePipe, NgTemplateOutlet],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.css',
})
export class Dashboard implements OnInit {
  private readonly http = inject(HttpClient);
  protected readonly auth = inject(AuthService);
  private readonly statsService = inject(StatsService);
  private readonly actualiteService = inject(ActualiteService);
  private readonly internshipService = inject(InternshipService);
  private readonly examenService = inject(ExamenService);
  private readonly planningService = inject(PlanningService);
  private readonly gradeService = inject(GradeService);
  private readonly absenceService = inject(AbsenceService);
  private readonly salleService = inject(SalleService);
  private readonly groupeService = inject(GroupeService);
  private readonly enrollmentService = inject(EnrollmentService);
  private readonly filiereService = inject(FiliereService);
  private readonly teacherService = inject(TeacherService);
  private readonly resourceService = inject(ResourceService);
  private readonly dashboardStatsService = inject(DashboardStatsService);

  readonly priorityLabels = PRIORITY_LABELS;
  readonly internshipStatusLabels = INTERNSHIP_STATUS_LABELS;
  readonly examTypeLabels = EXAM_TYPE_LABELS;
  readonly sessionTypeLabels = SESSION_TYPE_LABELS;
  readonly hhmm = hhmm;
  readonly shortDate = shortDate;
  readonly todayIso = today();

  readonly loading = signal(true);
  readonly stats = signal<Stats | null>(null);
  readonly announcements = signal<Announcement[]>([]);
  readonly internships = signal<Internship[]>([]);
  readonly myInternships = signal<Internship[]>([]);
  readonly examens = signal<Examen[]>([]);
  readonly sessions = signal<Planning[]>([]);
  readonly releve = signal<ReleveNotes | null>(null);
  readonly absences = signal<Absence[]>([]);
  readonly activeRoomsCount = signal(0);
  readonly totalRoomsCount = signal(0);
  readonly groupsCount = signal(0);
  readonly enrollments = signal<Enrollment[]>([]);
  readonly filiereCountFromApi = signal(0);
  readonly unreadContactsCount = signal(0);
  readonly teachersList = signal<Teacher[]>([]);
  readonly deptSessions = signal<Planning[]>([]);
  readonly deptResources = signal<LearningResource[]>([]);
  readonly sallesList = signal<Salle[]>([]);
  readonly activePole = signal<DashboardPole>('all');
  readonly semesterHistory = signal<Array<{ semester: string; releve: ReleveNotes }>>([]);
  readonly supervisedInternships = signal<Internship[]>([]);
  readonly teacherResources = signal<LearningResource[]>([]);

  readonly poleTabs: ReadonlyArray<{ id: DashboardPole; label: string }> = [
    { id: 'all', label: 'Vue d’ensemble' },
    { id: 'students', label: '01 · Étudiants & Scolarité' },
    { id: 'teachers', label: '02 · Enseignants & Pédagogie' },
    { id: 'stages', label: '03 · Stages & PFE' },
    { id: 'infra', label: '04 · Salles & Vie dept.' },
  ];

  setPole(pole: DashboardPole): void {
    this.activePole.set(pole);
  }

  showPole(pole: Exclude<DashboardPole, 'all'>): boolean {
    const current = this.activePole();
    return current === 'all' || current === pole;
  }

  // PGDI2026-102 : indicateurs agrégés par le serveur (GET /api/dashboard/stats), chargés à part
  // pour ne jamais bloquer le reste du tableau de bord si l'appel échoue.
  readonly serverStats = signal<DashboardStats | null>(null);
  readonly applicationStatusLabels = APPLICATION_STATUS_LABELS;
  readonly applicationStatusColors = APPLICATION_STATUS_COLORS;

  /** Barres « candidatures par état » (étudiant : les siennes ; manager : celles de tous les étudiants). */
  readonly applicationBars = computed<BarMetric[]>(() => {
    const byStatus = this.serverStats()?.applicationsByStatus ?? {};
    const total = APPLICATION_STATUSES.reduce((sum, st) => sum + (byStatus[st] ?? 0), 0);
    if (!total) return [];
    // barres proportionnelles à l'état le plus fréquent (plus lisible qu'un % du total)
    const max = Math.max(...APPLICATION_STATUSES.map(st => byStatus[st] ?? 0));
    return APPLICATION_STATUSES
      .filter(st => (byStatus[st] ?? 0) > 0)
      .map(st => ({
        label: APPLICATION_STATUS_LABELS[st],
        valueText: String(byStatus[st]),
        percent: Math.round(((byStatus[st] ?? 0) / max) * 100),
        color: APPLICATION_STATUS_COLORS[st],
      }));
  });

  readonly applicationsTotal = computed(() => {
    const byStatus = this.serverStats()?.applicationsByStatus ?? {};
    return Object.values(byStatus).reduce((sum, n) => sum + (n ?? 0), 0);
  });

  readonly applicationKpis = computed(() =>
    (this.serverStats()?.kpis ?? []).filter(k => ['favorites', 'applications'].includes(k.key)));

  readonly upcomingApplicationSteps = computed(() => (this.serverStats()?.upcomingSteps ?? []).slice(0, 4));

  readonly role = computed(() => this.auth.currentRole() ?? '');
  readonly isManager = computed(() => ['ADMIN', 'CHEF_DEPARTEMENT'].includes(this.role()));
  readonly isTeacher = computed(() => this.role() === 'ENSEIGNANT');
  readonly isStudent = computed(() => this.role() === 'ETUDIANT');
  readonly roleBadge = computed(() => ROLE_TITLES[this.role()] ?? 'Espace Personnel');

  readonly todayLabel = new Date().toLocaleDateString('fr-FR', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

  readonly quickActions = computed(() => {
    if (this.isManager()) {
      return [
        { label: '+ Ajouter étudiant', route: '/students/new', primary: true },
        { label: 'Valider stages / PFE', route: '/stages/validation', primary: false },
        { label: 'Emploi du temps', route: '/emploi-du-temps', primary: false },
        { label: 'Publier annonce', route: '/actualites', primary: false },
      ];
    }
    if (this.isTeacher()) {
      return [
        { label: 'Saisir les notes', route: '/grades', primary: true },
        { label: 'Gérer les absences', route: '/absences', primary: false },
        { label: 'Mon emploi du temps', route: '/emploi-du-temps', primary: false },
        { label: 'Mes examens', route: '/examens', primary: false },
      ];
    }
    return [
      { label: 'Mes notes & PDF', route: '/grades', primary: true },
      { label: 'Mes absences', route: '/absences', primary: false },
      { label: 'Mon stage / PFE', route: '/stages', primary: false },
      { label: 'Offres de stage', route: '/stages/offres', primary: false },
      { label: 'Mes candidatures', route: '/stages/candidatures', primary: false },
    ];
  });

  private plural(n: number, singular: string, pluralWord: string): string {
    return `${n} ${n > 1 ? pluralWord : singular}`;
  }

  readonly kpis = computed<KpiCard[]>(() => {
    const s = this.stats();
    if (this.isManager()) {
      const list = this.internships();
      const pending = list.filter(i => i.status === 'PENDING_VALIDATION').length;
      const activePfe = list.filter(i => i.status === 'IN_PROGRESS' || i.status === 'VALIDATED').length;
      const enrollmentsCount = this.enrollments().length;
      const filieresCount = s?.totalFilieres ?? this.filiereCountFromApi();
      const unread = this.unreadContactsCount();
      return [
        {
          label: 'Étudiants',
          value: String(s?.totalEtudiants ?? '—'),
          sub: `${enrollmentsCount} ${enrollmentsCount > 1 ? 'inscriptions suivies' : 'inscription suivie'}`,
          tone: 'blue',
          icon: 'students',
          route: '/students',
        },
        {
          label: 'Enseignants',
          value: String(s?.totalEnseignants ?? '—'),
          sub: `${this.plural(filieresCount, 'filière', 'filières')} · ${s?.totalModules ?? '—'} modules`,
          tone: 'teal',
          icon: 'teachers',
          route: '/teachers',
        },
        {
          label: 'Stages à valider',
          value: String(pending),
          sub: `${activePfe} ${activePfe > 1 ? 'validés ou en cours' : 'validé ou en cours'}`,
          tone: pending > 0 ? 'amber' : 'green',
          icon: 'stages',
          route: '/stages/validation',
        },
        {
          label: 'Examens à venir',
          value: String(this.examens().length),
          sub: `${this.activeRoomsCount()}/${this.totalRoomsCount()} salles actives · ${unread} ${unread > 1 ? 'msgs non lus' : 'msg non lu'}`,
          tone: 'violet',
          icon: 'examens',
          route: '/examens',
        },
      ];
    }

    if (this.isTeacher()) {
      const planned = this.sessions().filter(se => se.status === 'PLANNED').length;
      const supervised = this.supervisedInternships();
      const plannedDefenses = supervised.filter(i => i.defense?.status === 'PLANNED').length;
      const publishedRes = this.teacherResources().filter(r => r.published).length;
      const pinned = this.announcements().filter(a => a.pinned || a.priority === 'URGENTE').length;
      return [
        {
          label: 'Séances cette semaine',
          value: String(planned),
          sub: `${this.plural(this.sessions().length, 'créneau', 'créneaux')} au planning`,
          tone: 'blue',
          icon: 'planning',
          route: '/emploi-du-temps',
        },
        {
          label: 'Stages & PFE encadrés',
          value: String(supervised.length),
          sub: plannedDefenses > 0
            ? `${plannedDefenses} ${plannedDefenses > 1 ? 'soutenances planifiées' : 'soutenance planifiée'}`
            : 'Suivi des encadrements',
          tone: 'teal',
          icon: 'stages',
          route: '/stages/encadrements',
        },
        {
          label: 'Ressources publiées',
          value: String(publishedRes),
          sub: `${this.teacherResources().length} ${this.teacherResources().length > 1 ? 'supports déposés' : 'support déposé'}`,
          tone: 'amber',
          icon: 'resources',
          route: '/ressources',
        },
        {
          label: 'Examens à venir',
          value: String(this.examens().length),
          sub: `${pinned} ${pinned > 1 ? 'annonces urgentes ou épinglées' : 'annonce urgente ou épinglée'}`,
          tone: 'violet',
          icon: 'examens',
          route: '/examens',
        },
      ];
    }

    // Étudiant
    const rel = this.releve();
    const modules = rel?.modules ?? [];
    const validated = modules.filter(m => m.status === 'VALIDE').length;
    const comp = modules.filter(m => m.status === 'VALIDE_PAR_COMPENSATION').length;
    const att = this.studentAttendanceStats();
    const unjLabel = this.plural(att.unjustified, 'non justifiée', 'non justifiées');
    const absSub = att.unjustified > 0 && att.pending > 0
      ? `${unjLabel} · ${att.pending} en attente`
      : att.unjustified > 0
        ? unjLabel
        : att.pending > 0
          ? `${att.pending} en attente de validation`
          : 'Aucune absence non justifiée';
    const myInt = this.myInternships();
    const latestStage = myInt[0];

    return [
      {
        label: 'Moyenne générale',
        value: rel ? `${rel.semesterAverage.toFixed(2)}/20` : '—',
        sub: rel ? `${rel.decision}${rel.mention ? ' · ' + rel.mention : ''}` : 'Notes en attente de publication',
        tone: rel && rel.semesterAverage >= 10 ? 'green' : 'blue',
        icon: 'grades',
        route: '/grades',
      },
      {
        label: 'Modules validés',
        value: modules.length ? `${validated + comp}/${modules.length}` : '—',
        sub: comp > 0 ? `${comp} par compensation` : 'Relevé semestriel',
        tone: 'teal',
        icon: 'modules',
        route: '/grades',
      },
      {
        label: 'Absences',
        value: String(att.total),
        sub: absSub,
        tone: att.unjustified > 0 ? 'red' : att.pending > 0 ? 'amber' : 'green',
        icon: 'absences',
        route: '/absences',
      },
      {
        label: 'Mon stage / PFE',
        value: latestStage ? INTERNSHIP_STATUS_LABELS[latestStage.status] : 'Aucun',
        sub: latestStage?.supervisorName
          ? `Encadrant : ${latestStage.supervisorName}`
          : latestStage
            ? latestStage.companyName
            : 'Déclarer une convention',
        tone: latestStage?.status === 'REJECTED' ? 'amber' : 'violet',
        icon: 'stages',
        route: '/stages',
      },
    ];
  });

  readonly donutTitle = computed(() => {
    if (this.isManager()) return 'Stages & PFE par statut';
    if (this.isTeacher()) return 'Mes séances par type (semaine)';
    const sem = this.releve()?.semester ?? 'S3';
    return `Validation des modules (${sem})`;
  });

  readonly donutCenterLabel = computed(() => {
    if (this.isManager()) {
      const count = this.internships().length;
      return { count, text: count <= 1 ? 'Stage' : 'Stages' };
    }
    if (this.isTeacher()) {
      const count = this.sessions().filter(s => s.status === 'PLANNED').length;
      return { count, text: count <= 1 ? 'Séance' : 'Séances' };
    }
    const count = this.releve()?.modules.length ?? 0;
    return { count, text: count <= 1 ? 'Module' : 'Modules' };
  });

  readonly donutSegments = computed<DonutSegment[]>(() => {
    let raw: Array<{ label: string; count: number; color: string }> = [];

    if (this.isManager()) {
      const list = this.internships();
      raw = [
        { label: 'En attente', count: list.filter(i => i.status === 'PENDING_VALIDATION').length, color: '#9b4c28' },
        { label: 'Validées', count: list.filter(i => i.status === 'VALIDATED').length, color: '#5d8987' },
        { label: 'En cours', count: list.filter(i => i.status === 'IN_PROGRESS').length, color: '#1f2937' },
        { label: 'Terminés', count: list.filter(i => i.status === 'COMPLETED').length, color: '#0e5a36' },
        { label: 'Refusées / Annulées', count: list.filter(i => i.status === 'REJECTED' || i.status === 'CANCELLED').length, color: '#b91c1c' },
      ];
    } else if (this.isTeacher()) {
      const planned = this.sessions().filter(s => s.status === 'PLANNED');
      raw = [
        { label: 'Cours magistral (CM)', count: planned.filter(s => s.sessionType === 'CM').length, color: '#1f2937' },
        { label: 'Travaux dirigés (TD)', count: planned.filter(s => s.sessionType === 'TD').length, color: '#0e5a36' },
        { label: 'Travaux pratiques (TP)', count: planned.filter(s => s.sessionType === 'TP').length, color: '#475569' },
      ];
    } else {
      const mods = this.releve()?.modules ?? [];
      raw = [
        { label: 'Validés', count: mods.filter(m => m.status === 'VALIDE').length, color: '#0e5a36' },
        { label: 'Par compensation', count: mods.filter(m => m.status === 'VALIDE_PAR_COMPENSATION').length, color: '#5d8987' },
        { label: 'Non validés', count: mods.filter(m => m.status === 'NON_VALIDE').length, color: '#b91c1c' },
      ];
    }

    return this.buildDonut(raw);
  });

  readonly studentFiliereSegments = computed<DonutSegment[]>(() => {
    const enr = this.enrollments();
    if (enr.length === 0) return [];
    const byFiliere = new Map<string, number>();
    for (const e of enr) {
      const key = e.filiereCode || e.filiereNom || 'Autre';
      byFiliere.set(key, (byFiliere.get(key) ?? 0) + 1);
    }
    const palette = ['#1f2937', '#0e5a36', '#5d8987', '#9b4c28', '#475569'];
    const raw = Array.from(byFiliere.entries())
      .sort((a, b) => b[1] - a[1])
      .map(([label, count], idx) => ({
        label,
        count,
        color: palette[idx % palette.length],
      }));
    return this.buildDonut(raw);
  });

  private buildDonut(raw: Array<{ label: string; count: number; color: string }>): DonutSegment[] {
    const total = raw.reduce((sum, item) => sum + item.count, 0);
    if (total === 0) return [];

    let offset = 0;
    return raw
      .filter(item => item.count > 0)
      .map(item => {
        const ratio = item.count / total;
        const len = ratio * CIRCUMFERENCE;
        const segment: DonutSegment = {
          label: item.label,
          count: item.count,
          pct: Math.round(ratio * 100),
          color: item.color,
          dashArray: `${len.toFixed(2)} ${(CIRCUMFERENCE - len).toFixed(2)}`,
          dashOffset: Number((-offset).toFixed(2)),
        };
        offset += len;
        return segment;
      });
  }

  private buildProportionalBars(
    items: Array<{ label: string; count: number; valueText?: string; color: string }>
  ): BarMetric[] {
    if (items.length === 0 || items.every(i => i.count === 0)) return [];
    const max = Math.max(...items.map(i => i.count), 1);
    return items.map(i => ({
      label: i.label,
      valueText: i.valueText ?? String(i.count),
      percent: i.count > 0 ? Math.round((i.count / max) * 100) : 0,
      color: i.color,
    }));
  }

  readonly barTitle = computed(() => {
    if (this.isManager()) return 'Inscriptions par filière & ressources';
    if (this.isTeacher()) {
      return this.examens().length > 0 ? 'Examens à venir par type' : 'Offre de formation & annonces';
    }
    return 'Notes par module (sur 20)';
  });

  readonly barMetrics = computed<BarMetric[]>(() => {
    if (this.isManager()) {
      const bars: BarMetric[] = [];
      const enr = this.enrollments();
      if (enr.length > 0) {
        const byFiliere = new Map<string, number>();
        for (const e of enr) {
          const key = e.filiereCode || e.filiereNom || 'Autre';
          byFiliere.set(key, (byFiliere.get(key) ?? 0) + 1);
        }
        const max = Math.max(...Array.from(byFiliere.values()), 1);
        for (const [label, count] of byFiliere.entries()) {
          bars.push({
            label,
            valueText: `${count} étudiant${count > 1 ? 's' : ''}`,
            percent: Math.round((count / max) * 100),
            color: '#1f2937',
          });
        }
      }
      const teachersCount = this.stats()?.totalEnseignants ?? 0;
      const roomsRatio = this.totalRoomsCount() > 0
        ? Math.round((this.activeRoomsCount() / this.totalRoomsCount()) * 100)
        : 0;
      bars.push(
        {
          label: 'Enseignants',
          valueText: String(teachersCount),
          percent: teachersCount > 0 ? Math.min(100, teachersCount * 10) : 0,
          color: '#5d8987',
        },
        {
          label: 'Salles actives',
          valueText: `${this.activeRoomsCount()} / ${this.totalRoomsCount()}`,
          percent: roomsRatio,
          color: '#0e5a36',
        },
        {
          label: 'Groupes constitués',
          valueText: String(this.groupsCount()),
          percent: this.groupsCount() > 0 ? Math.min(100, this.groupsCount() * 20) : 0,
          color: '#1f2937',
        },
        {
          label: 'Examens à venir',
          valueText: String(this.examens().length),
          percent: this.examens().length > 0 ? Math.min(100, this.examens().length * 15) : 0,
          color: '#475569',
        },
      );
      return bars;
    }

    if (this.isTeacher()) {
      const ex = this.examens();
      if (ex.length > 0) {
        const total = ex.length;
        return (['CC', 'TP', 'FINAL', 'RATTRAPAGE'] as const).map(type => {
          const count = ex.filter(e => e.examType === type).length;
          return {
            label: EXAM_TYPE_LABELS[type],
            valueText: String(count),
            percent: Math.round((count / total) * 100),
            color: type === 'FINAL' ? '#1f2937' : type === 'RATTRAPAGE' ? '#9b4c28' : '#0e5a36',
          };
        });
      }
      const s = this.stats();
      const raw = [
        { label: 'Modules du département', count: s?.totalModules ?? 0, color: '#1f2937' },
        { label: 'Filières actives', count: s?.totalFilieres ?? 0, color: '#0e5a36' },
        { label: 'Étudiants inscrits', count: s?.totalEtudiants ?? 0, color: '#5d8987' },
        { label: 'Annonces publiées', count: this.announcements().length, color: '#9b4c28' },
      ];
      const max = Math.max(...raw.map(r => r.count), 1);
      return raw.map(r => ({
        label: r.label,
        valueText: String(r.count),
        percent: r.count > 0 ? Math.round((r.count / max) * 100) : 0,
        color: r.color,
      }));
    }

    const mods = this.releve()?.modules ?? [];
    return mods.slice(0, 6).map(m => ({
      label: `${m.code} · ${m.name}`,
      valueText: `${m.score.toFixed(2)}/20`,
      percent: Math.min(100, Math.round((m.score / 20) * 100)),
      color: m.score >= 10 ? '#0e5a36' : m.score >= 8 ? '#9b4c28' : '#b91c1c',
    }));
  });

  readonly pendingInternships = computed(() =>
    this.internships()
      .filter(i => i.status === 'PENDING_VALIDATION' || (i.status === 'VALIDATED' && !i.supervisorId))
      .slice(0, 5)
  );

  readonly upcomingSessions = computed(() =>
    this.sessions()
      .filter(s => s.status === 'PLANNED' && s.sessionDate >= this.todayIso)
      .sort((a, b) => `${a.sessionDate}${a.startTime}`.localeCompare(`${b.sessionDate}${b.startTime}`))
      .slice(0, 5)
  );

  readonly upcomingExams = computed(() => this.examens().slice(0, 4));
  readonly recentAnnouncements = computed(() => this.announcements().slice(0, 4));

  /** Pôle 01 Chef/Admin : effectifs, filières, modules, groupes et examens à venir. */
  readonly scolariteBars = computed<BarMetric[]>(() => {
    const s = this.stats();
    const filieres = this.filiereCountFromApi() || s?.totalFilieres || 0;
    return this.buildProportionalBars([
      { label: 'Étudiants inscrits', count: s?.totalEtudiants ?? 0, color: '#1f2937' },
      { label: 'Filières ouvertes', count: filieres, color: '#5d8987' },
      { label: 'Modules du département', count: s?.totalModules ?? 0, color: '#0e5a36' },
      { label: 'Groupes constitués', count: this.groupsCount(), color: '#475569' },
      { label: 'Examens à venir', count: this.examens().length, color: '#9b4c28' },
    ]);
  });

  /** PGDI2026-103 : activité hebdomadaire et ressources pédagogiques pour le Chef / Admin. */
  readonly academicActivityBars = computed<BarMetric[]>(() => {
    const planned = this.deptSessions().filter(s => s.status === 'PLANNED');
    const publishedRes = this.deptResources().filter(r => r.published).length;
    return this.buildProportionalBars([
      { label: 'Cours magistraux (CM · semaine)', count: planned.filter(s => s.sessionType === 'CM').length, color: '#1f2937' },
      { label: 'Travaux dirigés (TD · semaine)', count: planned.filter(s => s.sessionType === 'TD').length, color: '#5d8987' },
      { label: 'Travaux pratiques (TP · semaine)', count: planned.filter(s => s.sessionType === 'TP').length, color: '#0e5a36' },
      { label: 'Ressources pédagogiques publiées', count: publishedRes, color: '#9b4c28' },
    ]);
  });

  /** PGDI2026-103 : répartition des enseignants actifs par spécialité. */
  readonly teacherSpecialtyBars = computed<BarMetric[]>(() => {
    const teachers = this.teachersList();
    if (teachers.length === 0) return [];
    const bySpec = new Map<string, number>();
    for (const t of teachers) {
      const key = t.specialty?.trim() || 'Informatique';
      bySpec.set(key, (bySpec.get(key) ?? 0) + 1);
    }
    const palette = ['#1f2937', '#0e5a36', '#5d8987', '#9b4c28', '#475569'];
    const entries = Array.from(bySpec.entries()).sort((a, b) => b[1] - a[1]).slice(0, 6);
    return this.buildProportionalBars(
      entries.map(([label, count], idx) => ({
        label,
        count,
        valueText: `${count} enseignant${count > 1 ? 's' : ''}`,
        color: palette[idx % palette.length],
      }))
    );
  });

  readonly teacherTitleSummary = computed(() => {
    const list = this.teachersList();
    if (list.length === 0) return '';
    const byTitle = new Map<string, number>();
    for (const t of list) {
      const title = t.academicTitle?.trim() || 'Enseignant';
      byTitle.set(title, (byTitle.get(title) ?? 0) + 1);
    }
    return Array.from(byTitle.entries())
      .sort((a, b) => b[1] - a[1])
      .slice(0, 3)
      .map(([title, n]) => `${n} ${title}`)
      .join(' · ');
  });

  readonly totalSeatCapacity = computed(() =>
    this.sallesList()
      .filter(s => s.isActive)
      .reduce((sum, s) => sum + (s.capacity || 0), 0)
  );

  /** Pôle 04 Chef/Admin : parc de salles par type et capacité d'accueil. */
  readonly roomsInfraBars = computed<BarMetric[]>(() => {
    const salles = this.sallesList();
    if (salles.length === 0) return [];
    const order: Array<{ type: Salle['roomType']; color: string }> = [
      { type: 'AMPHI', color: '#1f2937' },
      { type: 'CLASSROOM', color: '#5d8987' },
      { type: 'LAB', color: '#0e5a36' },
      { type: 'OTHER', color: '#475569' },
    ];
    const items = order
      .map(({ type, color }) => {
        const matching = salles.filter(s => s.roomType === type);
        const active = matching.filter(s => s.isActive);
        const seats = active.reduce((sum, s) => sum + (s.capacity || 0), 0);
        return {
          label: ROOM_TYPE_LABELS[type],
          count: seats > 0 ? seats : matching.length,
          valueText: `${active.length}/${matching.length} active${matching.length > 1 ? 's' : ''} · ${seats} pl.`,
          color,
          hasAny: matching.length > 0,
        };
      })
      .filter(item => item.hasAny);
    return this.buildProportionalBars(items);
  });

  /** Évolution académique de l'étudiant sur tous les semestres disponibles (S1..S6). */
  readonly semesterEvolutionBars = computed<BarMetric[]>(() =>
    this.semesterHistory().map(({ semester, releve }) => {
      const avg = releve.semesterAverage;
      return {
        label: `${semester} · ${releve.decision}`,
        valueText: `${avg.toFixed(2)}/20`,
        percent: Math.min(100, Math.round((avg / 20) * 100)),
        color: avg >= 12 ? '#0e5a36' : avg >= 10 ? '#5d8987' : '#dc2626',
      };
    })
  );

  readonly studentTrendSummary = computed(() => {
    const hist = this.semesterHistory();
    if (hist.length >= 2) {
      const prev = hist[hist.length - 2];
      const curr = hist[hist.length - 1];
      const diff = curr.releve.semesterAverage - prev.releve.semesterAverage;
      const sign = diff > 0 ? '+' : '';
      return `${curr.semester} vs ${prev.semester} : ${sign}${diff.toFixed(2)} pts`;
    }
    const rel = this.releve();
    return rel ? `${rel.semester} · ${rel.semesterAverage.toFixed(2)}/20 (${rel.decision})` : '';
  });

  readonly studentAttendanceStats = computed(() => {
    const abs = this.absences();
    const justified = abs.filter(a => a.justified || a.status === 'JUSTIFIED').length;
    const pending = abs.filter(a => !a.justified && a.status === 'PENDING_JUSTIFICATION').length;
    const unjustified = Math.max(0, abs.length - justified - pending);
    return { total: abs.length, justified, pending, unjustified };
  });

  /** Activité pédagogique de l'enseignant : ressources déposées, examens et encadrements. */
  readonly teacherResourcesBars = computed<BarMetric[]>(() => {
    const res = this.teacherResources();
    return this.buildProportionalBars([
      { label: 'Supports de cours', count: res.filter(r => r.type === 'COURSE').length, color: '#5d8987' },
      { label: 'Fiches TD', count: res.filter(r => r.type === 'TD').length, color: '#0e5a36' },
      { label: 'Travaux pratiques (TP)', count: res.filter(r => r.type === 'TP').length, color: '#b8860b' },
      { label: 'Stages / PFE encadrés', count: this.supervisedInternships().length, color: '#0b2545' },
      { label: 'Examens à venir', count: this.examens().length, color: '#475569' },
    ]);
  });

  readonly defenseSummaryCounts = computed(() => {
    const list = this.internships();
    return {
      planned: list.filter(i => i.defense?.status === 'PLANNED').length,
      done: list.filter(i => i.defense?.status === 'DONE').length,
      withSupervisor: list.filter(i => !!i.supervisorId).length,
    };
  });

  ngOnInit(): void {
    this.loadDashboard();
  }

  loadDashboard(): void {
    this.loading.set(true);
    this.loadServerStats();
    const common$ = {
      stats: this.statsService.getStats().pipe(catchError(() => of(null))),
      announcements: this.actualiteService.getAnnouncements().pipe(catchError(() => of([] as Announcement[]))),
    };

    if (this.isManager()) {
      const contactParams = new HttpParams().set('status', 'NEW').set('size', '1');
      forkJoin({
        ...common$,
        internships: this.internshipService.getAll().pipe(catchError(() => of([] as Internship[]))),
        examens: this.examenService.getAll({ from: this.todayIso }).pipe(catchError(() => of([] as Examen[]))),
        salles: this.salleService.getAll().pipe(catchError(() => of([]))),
        groupes: this.groupeService.getAll().pipe(catchError(() => of([]))),
        enrollments: this.enrollmentService.getAll({}).pipe(catchError(() => of([] as Enrollment[]))),
        filieres: this.filiereService.getFilieresPubliques().pipe(catchError(() => of({ filieres: [], demo: true }))),
        teachers: this.teacherService.getAll(true).pipe(catchError(() => of([] as Teacher[]))),
        plannings: this.planningService.getWeek(this.todayIso).pipe(catchError(() => of([] as Planning[]))),
        resources: this.resourceService.list(null, null).pipe(catchError(() => of([] as LearningResource[]))),
        contactsUnread: this.http.get<any>('/api/contact', { params: contactParams }).pipe(
          map(res => res?.page?.totalElements ?? res?.totalElements ?? res?.content?.length ?? 0),
          catchError(() => of(0))
        ),
      }).subscribe(res => {
        this.stats.set(res.stats);
        this.announcements.set(res.announcements);
        this.internships.set(res.internships);
        this.examens.set(res.examens);
        this.sallesList.set(res.salles);
        this.totalRoomsCount.set(res.salles.length);
        this.activeRoomsCount.set(res.salles.filter(s => s.isActive).length);
        this.groupsCount.set(res.groupes.length);
        this.enrollments.set(res.enrollments);
        this.filiereCountFromApi.set(res.filieres.filieres.length);
        this.teachersList.set(res.teachers);
        this.deptSessions.set(res.plannings);
        this.deptResources.set(res.resources);
        this.unreadContactsCount.set(res.contactsUnread);
        this.loading.set(false);
      });
      return;
    }

    if (this.isTeacher()) {
      forkJoin({
        ...common$,
        sessions: this.planningService.getMyWeek(this.todayIso).pipe(catchError(() => of([] as Planning[]))),
        examens: this.examenService.getMine(this.todayIso).pipe(catchError(() => of([] as Examen[]))),
        supervised: this.internshipService.getSupervised().pipe(catchError(() => of([] as Internship[]))),
        resources: this.resourceService.list(null, null).pipe(catchError(() => of([] as LearningResource[]))),
      }).subscribe(res => {
        this.stats.set(res.stats);
        this.announcements.set(res.announcements);
        this.sessions.set(res.sessions);
        this.examens.set(res.examens);
        this.supervisedInternships.set(res.supervised);
        this.teacherResources.set(res.resources);
        this.loading.set(false);
      });
      return;
    }

    // Étudiant : charger tous les semestres (S1..S6) pour tracer son évolution académique
    const semesters: string[] = ['S1', 'S2', 'S3', 'S4', 'S5', 'S6'];
    forkJoin({
      ...common$,
      releves: forkJoin(
        semesters.map(sem =>
          this.gradeService.getMyReleve(sem).pipe(
            map(rel => (rel && rel.modules && rel.modules.length > 0 ? { semester: sem, releve: rel } : null)),
            catchError(() => of(null))
          )
        )
      ),
      absences: this.absenceService.getMyAbsences().pipe(catchError(() => of([] as Absence[]))),
      myInternships: this.internshipService.getMine().pipe(catchError(() => of([] as Internship[]))),
      sessions: this.planningService.getMyWeek(this.todayIso).pipe(catchError(() => of([] as Planning[]))),
      examens: this.examenService.getMine(this.todayIso).pipe(catchError(() => of([] as Examen[]))),
    }).subscribe(res => {
      this.stats.set(res.stats);
      this.announcements.set(res.announcements);
      const history = res.releves.filter((x): x is { semester: string; releve: ReleveNotes } => x !== null);
      this.semesterHistory.set(history);
      const s3 = history.find(x => x.semester === 'S3')?.releve ?? history[history.length - 1]?.releve ?? null;
      this.releve.set(s3);
      this.absences.set(res.absences);
      this.myInternships.set(res.myInternships);
      this.sessions.set(res.sessions);
      this.examens.set(res.examens);
      this.loading.set(false);
    });
  }

  /** PGDI2026-102 : KPI serveur (GET /api/dashboard/stats). Une réponse inattendue est ignorée. */
  private loadServerStats(): void {
    if (!this.auth.isLoggedIn()) return;
    this.dashboardStatsService.getStats()
      .pipe(catchError(() => of(null)))
      .subscribe(res => this.serverStats.set(res && !Array.isArray(res) && Array.isArray(res.kpis) ? res : null));
  }
}
