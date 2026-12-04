// PGDI2026-80 (US66/US21) : stages / PFE et conventions
export type InternshipType = 'INTERNSHIP' | 'PFE';

export type InternshipStatus =
  | 'PENDING_VALIDATION'
  | 'VALIDATED'
  | 'REJECTED'
  | 'IN_PROGRESS'
  | 'COMPLETED'
  | 'CANCELLED';

export interface Internship {
  id: number;
  subject: string;
  internshipType: InternshipType;
  companyName: string;
  companyCity: string | null;
  companyCountry: string | null;
  startDate: string;
  endDate: string;
  status: InternshipStatus;
  companyTutorName: string | null;
  companyTutorEmail: string | null;
  companyTutorPhone: string | null;
  declaredAt: string;
  validationComment: string | null;
  validatedAt: string | null;
  studentId: number;
  studentName: string;
  studentNumber: string;
  supervisorId: number | null;
  supervisorName: string | null;
  defense: Defense | null;
}

export interface InternshipRequest {
  subject: string;
  internshipType: InternshipType;
  companyName: string;
  companyCity?: string;
  companyCountry?: string;
  startDate: string;
  endDate: string;
  companyTutorName?: string;
  companyTutorEmail?: string;
  companyTutorPhone?: string;
}

export interface InternshipValidation {
  approved: boolean;
  comment?: string;
}

export const INTERNSHIP_TYPE_LABELS: Record<InternshipType, string> = {
  INTERNSHIP: 'Stage',
  PFE: 'PFE',
};

export const INTERNSHIP_STATUS_LABELS: Record<InternshipStatus, string> = {
  PENDING_VALIDATION: 'En attente de validation',
  VALIDATED: 'Convention validée',
  REJECTED: 'Convention refusée',
  IN_PROGRESS: 'En cours',
  COMPLETED: 'Terminé',
  CANCELLED: 'Annulé',
};

// PGDI2026-100 (US58/US59) : soutenance d'un PFE, jury et note finale
export type DefenseStatus = 'PLANNED' | 'DONE' | 'POSTPONED' | 'CANCELLED';
export type DefenseMode = 'ONSITE' | 'ONLINE';
export type JuryRole = 'PRESIDENT' | 'EXAMINER' | 'SUPERVISOR' | 'RAPPORTEUR';

export interface JuryMember {
  teacherId: number;
  teacherName: string;
  role: JuryRole;
}

export interface Defense {
  id: number;
  internshipId: number;
  defenseDate: string;
  startTime: string;
  endTime: string | null;
  mode: DefenseMode;
  meetingLink: string | null;
  salleId: number | null;
  salleName: string | null;
  finalScore: number | null;
  mention: string | null;
  status: DefenseStatus;
  jury: JuryMember[];
}

export interface DefenseRequest {
  defenseDate: string;
  startTime: string;
  endTime: string;
  mode: DefenseMode;
  salleId?: number | null;
  meetingLink?: string;
  jury: { teacherId: number; role: JuryRole }[];
}

export const DEFENSE_STATUS_LABELS: Record<DefenseStatus, string> = {
  PLANNED: 'Soutenance planifiée',
  DONE: 'Soutenu',
  POSTPONED: 'Reportée',
  CANCELLED: 'Annulée',
};

export const JURY_ROLE_LABELS: Record<JuryRole, string> = {
  PRESIDENT: 'Président',
  EXAMINER: 'Examinateur',
  SUPERVISOR: 'Encadrant',
  RAPPORTEUR: 'Rapporteur',
};
