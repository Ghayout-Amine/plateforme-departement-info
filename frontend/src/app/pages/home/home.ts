import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { StatsService } from '../../services/stats.service';
import { Stats } from '../../models/stats.model';
import { JobOfferService } from '../../services/job-offer.service';
import { AuthService } from '../../services/auth.service';
import { JobOffer } from '../../models/job-offer.model';
import { relativeDate } from '../stages/offres-externes/offres-externes.utils';

interface Actualite {
  date: string;
  titre: string;
  texte: string;
}

@Component({
  selector: 'app-home',
  imports: [RouterLink],
  templateUrl: './home.html',
  styleUrl: './home.css',
})
export class Home {
  private readonly statsService = inject(StatsService);
  private readonly jobOfferService = inject(JobOfferService);
  protected readonly auth = inject(AuthService);
  readonly relativeDate = relativeDate;

  // Chiffres réels lus dans la base via GET /api/stats ; null tant que la réponse n'est pas arrivée
  readonly stats = signal<Stats | null>(null);
  readonly statsError = signal(false);

  // PGDI2026-102 (US56) : aperçu public des dernières offres de stage IT (sans lien : connexion requise pour postuler)
  readonly offers = signal<JobOffer[]>([]);
  readonly offersLoading = signal(true);
  readonly offersError = signal(false);

  readonly actualites: Actualite[] = [
    {
      date: '19 oct. 2026',
      titre: 'Lancement de la plateforme PGDI',
      texte: 'Début du Sprint 1 : authentification, filières et modules.',
    },
    {
      date: '28 oct. 2026',
      titre: 'Connexion sécurisée disponible',
      texte: 'Les utilisateurs peuvent maintenant se connecter avec leur compte.',
    },
    {
      date: '2 nov. 2026',
      titre: 'Documentation de l’API en ligne',
      texte: 'L’API est documentée avec Swagger / OpenAPI.',
    },
  ];

  constructor() {
    this.statsService.getStats().subscribe({
      next: (data) => this.stats.set(data),
      error: () => this.statsError.set(true),
    });
    this.jobOfferService.preview(6).subscribe({
      next: (list) => {
        this.offers.set(list);
        this.offersLoading.set(false);
      },
      error: () => {
        this.offersError.set(true);
        this.offersLoading.set(false);
      },
    });
  }

  /** Les offres d'exemple (aucune clé d'API côté serveur) sont signalées comme telles. */
  isExample(offer: JobOffer): boolean {
    return offer.source === 'Exemple';
  }
}
