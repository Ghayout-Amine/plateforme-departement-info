import { Component, input } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { DEFENSE_STATUS_LABELS, Defense, JURY_ROLE_LABELS } from '../../models/internship.model';

// PGDI2026-100 : bloc d'affichage d'une soutenance (date, lieu, jury, note), partagé entre
// l'étudiant, l'encadrant et le département.
@Component({
  selector: 'app-defense-info',
  imports: [DatePipe, DecimalPipe],
  templateUrl: './defense-info.html',
  styleUrl: './defense-info.css',
})
export class DefenseInfo {
  readonly defense = input.required<Defense>();

  readonly statusLabels = DEFENSE_STATUS_LABELS;
  readonly roleLabels = JURY_ROLE_LABELS;

  /** "10:00:00" -> "10:00" */
  hhmm(value: string | null): string {
    return value ? value.slice(0, 5) : '';
  }
}
