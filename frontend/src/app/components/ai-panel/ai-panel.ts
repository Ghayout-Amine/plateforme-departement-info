import { Component, input, output } from '@angular/core';

/**
 * PGDI2026-105 : cadre commun des réponses de l'agent IA (chargement, erreur avec « Réessayer »,
 * contenu projeté, mention « généré par IA — à vérifier »). Utilisé sur les 4 pages concernées.
 */
@Component({
  selector: 'app-ai-panel',
  templateUrl: './ai-panel.html',
  styleUrl: './ai-panel.css',
})
export class AiPanel {
  readonly heading = input('Analyse IA');
  readonly loading = input(false);
  readonly error = input<string | null>(null);
  readonly model = input<string | null>(null);
  readonly cached = input(false);
  readonly loadingText = input('L’IA analyse les informations…');
  readonly compact = input(false);

  readonly retry = output<void>();
  readonly closed = output<void>();
}
