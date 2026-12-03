export interface ContactMessage {
  nom: string;
  email: string;
  sujet: string;
  message: string;
}

// PGDI2026-99 : messages reçus, consultés par l'admin et le chef de département
export type ContactMessageStatus = 'NEW' | 'READ' | 'REPLIED' | 'ARCHIVED';

export const CONTACT_STATUS_LABELS: Record<ContactMessageStatus, string> = {
  NEW: 'Nouveau',
  READ: 'Lu',
  REPLIED: 'Répondu',
  ARCHIVED: 'Archivé'
};

export interface ReceivedContactMessage {
  id: number;
  fullName: string;
  email: string;
  subject: string;
  message: string;
  status: ContactMessageStatus;
  createdAt: string;
}

// Page Spring Data renvoyée par GET /api/contact
export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}
