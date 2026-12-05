import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../services/auth.service';
import { InternshipService } from '../../../services/internship.service';
import { UiFeedbackService } from '../../../services/ui-feedback.service';
import { DefenseInfo } from '../../../components/defense-info/defense-info';
import {
  INTERNSHIP_STATUS_LABELS,
  INTERNSHIP_TYPE_LABELS,
  Internship,
} from '../../../models/internship.model';

// PGDI2026-100 (US59) : l'enseignant consulte ses PFE encadrés et les soutenances où il siège au jury.
@Component({
  selector: 'app-encadrements',
  imports: [DatePipe, RouterLink, DefenseInfo],
  templateUrl: './encadrements.html',
  styleUrl: './encadrements.css',
})
export class Encadrements implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly internshipService = inject(InternshipService);
  private readonly ui = inject(UiFeedbackService);

  readonly statusLabels = INTERNSHIP_STATUS_LABELS;
  readonly typeLabels = INTERNSHIP_TYPE_LABELS;

  readonly canView = computed(() => this.auth.currentRole() === 'ENSEIGNANT');
  readonly internships = signal<Internship[]>([]);
  readonly loading = signal(true);

  ngOnInit(): void {
    if (!this.canView()) {
      this.loading.set(false);
      return;
    }
    this.internshipService.getSupervised().subscribe({
      next: (list) => {
        this.internships.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.ui.error(err?.error?.message ?? 'Impossible de charger vos encadrements.');
      },
    });
  }
}
