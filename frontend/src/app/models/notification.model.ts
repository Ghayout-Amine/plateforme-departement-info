// PGDI2026-106 : centre de notifications in-app

export type NotificationType =
  | 'DEFENSE_PLANNED'
  | 'DEFENSE_CANCELLED'
  | 'AGREEMENT_VALIDATED'
  | 'AGREEMENT_REJECTED'
  | 'GRADE_PUBLISHED'
  | 'ABSENCE_JUSTIFIED'
  | 'URGENT_ANNOUNCEMENT';

export interface AppNotification {
  id: number;
  type: NotificationType;
  title: string;
  message: string;
  /** Route Angular de la page concernée (ex. /stages), absente si aucun lien. */
  link: string | null;
  read: boolean;
  createdAt: string;
}

export interface NotificationPage {
  content: AppNotification[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  unreadCount: number;
}

export const NOTIFICATION_TYPE_LABELS: Record<NotificationType, string> = {
  DEFENSE_PLANNED: 'Soutenance',
  DEFENSE_CANCELLED: 'Soutenance',
  AGREEMENT_VALIDATED: 'Convention',
  AGREEMENT_REJECTED: 'Convention',
  GRADE_PUBLISHED: 'Note',
  ABSENCE_JUSTIFIED: 'Absence',
  URGENT_ANNOUNCEMENT: 'Annonce urgente',
};

/** Types à afficher en alerte (rouge/orange) plutôt qu'en information. */
export const NOTIFICATION_ALERT_TYPES: NotificationType[] = [
  'DEFENSE_CANCELLED',
  'AGREEMENT_REJECTED',
  'URGENT_ANNOUNCEMENT',
];
