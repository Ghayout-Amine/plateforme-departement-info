import {
  APPLICATION_STATUSES,
  ApplicationStatus,
  ApplicationTracking,
  ApplicationTrackingRequest,
} from '../../../models/application-tracking.model';
import { JobOffer } from '../../../models/job-offer.model';

// PGDI2026-102 (US67) : fonctions pures du suivi des candidatures (testées sans navigateur)

/** Filtre de la page : un statut précis, « en cours » (pas encore d'issue) ou tout. */
export type TrackingFilter = ApplicationStatus | 'ALL' | 'ACTIVE';

const CLOSED: ApplicationStatus[] = ['ACCEPTED', 'REJECTED', 'WITHDRAWN'];

/** Toute étape après « À voir » signifie que l'étudiant a postulé. */
export function isApplied(status: ApplicationStatus): boolean {
  return status !== 'TO_REVIEW';
}

export function isClosed(status: ApplicationStatus): boolean {
  return CLOSED.includes(status);
}

/** Nombre d'offres par statut, tous les statuts présents (0 par défaut). */
export function countByStatus(list: ApplicationTracking[]): Record<ApplicationStatus, number> {
  const counts = Object.fromEntries(APPLICATION_STATUSES.map((s) => [s, 0])) as Record<ApplicationStatus, number>;
  for (const t of list) counts[t.status] = (counts[t.status] ?? 0) + 1;
  return counts;
}

export function filterTrackings(list: ApplicationTracking[], filter: TrackingFilter, query = ''): ApplicationTracking[] {
  const words = normalize(query).split(/\s+/).filter(Boolean);
  return list.filter((t) => {
    if (filter === 'ACTIVE' && isClosed(t.status)) return false;
    if (filter !== 'ALL' && filter !== 'ACTIVE' && t.status !== filter) return false;
    if (!words.length) return true;
    const haystack = normalize(`${t.title} ${t.company} ${t.location ?? ''} ${t.notes ?? ''}`);
    return words.every((w) => haystack.includes(w));
  });
}

/** Prochaines étapes (entretien, relance…) à partir d'aujourd'hui, les plus proches d'abord. */
export function upcomingSteps(list: ApplicationTracking[], todayIso: string, max = 5): ApplicationTracking[] {
  return list
    .filter((t) => !!t.nextStepAt && t.nextStepAt >= todayIso && !isClosed(t.status))
    .sort((a, b) => (a.nextStepAt ?? '').localeCompare(b.nextStepAt ?? ''))
    .slice(0, max);
}

/** « aujourd'hui », « demain », « dans 3 jours », « en retard de 2 jours ». */
export function dueLabel(dateIso: string | null, todayIso: string): string {
  if (!dateIso) return '';
  const days = Math.round((Date.parse(dateIso) - Date.parse(todayIso)) / 86_400_000);
  if (Number.isNaN(days)) return '';
  if (days === 0) return "aujourd'hui";
  if (days === 1) return 'demain';
  if (days > 1) return `dans ${days} jours`;
  return `en retard de ${-days} jour${days < -1 ? 's' : ''}`;
}

/** Corps de la requête POST pour une offre externe (les données sont copiées : l'offre n'est pas stockée ailleurs). */
export function toTrackingRequest(offer: JobOffer, status: ApplicationStatus = 'TO_REVIEW'): ApplicationTrackingRequest {
  return {
    title: offer.title,
    company: offer.company || null,
    location: offer.location || null,
    url: offer.url,
    source: offer.source || null,
    externalId: offer.id || null,
    snippet: offer.snippet ? offer.snippet.slice(0, 1000) : null,
    postedDate: offer.postedDate || null,
    status,
  };
}

/** Index des offres suivies par URL, pour afficher ★ / « Postulé » dans la liste des offres. */
export function indexByUrl(list: ApplicationTracking[]): Map<string, ApplicationTracking> {
  const map = new Map<string, ApplicationTracking>();
  for (const t of list) if (t.url) map.set(t.url, t);
  return map;
}

/** Taux de réponse : candidatures ayant obtenu un retour (entretien, offre, acceptée, refusée) / envoyées. */
export function responseRate(counts: Record<ApplicationStatus, number>): number | null {
  const sent = APPLICATION_STATUSES.filter(isApplied).reduce((sum, s) => sum + (s === 'WITHDRAWN' ? 0 : counts[s]), 0);
  if (!sent) return null;
  const answered = counts.INTERVIEW + counts.OFFER_RECEIVED + counts.ACCEPTED + counts.REJECTED;
  return Math.round((answered / sent) * 100);
}

/** JJ/MM/AAAA à partir de AAAA-MM-JJ (ou d'une date-heure ISO). */
export function frDate(iso: string | null | undefined): string {
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso ?? '');
  return m ? `${m[3]}/${m[2]}/${m[1]}` : '';
}

function normalize(text: string): string {
  return text.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
}
