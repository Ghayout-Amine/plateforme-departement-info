// PGDI2026-102 (US67) : offre de stage suivie par l'étudiant (favori puis candidature)
export type ApplicationStatus =
  | 'TO_REVIEW'
  | 'SENT'
  | 'INTERVIEW'
  | 'OFFER_RECEIVED'
  | 'ACCEPTED'
  | 'REJECTED'
  | 'WITHDRAWN';

export interface ApplicationTracking {
  id: number;
  title: string;
  company: string;
  location: string | null;
  url: string | null;
  source: string | null;
  externalId: string | null;
  snippet: string | null;
  postedDate: string | null; // AAAA-MM-JJ
  status: ApplicationStatus;
  appliedAt: string | null;
  nextStepAt: string | null;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

/** Corps de POST /api/stages/favoris (depuis une offre externe ou saisie manuelle). */
export interface ApplicationTrackingRequest {
  title: string;
  company?: string | null;
  location?: string | null;
  url?: string | null;
  source?: string | null;
  externalId?: string | null;
  snippet?: string | null;
  postedDate?: string | null;
  status?: ApplicationStatus | null;
  notes?: string | null;
}

/** Corps de PATCH /api/stages/favoris/{id} : seuls les champs renseignés sont modifiés. */
export interface ApplicationTrackingUpdate {
  status?: ApplicationStatus;
  notes?: string | null;
  nextStepAt?: string | null;
  clearNextStep?: boolean;
}

/** Ordre d'affichage : du favori « À voir » jusqu'à l'issue de la candidature. */
export const APPLICATION_STATUSES: ApplicationStatus[] = [
  'TO_REVIEW', 'SENT', 'INTERVIEW', 'OFFER_RECEIVED', 'ACCEPTED', 'REJECTED', 'WITHDRAWN',
];

export const APPLICATION_STATUS_LABELS: Record<ApplicationStatus, string> = {
  TO_REVIEW: 'À voir',
  SENT: 'Postulé',
  INTERVIEW: 'Entretien',
  OFFER_RECEIVED: 'Offre reçue',
  ACCEPTED: 'Acceptée',
  REJECTED: 'Refusée',
  WITHDRAWN: 'Abandonnée',
};

/** Couleur de chaque statut (pastilles, barres du tableau de bord). */
export const APPLICATION_STATUS_COLORS: Record<ApplicationStatus, string> = {
  TO_REVIEW: '#64748b',
  SENT: '#2455d6',
  INTERVIEW: '#b45309',
  OFFER_RECEIVED: '#0f766e',
  ACCEPTED: '#059669',
  REJECTED: '#dc2626',
  WITHDRAWN: '#94a3b8',
};
