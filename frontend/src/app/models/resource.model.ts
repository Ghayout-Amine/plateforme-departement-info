import { ModuleCours } from './module.model';

export type ResourceType = 'COURSE' | 'TD' | 'TP' | 'EXAM_ARCHIVE' | 'VIDEO' | 'LINK' | 'OTHER';

export interface LearningResource {
  id: number;
  title: string;
  description: string | null;
  type: ResourceType;
  moduleId: number;
  moduleCode: string;
  moduleName: string;
  fileName: string | null;
  mimeType: string | null;
  fileSize: number | null;
  externalUrl: string | null;
  published: boolean;
  manageable: boolean;
  authorName: string;
  createdAt: string;
}

export type ResourceUpdate = Pick<LearningResource, 'title' | 'description' | 'type' | 'published'>;
export type ResourceModule = ModuleCours;

export const RESOURCE_TYPES: ResourceType[] = ['COURSE', 'TD', 'TP', 'EXAM_ARCHIVE', 'VIDEO', 'LINK', 'OTHER'];

export const resourceTypeLabel = (type: ResourceType): string => ({
  COURSE: 'Cours', TD: 'TD', TP: 'TP', EXAM_ARCHIVE: 'Archive d’examen',
  VIDEO: 'Vidéo', LINK: 'Lien', OTHER: 'Autre'
})[type];
