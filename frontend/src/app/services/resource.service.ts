import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { LearningResource, ResourceModule, ResourceType, ResourceUpdate } from '../models/resource.model';

@Injectable({ providedIn: 'root' })
export class ResourceService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/ressources';

  getModules(): Observable<ResourceModule[]> {
    return this.http.get<ResourceModule[]>(`${this.apiUrl}/modules`);
  }

  list(moduleId: number | null, type: ResourceType | null): Observable<LearningResource[]> {
    let params = new HttpParams();
    if (moduleId !== null) params = params.set('moduleId', moduleId);
    if (type !== null) params = params.set('type', type);
    return this.http.get<LearningResource[]>(this.apiUrl, { params });
  }

  create(data: { title: string; description: string; type: ResourceType; moduleId: number; published: boolean; file: File | null; externalUrl: string }): Observable<LearningResource> {
    const form = new FormData();
    form.append('title', data.title);
    form.append('description', data.description);
    form.append('type', data.type);
    form.append('moduleId', String(data.moduleId));
    form.append('published', String(data.published));
    if (data.file) form.append('file', data.file);
    if (data.externalUrl.trim()) form.append('externalUrl', data.externalUrl.trim());
    return this.http.post<LearningResource>(this.apiUrl, form);
  }

  download(id: number): Observable<Blob> {
    return this.http.get(`${this.apiUrl}/${id}/download`, { responseType: 'blob' });
  }

  update(id: number, data: ResourceUpdate): Observable<LearningResource> {
    return this.http.put<LearningResource>(`${this.apiUrl}/${id}`, data);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
