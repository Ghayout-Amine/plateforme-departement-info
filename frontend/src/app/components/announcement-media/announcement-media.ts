import { Component, computed, inject, input, signal } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { Announcement } from '../../models/actualite.model';
import { mediaKind, youtubeId } from '../../utils/annonces-media';

// PGDI2026-99 : affiche l'image, le GIF ou la vidéo d'une annonce.
// mode "full" : vidéo avec contrôles, YouTube intégré ; mode "banner" (carrousel) : vidéo muette en boucle,
// miniature pour YouTube (pas d'iframe dans une bannière qui défile).
@Component({
  selector: 'app-announcement-media',
  standalone: true,
  templateUrl: './announcement-media.html',
  styleUrl: './announcement-media.css'
})
export class AnnouncementMedia {
  private readonly sanitizer = inject(DomSanitizer);

  readonly announcement = input.required<Announcement>();
  readonly mode = input<'full' | 'banner'>('full');

  readonly broken = signal(false);

  readonly kind = computed(() => mediaKind(this.announcement()));
  readonly url = computed(() => this.announcement().mediaUrl ?? '');
  readonly ytId = computed(() => youtubeId(this.announcement().mediaUrl));

  // L'URL d'intégration est construite ici à partir d'un identifiant vérifié (11 caractères [A-Za-z0-9_-]),
  // jamais copiée depuis la saisie : c'est ce qui rend bypassSecurityTrustResourceUrl sûr.
  readonly embedUrl = computed<SafeResourceUrl | null>(() => {
    const id = this.ytId();
    return id ? this.sanitizer.bypassSecurityTrustResourceUrl(`https://www.youtube-nocookie.com/embed/${id}`) : null;
  });

  readonly thumbnail = computed(() => {
    const id = this.ytId();
    return id ? `https://i.ytimg.com/vi/${id}/hqdefault.jpg` : '';
  });

  onError(): void {
    this.broken.set(true);
  }
}
