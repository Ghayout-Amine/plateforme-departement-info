// PGDI2026-105 : Agent IA n°2 « décisionnel » (veille, contact, offres, PFE)

export interface AiStatus {
  configured: boolean;
  model: string;
  maxRequests: number;
  windowMinutes: number;
}

export interface ArticleSummaryRequest {
  link: string;
  title: string;
  summary?: string | null;
  source?: string | null;
}

export interface ArticleSummary {
  link: string;
  keyPoints: string[];
  whyItMatters: string;
  level: 'Débutant' | 'Intermédiaire' | 'Avancé' | null;
  tags: string[];
  model: string;
  cached: boolean;
  generatedAt: string;
}

export type ContactCategory =
  | 'INSCRIPTION' | 'SCOLARITE' | 'STAGES_PFE' | 'EMPLOI_DU_TEMPS'
  | 'PARTENARIAT' | 'TECHNIQUE' | 'INDESIRABLE' | 'AUTRE';

export type ContactPriority = 'HAUTE' | 'NORMALE' | 'BASSE';

export interface ContactReplySuggestion {
  messageId: number;
  category: ContactCategory;
  categoryLabel: string;
  priority: ContactPriority;
  summary: string;
  replySubject: string;
  replyDraft: string;
  model: string;
  cached: boolean;
  generatedAt: string;
}

export interface OfferAnalysisRequest {
  title: string;
  company?: string | null;
  location?: string | null;
  snippet?: string | null;
  url?: string | null;
  source?: string | null;
}

export interface OfferAnalysis {
  score: number;
  verdict: string;
  strengths: string[];
  gaps: string[];
  advice: string[];
  coverLetter: string;
  profileUsed: string[];
  model: string;
  cached: boolean;
  generatedAt: string;
}

export type StaffingRole = 'SUPERVISOR' | 'PRESIDENT' | 'EXAMINER' | 'RAPPORTEUR';

export interface TeacherPick {
  teacherId: number;
  name: string;
  specialty: string | null;
  role: StaffingRole;
  reason: string;
  supervisions: number;
  matchScore: number;
}

export interface StaffingRequest {
  defenseDate?: string | null;
  startTime?: string | null;
  endTime?: string | null;
}

export interface StaffingSuggestion {
  internshipId: number;
  supervisor: TeacherPick | null;
  supervisorAlreadyAssigned: boolean;
  jury: TeacherPick[];
  unavailable: { teacherId: number; name: string; reason: string }[];
  slotChecked: boolean;
  summary: string;
  warnings: string[];
  aiGenerated: boolean;
  model: string | null;
  generatedAt: string;
}

export const STAFFING_ROLE_LABELS: Record<StaffingRole, string> = {
  SUPERVISOR: 'Encadrant',
  PRESIDENT: 'Président',
  EXAMINER: 'Examinateur',
  RAPPORTEUR: 'Rapporteur',
};

export const PRIORITY_LABELS: Record<ContactPriority, string> = {
  HAUTE: 'Priorité haute',
  NORMALE: 'Priorité normale',
  BASSE: 'Priorité basse',
};
