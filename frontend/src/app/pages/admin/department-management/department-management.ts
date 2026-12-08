import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DepartmentAdminService } from '../../../services/department-admin.service';
import { TeacherService } from '../../../services/teacher.service';
import { UiFeedbackService } from '../../../services/ui-feedback.service';
import { Filiere, FiliereCreatePayload } from '../../../models/filiere.model';
import { ModuleCours, ModuleCoursCreatePayload } from '../../../models/module.model';
import { AcademicYear, AcademicYearRequest } from '../../../models/enrollment.model';
import { Teacher } from '../../../models/teacher.model';
import { HttpResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { downloadResponse } from '../../../utils/download-response';
import { httpErrorMessage } from '../../../utils/http-error-message';

type Tab = 'filieres' | 'modules' | 'annees' | 'exports';
@Component({
  selector: 'app-department-management', standalone: true, imports: [FormsModule],
  templateUrl: './department-management.html', styleUrl: './department-management.css'
})
export class DepartmentManagement implements OnInit {
  private readonly api = inject(DepartmentAdminService);
  private readonly teacherService = inject(TeacherService);
  private readonly ui = inject(UiFeedbackService);
  readonly tab = signal<Tab>('filieres');
  readonly loading = signal(false);
  readonly exporting = signal<string | null>(null);
  readonly filieres = signal<Filiere[]>([]);
  readonly modules = signal<ModuleCours[]>([]);
  readonly years = signal<AcademicYear[]>([]);
  readonly teachers = signal<Teacher[]>([]);
  readonly editFiliereId = signal<number | null>(null);
  readonly editModuleId = signal<number | null>(null);
  readonly editYearId = signal<number | null>(null);
  readonly filterFiliere = signal<number | null>(null);
  readonly filterYear = signal<number | null>(null);
  readonly exportModuleId = signal<number | null>(null);
  readonly absenceModuleId = signal<number | null>(null);
  readonly absenceFrom = signal('');
  readonly absenceTo = signal('');
  readonly filiereForm: FiliereCreatePayload = this.emptyFiliere();
  readonly moduleForm: ModuleCoursCreatePayload = this.emptyModule();
  readonly yearForm: AcademicYearRequest = this.emptyYear();

  ngOnInit(): void { this.loadAll(); this.teacherService.getAll(true).subscribe({ next: x => this.teachers.set(x), error: () => this.ui.error('Liste des enseignants indisponible.') }); }
  setTab(tab: Tab): void { this.tab.set(tab); }
  loadAll(): void {
    this.loading.set(true);
    let pending = 3;
    const done = () => { pending--; if (!pending) this.loading.set(false); };
    this.api.getFilieres().subscribe({ next: x => this.filieres.set(x), error: e => { this.report(e); done(); }, complete: done });
    this.api.getModules().subscribe({ next: x => this.modules.set(x), error: e => { this.report(e); done(); }, complete: done });
    this.api.getAcademicYears().subscribe({ next: x => this.years.set(x), error: e => { this.report(e); done(); }, complete: done });
  }

  saveFiliere(): void {
    const id = this.editFiliereId();
    const call = id ? this.api.updateFiliere(id, this.filiereForm) : this.api.createFiliere(this.filiereForm);
    call.subscribe({ next: () => { this.ui.success(id ? 'Filière modifiée.' : 'Filière créée.'); this.resetFiliere(); this.loadAll(); }, error: e => this.report(e) });
  }
  editFiliere(f: Filiere): void { this.editFiliereId.set(f.id); Object.assign(this.filiereForm, { code: f.code, nom: f.nom, niveau: f.niveau, description: f.description ?? '', responsableId: f.responsableId }); }
  async deleteFiliere(f: Filiere): Promise<void> { if (!await this.ui.confirm({title:'Supprimer la filière',message:`Supprimer ${f.code} ? Les filières liées à des données académiques sont protégées.`,confirmText:'Supprimer'})) return; this.api.deleteFiliere(f.id).subscribe({next:()=>{this.ui.success('Filière supprimée.');this.loadAll();},error:e=>this.report(e)}); }
  resetFiliere(): void { this.editFiliereId.set(null); Object.assign(this.filiereForm, this.emptyFiliere()); }

  saveModule(): void {
    const id = this.editModuleId();
    const payload = { ...this.moduleForm, filiereId: Number(this.moduleForm.filiereId), enseignantId: this.moduleForm.enseignantId ? Number(this.moduleForm.enseignantId) : undefined };
    const call = id ? this.api.updateModule(id, payload) : this.api.createModule(payload);
    call.subscribe({ next: () => { this.ui.success(id ? 'Module modifié.' : 'Module créé.'); this.resetModule(); this.loadAll(); }, error: e => this.report(e) });
  }
  editModule(m: ModuleCours): void { this.editModuleId.set(m.id); Object.assign(this.moduleForm, {code:m.code,nom:m.nom,semestre:m.semestre,volumeHoraire:m.volumeHoraire,filiereId:m.filiereId,enseignantId:m.enseignantId}); }
  async deleteModule(m: ModuleCours): Promise<void> { if (!await this.ui.confirm({title:'Supprimer le module',message:`Supprimer ${m.code} ? Un module utilisé par des notes, absences, examens ou ressources ne peut pas être supprimé.`,confirmText:'Supprimer'})) return; this.api.deleteModule(m.id).subscribe({next:()=>{this.ui.success('Module supprimé.');this.loadAll();},error:e=>this.report(e)}); }
  resetModule(): void { this.editModuleId.set(null); Object.assign(this.moduleForm, this.emptyModule()); }

  saveYear(): void {
    const id = this.editYearId(); const payload = { ...this.yearForm };
    const call = id ? this.api.updateAcademicYear(id, payload) : this.api.createAcademicYear(payload);
    call.subscribe({next:()=>{this.ui.success(id?'Année modifiée.':'Année créée.');this.resetYear();this.loadAll();},error:e=>this.report(e)});
  }
  editYear(y: AcademicYear): void { this.editYearId.set(y.id); Object.assign(this.yearForm,{label:y.label,startDate:y.startDate,endDate:y.endDate,current:y.current}); }
  setCurrent(y: AcademicYear): void { this.api.setCurrentYear(y.id).subscribe({next:()=>{this.ui.success(`${y.label} est maintenant l'année courante.`);this.loadAll();},error:e=>this.report(e)}); }
  async deleteYear(y: AcademicYear): Promise<void> { if (!await this.ui.confirm({title:'Supprimer l’année',message:`Supprimer ${y.label} ? Les années avec inscriptions sont protégées.`,confirmText:'Supprimer'})) return; this.api.deleteAcademicYear(y.id).subscribe({next:()=>{this.ui.success('Année supprimée.');this.loadAll();},error:e=>this.report(e)}); }
  resetYear(): void { this.editYearId.set(null); Object.assign(this.yearForm,this.emptyYear()); }

  exportStudents(): void { this.downloadCsv('students',this.api.exportStudents(this.filterYear(),this.filterFiliere()),'etudiants.csv'); }
  exportGrades(): void { const id=this.exportModuleId(); if(!id){this.ui.error('Sélectionnez un module pour exporter les notes.');return;} this.downloadCsv('grades',this.api.exportGrades(id),`notes-module-${id}.csv`); }
  exportAbsences(): void { this.downloadCsv('absences',this.api.exportAbsences(this.absenceModuleId(),this.absenceFrom(),this.absenceTo()),'absences.csv'); }
  private downloadCsv(key: string, request: Observable<HttpResponse<Blob>>, fallback: string): void {
    if (this.exporting()) return;
    this.exporting.set(key);
    request.subscribe({
      next: response => {
        this.exporting.set(null);
        if (downloadResponse(response, fallback)) this.ui.success('Export téléchargé.');
        else this.ui.error('Le fichier exporté est vide.');
      },
      error: error => { this.exporting.set(null); this.report(error); },
    });
  }
  private report(error: any): void { void httpErrorMessage(error, 'Opération impossible. Vérifiez les champs et les dépendances.').then(message => this.ui.error(message)); }
  private emptyFiliere(): FiliereCreatePayload { return {code:'',nom:'',niveau:'MASTER',description:''}; }
  private emptyModule(): ModuleCoursCreatePayload { return {code:'',nom:'',semestre:'S1',volumeHoraire:0,filiereId:0}; }
  private emptyYear(): AcademicYearRequest { return {label:'',startDate:'',endDate:'',current:false}; }
}
