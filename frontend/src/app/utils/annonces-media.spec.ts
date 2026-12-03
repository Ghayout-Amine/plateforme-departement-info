import { Announcement } from '../models/actualite.model';
import {
  checkMediaFile,
  guessMediaType,
  excerpt,
  featuredAnnouncements,
  isHttpUrl,
  mediaKind,
  youtubeId
} from './annonces-media';

const annonce = (id: number, extra: Partial<Announcement> = {}): Announcement => ({
  id,
  title: `Annonce ${id}`,
  content: 'Contenu',
  priority: 'NORMALE',
  pinned: false,
  publishedAt: `2026-12-0${id}T09:00:00`,
  ...extra
});

describe('annonces-media (PGDI2026-99)', () => {
  it('extrait l’identifiant des différents liens YouTube', () => {
    expect(youtubeId('https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10')).toBe('dQw4w9WgXcQ');
    expect(youtubeId('https://youtu.be/dQw4w9WgXcQ')).toBe('dQw4w9WgXcQ');
    expect(youtubeId('https://youtube.com/shorts/dQw4w9WgXcQ')).toBe('dQw4w9WgXcQ');
    expect(youtubeId('https://www.youtube.com/embed/dQw4w9WgXcQ')).toBe('dQw4w9WgXcQ');
    expect(youtubeId('https://evil.com/watch?v=dQw4w9WgXcQ')).toBeNull();
    expect(youtubeId('https://www.youtube.com/watch?v=<script>')).toBeNull();
    expect(youtubeId('pas un lien')).toBeNull();
  });

  it('choisit le bon affichage selon le type et le lien', () => {
    expect(mediaKind({ mediaType: 'IMAGE', mediaUrl: '/api/actualites/media/a.gif' })).toBe('image');
    expect(mediaKind({ mediaType: 'VIDEO', mediaUrl: '/api/actualites/media/a.mp4' })).toBe('video');
    expect(mediaKind({ mediaType: 'VIDEO', mediaUrl: 'https://youtu.be/dQw4w9WgXcQ' })).toBe('youtube');
    expect(mediaKind({ mediaType: null, mediaUrl: null })).toBeNull();
  });

  it('n’accepte que les liens http et https', () => {
    expect(isHttpUrl('https://exemple.ma/affiche.png')).toBe(true);
    expect(isHttpUrl(' http://exemple.ma/video.mp4 ')).toBe(true);
    expect(isHttpUrl('javascript:alert(1)')).toBe(false);
    expect(isHttpUrl('data:image/png;base64,AAAA')).toBe(false);
    expect(isHttpUrl('https://exemple.ma/mon fichier.png')).toBe(false);
    expect(isHttpUrl('')).toBe(false);
  });

  it('devine le type du média à partir du lien', () => {
    expect(guessMediaType('https://youtu.be/dQw4w9WgXcQ')).toBe('VIDEO');
    expect(guessMediaType('https://exemple.ma/clip.MP4?x=1')).toBe('VIDEO');
    expect(guessMediaType('https://exemple.ma/anim.gif')).toBe('IMAGE');
    expect(guessMediaType('https://exemple.ma/page')).toBeNull();
  });

  it('vérifie le format et la taille avant l’envoi', () => {
    const file = (type: string, size: number) => {
      const f = new File(['x'], 'media', { type });
      Object.defineProperty(f, 'size', { value: size });
      return f;
    };
    expect(checkMediaFile(file('image/gif', 1024))).toBeNull();
    expect(checkMediaFile(file('video/mp4', 15 * 1024 * 1024))).toBeNull();
    expect(checkMediaFile(file('image/png', 6 * 1024 * 1024))).toContain('5 Mo');
    expect(checkMediaFile(file('video/webm', 21 * 1024 * 1024))).toContain('20 Mo');
    expect(checkMediaFile(file('image/svg+xml', 100))).toContain('Formats acceptés');
  });

  it('met à la une les annonces épinglées puis urgentes puis importantes', () => {
    const list = [
      annonce(1),
      annonce(2, { priority: 'IMPORTANTE' }),
      annonce(3, { priority: 'URGENTE' }),
      annonce(4, { pinned: true })
    ];
    expect(featuredAnnouncements(list).map(a => a.id)).toEqual([4, 3, 2]);
    expect(featuredAnnouncements(list, 1).map(a => a.id)).toEqual([4]);
    expect(featuredAnnouncements([annonce(1)])).toEqual([]);
  });

  it('coupe les textes longs proprement', () => {
    expect(excerpt('court')).toBe('court');
    const long = excerpt('mot '.repeat(100), 20);
    expect(long.length).toBeLessThanOrEqual(20);
    expect(long.endsWith('…')).toBe(true);
  });
});
