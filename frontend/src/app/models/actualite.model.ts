// PGDI2026-88 / PGDI2026-89 : annonces officielles et veille technologique
// PGDI2026-99 : médias des annonces (image, GIF, vidéo)

export type AnnouncementPriority = 'NORMALE' | 'IMPORTANTE' | 'URGENTE';

export const PRIORITY_LABELS: Record<AnnouncementPriority, string> = {
  NORMALE: 'Normale',
  IMPORTANTE: 'Importante',
  URGENTE: 'Urgente'
};

export type AnnouncementMediaType = 'IMAGE' | 'VIDEO';

export interface Announcement {
  id: number;
  title: string;
  content: string;
  priority: AnnouncementPriority;
  pinned: boolean;
  publishedAt: string;
  authorName?: string | null;
  updatedAt?: string | null;
  // PGDI2026-99 : lien à afficher (fichier servi par /api/actualites/media/… ou lien externe)
  mediaType?: AnnouncementMediaType | null;
  mediaUrl?: string | null;
  mediaUploaded?: boolean;
}

// POST et PUT /api/actualites/departement
export interface AnnouncementRequest {
  title: string;
  content: string;
  priority: AnnouncementPriority;
  pinned: boolean;
  // PGDI2026-99 : lien http(s) externe ; un fichier se dépose ensuite avec uploadMedia()
  mediaType?: AnnouncementMediaType | null;
  mediaUrl?: string | null;
  removeMedia?: boolean;
}

export interface TechArticle {
  title: string;
  summary: string;
  link: string;
  imageUrl?: string | null;
  publishedAt?: string | null;
  source: string;
}

// GET /api/actualites/veille-externe
export interface TechWatchResponse {
  articles: TechArticle[];
  unavailableSources: string[];
  updatedAt?: string | null;
}
