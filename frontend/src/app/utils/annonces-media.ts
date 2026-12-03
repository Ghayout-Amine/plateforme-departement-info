// PGDI2026-99 : fonctions utilitaires pour les médias et le carrousel des annonces
import { Announcement, AnnouncementMediaType } from '../models/actualite.model';

export type MediaKind = 'image' | 'video' | 'youtube';

export const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
export const MAX_VIDEO_BYTES = 20 * 1024 * 1024;

export const ACCEPTED_MEDIA = 'image/jpeg,image/png,image/gif,image/webp,video/mp4,video/webm';

const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/gif', 'image/webp'];
const VIDEO_TYPES = ['video/mp4', 'video/webm'];

/** Identifiant YouTube (11 caractères) d'un lien youtube.com/watch, youtu.be, /shorts ou /embed, sinon null. */
export function youtubeId(url: string | null | undefined): string | null {
  if (!url) return null;
  let parsed: URL;
  try {
    parsed = new URL(url);
  } catch {
    return null;
  }
  const host = parsed.hostname.replace(/^www\.|^m\./, '');
  let id: string | null = null;
  if (host === 'youtu.be') {
    id = parsed.pathname.slice(1).split('/')[0];
  } else if (host === 'youtube.com' || host === 'youtube-nocookie.com') {
    if (parsed.pathname === '/watch') {
      id = parsed.searchParams.get('v');
    } else {
      const match = parsed.pathname.match(/^\/(?:shorts|embed|live)\/([^/]+)/);
      id = match ? match[1] : null;
    }
  }
  return id && /^[A-Za-z0-9_-]{11}$/.test(id) ? id : null;
}

/** Comment afficher le média d'une annonce (null si elle n'en a pas). */
export function mediaKind(a: Pick<Announcement, 'mediaType' | 'mediaUrl'>): MediaKind | null {
  if (!a.mediaUrl || !a.mediaType) return null;
  if (a.mediaType === 'IMAGE') return 'image';
  return youtubeId(a.mediaUrl) ? 'youtube' : 'video';
}

/** Lien http(s) valide avec un hôte (même règle que le backend). */
export function isHttpUrl(value: string): boolean {
  const url = value.trim();
  if (!url || url.length > 1000 || /\s/.test(url)) return false;
  try {
    const parsed = new URL(url);
    return (parsed.protocol === 'http:' || parsed.protocol === 'https:') && parsed.hostname.length > 0;
  } catch {
    return false;
  }
}

/** Type deviné d'après le lien (YouTube, .mp4, .gif…), null si on ne peut pas savoir. */
export function guessMediaType(url: string): AnnouncementMediaType | null {
  const value = url.trim();
  if (youtubeId(value) || /\.(mp4|webm)([?#]|$)/i.test(value)) return 'VIDEO';
  if (/\.(png|jpe?g|gif|webp)([?#]|$)/i.test(value)) return 'IMAGE';
  return null;
}

/** Contrôle côté navigateur avant l'envoi (le serveur revérifie le contenu réel du fichier). */
export function checkMediaFile(file: File): string | null {
  if (IMAGE_TYPES.includes(file.type)) {
    return file.size > MAX_IMAGE_BYTES ? 'Une image ne doit pas dépasser 5 Mo.' : null;
  }
  if (VIDEO_TYPES.includes(file.type)) {
    return file.size > MAX_VIDEO_BYTES ? 'Une vidéo ne doit pas dépasser 20 Mo.' : null;
  }
  return 'Formats acceptés : JPEG, PNG, GIF, WebP (images) et MP4, WebM (vidéos).';
}

export function mediaTypeOfFile(file: File): AnnouncementMediaType {
  return file.type.startsWith('video/') ? 'VIDEO' : 'IMAGE';
}

/**
 * Annonces mises en avant dans le carrousel : épinglées, importantes ou urgentes.
 * Ordre : épinglées, puis urgentes, puis importantes, puis les plus récentes.
 */
export function featuredAnnouncements(list: Announcement[], max = 5): Announcement[] {
  const weight = (a: Announcement) =>
    (a.pinned ? 4 : 0) + (a.priority === 'URGENTE' ? 2 : a.priority === 'IMPORTANTE' ? 1 : 0);
  return list
    .filter(a => a.pinned || a.priority !== 'NORMALE')
    .sort((a, b) => weight(b) - weight(a) || (b.publishedAt ?? '').localeCompare(a.publishedAt ?? ''))
    .slice(0, max);
}

/** Extrait court pour les cartes et le carrousel. */
export function excerpt(text: string, max = 160): string {
  const clean = text.replace(/\s+/g, ' ').trim();
  return clean.length <= max ? clean : clean.slice(0, max - 1).trimEnd() + '…';
}
