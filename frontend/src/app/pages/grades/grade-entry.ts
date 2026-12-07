import { Component, OnInit, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { GradeService } from '../../services/grade.service';
import { AuthService } from '../../services/auth.service';
import { Grade, GradeCreate, GradeType, ReleveNotes } from '../../models/grade.model';
import { DepartmentAdminService } from '../../services/department-admin.service';
import { ModuleCours } from '../../models/module.model';
import { downloadResponse } from '../../utils/download-response';
import { httpErrorMessage } from '../../utils/http-error-message';

@Component({
  selector: 'app-grade-entry',
  standalone: true,
  imports: [FormsModule, DecimalPipe],
  templateUrl: './grade-entry.html',
  styleUrl: './grade-entry.css'
})
export class GradeEntry implements OnInit {
  private readonly gradeService = inject(GradeService);
  readonly auth = inject(AuthService);
  private readonly departmentAdmin = inject(DepartmentAdminService);

  readonly loading = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly createdGrade = signal<Grade | null>(null);
  readonly myGrades = signal<Grade[]>([]);
  readonly myGradesLoaded = signal(false);

  // PGDI2026-90 : Relevé de notes semestriel
  readonly releve = signal<ReleveNotes | null>(null);
  readonly releveLoading = signal(false);
  readonly downloadingPdf = signal(false);
  readonly exportModules = signal<ModuleCours[]>([]);
  readonly exportModuleId = signal<number | null>(null);
  readonly exportingCsv = signal(false);
  readonly releveError = signal('');
  selectedSemester = 'S3';
  readonly semesters = ['S1', 'S2', 'S3', 'S4', 'S5', 'S6'];

  ngOnInit(): void {
    if (this.auth.currentRole() === 'ETUDIANT') {
      this.loadMyGrades();
      this.loadMyReleve();
    }
    if (this.canExportGrades()) {
      this.departmentAdmin.getModules().subscribe({
        next: modules => this.exportModules.set(modules),
        error: () => this.error.set('La liste des modules est indisponible.'),
      });
    }
  }

  readonly types: GradeType[] = [
    'CONTROLE_CONTINU',
    'EXAMEN_FINAL',
    'TP',
    'RATTRAPAGE'
  ];

  form: GradeCreate = {
    studentId: 0,
    moduleId: 0,
    score: 0,
    type: 'CONTROLE_CONTINU',
    coefficient: 1,
    sessionDate: new Date().toISOString().slice(0, 10)
  };

  save(): void {
    this.error.set('');
    this.success.set('');

    if (this.form.studentId <= 0 || this.form.moduleId <= 0) {
      this.error.set('Veuillez saisir un etudiant et un module valides.');
      return;
    }

    if (this.form.score < 0 || this.form.score > 20 ||
        this.form.coefficient <= 0 || this.form.coefficient > 999.99) {
      this.error.set('Note ou coefficient invalide.');
      return;
    }

    this.loading.set(true);
    this.createdGrade.set(null);

    this.gradeService.create(this.form).subscribe({
      next: grade => {
        this.createdGrade.set(grade);
        this.success.set('Note enregistree en brouillon.');
        this.loading.set(false);
      },
      error: err => {
        this.error.set(
          err.status === 403
            ? 'Acces refuse : vous ne gerez pas ce module.'
            : 'Impossible d enregistrer la note.'
        );
        this.loading.set(false);
      }
    });
  }

  publish(): void {
    const grade = this.createdGrade();
    if (!grade || this.loading()) return;

    this.error.set('');
    this.success.set('');
    this.loading.set(true);

    this.gradeService.publish(grade.id).subscribe({
      next: updated => {
        this.createdGrade.set(updated);
        this.success.set('Note publiee avec succes.');
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Impossible de publier cette note.');
        this.loading.set(false);
      }
    });
  }

  loadMyGrades(): void {
    if (this.loading()) return;

    this.error.set('');
    this.loading.set(true);

    this.gradeService.getMyGrades().subscribe({
      next: grades => {
        this.myGrades.set(grades);
        this.myGradesLoaded.set(true);
        this.loading.set(false);
      },
      error: err => {
        this.error.set(
          err.status === 401
            ? 'Session expiree. Veuillez vous reconnecter.'
            : err.status === 403
              ? 'Acces refuse.'
              : 'Impossible de charger vos notes.'
        );
        this.loading.set(false);
      }
    });
  }

  loadMyReleve(): void {
    this.releveError.set('');
    this.releve.set(null);
    this.releveLoading.set(true);

    this.gradeService.getMyReleve(this.selectedSemester).subscribe({
      next: data => {
        this.releve.set(data);
        this.releveLoading.set(false);
      },
      error: err => {
        this.releveError.set(
          err?.error?.message || 'Releve indisponible pour ce semestre.'
        );
        this.releveLoading.set(false);
      }
    });
  }

  statusLabel(status: string): string {
    switch (status) {
      case 'VALIDE':
        return 'Validé';
      case 'VALIDE_PAR_COMPENSATION':
        return 'Validé par compensation';
      case 'NON_VALIDE':
        return 'Non validé';
      default:
        return status;
    }
  }

  printReleve(): void {
    window.print();
  }

  downloadPdf(): void {
    if (this.downloadingPdf()) return;
    this.releveError.set('');
    this.downloadingPdf.set(true);
    const sem = this.selectedSemester;

    this.gradeService.downloadMyRelevePdf(sem).subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `Releve_Notes_${sem}.pdf`;
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        setTimeout(() => URL.revokeObjectURL(url), 10_000);
        this.downloadingPdf.set(false);
      },
      error: () => {
        this.releveError.set('Impossible de telecharger le releve PDF.');
        this.downloadingPdf.set(false);
      }
    });
  }

  canExportGrades(): boolean {
    const role = this.auth.currentRole();
    return role === 'ADMIN' || role === 'CHEF_DEPARTEMENT';
  }

  exportGradesCsv(): void {
    const moduleId = this.exportModuleId();
    if (!this.canExportGrades() || this.exportingCsv()) return;
    if (!moduleId) { this.error.set('Sélectionnez un module pour exporter les notes.'); return; }
    this.error.set('');
    this.exportingCsv.set(true);
    this.departmentAdmin.exportGrades(moduleId).subscribe({
      next: response => {
        this.exportingCsv.set(false);
        if (downloadResponse(response, `notes-module-${moduleId}.csv`)) this.success.set('Notes du module exportées.');
        else this.error.set('Le fichier de notes est vide.');
      },
      error: err => {
        this.exportingCsv.set(false);
        void httpErrorMessage(err, 'Export des notes impossible.').then(message => this.error.set(message));
      },
    });
  }
}
