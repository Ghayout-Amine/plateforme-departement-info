import { Component, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../services/auth.service';
import { ResourceService } from '../../services/resource.service';
import { UiFeedbackService } from '../../services/ui-feedback.service';
import { LearningResource, RESOURCE_TYPES, ResourceModule, ResourceType, ResourceUpdate, resourceTypeLabel } from '../../models/resource.model';

@Component({
  selector: 'app-ressources',
  standalone: true,
  imports: [FormsModule, DatePipe],
  templateUrl: './ressources.html',
  styleUrl: './ressources.css'
})
export class Ressources implements OnInit {
  readonly auth = inject(AuthService);
  private readonly service = inject(ResourceService);
  private readonly feedback = inject(UiFeedbackService);
  readonly types = RESOURCE_TYPES;
  readonly modules = signal<ResourceModule[]>([]);
  readonly items = signal<LearningResource[]>([]);
  readonly loading = signal(true);
  readonly submitting = signal(false);
  readonly error = signal('');
  readonly editingId = signal<number | null>(null);
  readonly file = signal<File | null>(null);
  readonly fileInput = viewChild<ElementRef<HTMLInputElement>>('fileInput');
  moduleFilter: number | null = null;
  typeFilter: ResourceType | null = null;
  form = { title: '', description: '', type: 'COURSE' as ResourceType, moduleId: 0, published: true, externalUrl: '' };
  editForm: ResourceUpdate = { title: '', description: null, type: 'COURSE', published: true };

  get canManage(): boolean { return ['ADMIN', 'CHEF_DEPARTEMENT', 'ENSEIGNANT'].includes(this.auth.currentRole() ?? ''); }
  get isTeacher(): boolean { return this.auth.currentRole() === 'ENSEIGNANT'; }
  get needsFile(): boolean { return !['LINK', 'VIDEO'].includes(this.form.type); }

  ngOnInit(): void {
    this.service.getModules().subscribe({
      next: modules => { this.modules.set(modules); if (modules.length) this.form.moduleId = modules[0].id; },
      error: () => this.error.set('Impossible de charger les modules auxquels votre compte a accès.')
    });
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.list(this.moduleFilter, this.typeFilter).subscribe({
      next: items => { this.items.set(items); this.loading.set(false); },
      error: err => { this.error.set(err?.status === 403 ? 'Accès refusé.' : 'Impossible de charger les ressources.'); this.loading.set(false); }
    });
  }

  onFileChange(event: Event): void {
    const input = event.target as HTMLInputElement;
    const selected = input.files?.[0] ?? null;
    if (selected && selected.size > 5 * 1024 * 1024) {
      input.value = '';
      this.file.set(null);
      this.feedback.error('Le fichier ne doit pas dépasser 5 Mo.');
      return;
    }
    this.file.set(selected);
  }

  submit(): void {
    if (this.submitting()) return;
    const title = this.form.title.trim();
    if (!title || !this.form.moduleId || (this.needsFile && !this.file()) || (!this.needsFile && !this.form.externalUrl.trim())) {
      this.feedback.error('Renseignez le titre, le module et un fichier ou lien valide.');
      return;
    }
    this.submitting.set(true);
    this.service.create({ ...this.form, title, description: this.form.description.trim(), file: this.needsFile ? this.file() : null })
      .subscribe({
        next: () => {
          this.feedback.success('Ressource publiée.');
          this.form.title = '';
          this.form.description = '';
          this.form.externalUrl = '';
          this.file.set(null);
          const input = this.fileInput()?.nativeElement;
          if (input) input.value = '';
          this.submitting.set(false);
          this.load();
        },
        error: err => { this.feedback.error(err?.error?.message || 'Le dépôt de la ressource a échoué.'); this.submitting.set(false); }
      });
  }

  startEdit(item: LearningResource): void {
    this.editingId.set(item.id);
    this.editForm = { title: item.title, description: item.description, type: item.type, published: item.published };
  }

  saveEdit(item: LearningResource): void {
    this.service.update(item.id, this.editForm).subscribe({
      next: updated => { this.items.update(items => items.map(current => current.id === updated.id ? updated : current)); this.editingId.set(null); this.feedback.success('Ressource mise à jour.'); },
      error: err => this.feedback.error(err?.error?.message || 'La modification a échoué.')
    });
  }

  async remove(item: LearningResource): Promise<void> {
    const accepted = await this.feedback.confirm({
      title: 'Supprimer la ressource ?',
      message: item.fileName ? `« ${item.title} » et son fichier seront supprimés.` : `« ${item.title} » sera supprimée.`,
      confirmText: 'Supprimer',
      danger: true
    });
    if (!accepted) return;
    this.service.delete(item.id).subscribe({
      next: () => { this.items.update(items => items.filter(current => current.id !== item.id)); this.feedback.success('Ressource supprimée.'); },
      error: err => this.feedback.error(err?.error?.message || 'La suppression a échoué.')
    });
  }

  download(item: LearningResource): void {
    this.service.download(item.id).subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = item.fileName || `ressource-${item.id}`;
        anchor.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      },
      error: err => this.feedback.error(err?.error?.message || 'Le téléchargement a échoué.')
    });
  }

  label(type: ResourceType): string { return resourceTypeLabel(type); }
  formatBytes(size: number | null): string {
    if (size === null) return 'Lien externe';
    if (size < 1024) return `${size} o`;
    return size < 1024 * 1024 ? `${(size / 1024).toFixed(0)} Ko` : `${(size / (1024 * 1024)).toFixed(1)} Mo`;
  }
  trackById(_: number, item: LearningResource): number { return item.id; }
}
