import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Filiere, FiliereCreatePayload } from '../models/filiere.model';
import { ModuleCours, ModuleCoursCreatePayload } from '../models/module.model';
import { AcademicYear, AcademicYearRequest } from '../models/enrollment.model';

@Injectable({ providedIn: 'root' })
export class DepartmentAdminService {
  private readonly http = inject(HttpClient);
  getFilieres() { return this.http.get<Filiere[]>('/api/filieres'); }
  createFiliere(data: FiliereCreatePayload) { return this.http.post<Filiere>('/api/filieres', data); }
  updateFiliere(id: number, data: FiliereCreatePayload) { return this.http.put<Filiere>(`/api/filieres/${id}`, data); }
  deleteFiliere(id: number) { return this.http.delete<void>(`/api/filieres/${id}`); }
  getModules() { return this.http.get<ModuleCours[]>('/api/modules'); }
  createModule(data: ModuleCoursCreatePayload) { return this.http.post<ModuleCours>('/api/modules', data); }
  updateModule(id: number, data: ModuleCoursCreatePayload) { return this.http.put<ModuleCours>(`/api/modules/${id}`, data); }
  deleteModule(id: number) { return this.http.delete<void>(`/api/modules/${id}`); }
  getAcademicYears() { return this.http.get<AcademicYear[]>('/api/academic-years'); }
  createAcademicYear(data: AcademicYearRequest) { return this.http.post<AcademicYear>('/api/academic-years', data); }
  updateAcademicYear(id: number, data: AcademicYearRequest) { return this.http.put<AcademicYear>(`/api/academic-years/${id}`, data); }
  setCurrentYear(id: number) { return this.http.put<AcademicYear>(`/api/academic-years/${id}/current`, {}); }
  deleteAcademicYear(id: number) { return this.http.delete<void>(`/api/academic-years/${id}`); }
  exportStudents(academicYearId?: number | null, filiereId?: number | null) {
    let params = new HttpParams();
    if (academicYearId) params = params.set('academicYearId', academicYearId);
    if (filiereId) params = params.set('filiereId', filiereId);
    return this.http.get('/api/exports/students', { params, observe: 'response', responseType: 'blob' });
  }
  exportGrades(moduleId: number) { return this.http.get('/api/exports/grades', { params: { moduleId }, observe: 'response', responseType: 'blob' }); }
  exportAbsences(moduleId?: number | null, from?: string, to?: string) {
    let params = new HttpParams();
    if (moduleId) params = params.set('moduleId', moduleId);
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    return this.http.get('/api/exports/absences', { params, observe: 'response', responseType: 'blob' });
  }
}
