import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Subject, debounceTime, distinctUntilChanged } from 'rxjs';
import { StudentService } from '../../../services/student.service';
import { UiFeedbackService } from '../../../services/ui-feedback.service';
import { Student } from '../../../models/student.model';
import { DepartmentAdminService } from '../../../services/department-admin.service';
import { AuthService } from '../../../services/auth.service';
import { downloadResponse } from '../../../utils/download-response';
import { httpErrorMessage } from '../../../utils/http-error-message';

@Component({
  selector: 'app-student-list',
  standalone: true,
  imports: [FormsModule, RouterLink],
  templateUrl: './student-list.html',
  styleUrl: './student-list.css'
})
export class StudentList implements OnInit {
  private readonly studentService = inject(StudentService);
  private readonly ui = inject(UiFeedbackService);
  private readonly departmentAdmin = inject(DepartmentAdminService);
  private readonly auth = inject(AuthService);
  private readonly search$ = new Subject<string>();

  readonly students = signal<Student[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly searchTerm = signal('');

  // Pagination (gérée par le backend)
  readonly page = signal(0);
  readonly size = 10;
  readonly totalElements = signal(0);
  readonly totalPages = signal(0);
  readonly exporting = signal(false);

  ngOnInit(): void {
    // On attend que l'utilisateur arrête de taper avant d'appeler l'API
    this.search$
      .pipe(debounceTime(300), distinctUntilChanged())
      .subscribe(() => {
        this.page.set(0);
        this.loadStudents();
      });

    this.loadStudents();
  }

  onSearch(term: string): void {
    this.searchTerm.set(term);
    this.search$.next(term);
  }

  loadStudents(): void {
    this.loading.set(true);
    this.error.set('');

    this.studentService.getPage(this.searchTerm(), this.page(), this.size).subscribe({
      next: data => {
        this.students.set(data.content);
        this.totalElements.set(data.page.totalElements);
        this.totalPages.set(data.page.totalPages);
        this.loading.set(false);
      },
      error: err => {
        console.error('Erreur de chargement des étudiants:', err);
        this.error.set(
          err.status === 401
            ? 'Votre session a expiré. Veuillez vous reconnecter.'
            : err.status === 403
              ? 'Vous ne disposez pas des droits nécessaires.'
              : 'Impossible de charger les étudiants. Vérifiez le serveur.'
        );
        this.loading.set(false);
      }
    });
  }

  goToPage(page: number): void {
    if (page < 0 || page >= this.totalPages()) return;
    this.page.set(page);
    this.loadStudents();
  }

  async deleteStudent(student: Student): Promise<void> {
    const confirmed = await this.ui.confirm({
      title: 'Supprimer l’étudiant',
      message: `Voulez-vous vraiment supprimer ${student.firstName} ${student.lastName} ? Son compte utilisateur sera aussi supprimé.`,
      confirmText: 'Supprimer'
    });

    if (!confirmed) return;

    this.studentService.delete(student.id).subscribe({
      next: () => {
        // Si on supprime le dernier étudiant de la page, on revient à la page précédente
        if (this.students().length === 1 && this.page() > 0) {
          this.page.update(p => p - 1);
        }
        this.loadStudents();
        this.ui.success('Étudiant supprimé.');
      },
      error: err => {
        console.error('Erreur de suppression:', err);
        this.ui.error('La suppression a échoué.');
      }
    });
  }

  getInitials(student: Student): string {
    return `${student.firstName?.charAt(0) ?? ''}${student.lastName?.charAt(0) ?? ''}`.toUpperCase();
  }

  genderLabel(student: Student): string {
    return student.gender === 'FEMALE' ? 'Femme' : student.gender === 'MALE' ? 'Homme' : '—';
  }

  exportCsv(): void {
    if (!this.canExportCsv() || this.exporting()) return;
    this.exporting.set(true);
    this.departmentAdmin.exportStudents().subscribe({
      next: response => {
        this.exporting.set(false);
        if (downloadResponse(response, 'etudiants.csv')) this.ui.success('Liste des étudiants exportée.');
        else this.ui.error('Le fichier des étudiants est vide.');
      },
      error: err => {
        this.exporting.set(false);
        void httpErrorMessage(err, 'Export des étudiants impossible.').then(message => this.ui.error(message));
      },
    });
  }

  canExportCsv(): boolean {
    return this.auth.currentRole() === 'ADMIN' || this.auth.currentRole() === 'CHEF_DEPARTEMENT';
  }
}
