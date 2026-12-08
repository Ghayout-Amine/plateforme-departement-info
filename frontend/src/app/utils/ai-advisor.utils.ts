import { StaffingSuggestion, TeacherPick } from '../models/ai-advisor.model';

// PGDI2026-105 : fonctions pures de l'agent IA côté interface (testées sans navigateur)

/** Couleur de la jauge de compatibilité. */
export function scoreTone(score: number): 'high' | 'mid' | 'low' {
  if (score >= 70) return 'high';
  if (score >= 45) return 'mid';
  return 'low';
}

/** Nombre de mots d'un texte (pour indiquer la longueur d'un brouillon ou d'une lettre). */
export function wordCount(text: string | null | undefined): number {
  return (text ?? '').trim().split(/\s+/).filter(Boolean).length;
}

/** Jury proposé → valeurs du formulaire de planification (président, examinateur, rapporteur). */
export function juryToPlan(jury: TeacherPick[]): { president: number | null; examiner: number | null; rapporteur: number | null } {
  const byRole = (role: TeacherPick['role']) => jury.find(p => p.role === role)?.teacherId ?? null;
  return { president: byRole('PRESIDENT'), examiner: byRole('EXAMINER'), rapporteur: byRole('RAPPORTEUR') };
}

/** Créneau du formulaire de soutenance, seulement s'il est complet et cohérent (sinon pas de contrôle des conflits). */
export function slotFromPlan(plan: { defenseDate: string; startTime: string; endTime: string }):
  { defenseDate: string; startTime: string; endTime: string } | null {
  if (!plan.defenseDate || !plan.startTime || !plan.endTime || plan.endTime <= plan.startTime) return null;
  return { defenseDate: plan.defenseDate, startTime: plan.startTime, endTime: plan.endTime };
}

/** Un enseignant proposé n'est utilisable que s'il figure dans la liste chargée par la page. */
export function knownTeacherIds(suggestion: StaffingSuggestion, teacherIds: number[]): boolean {
  const ids = new Set(teacherIds);
  const picks = [...(suggestion.supervisor ? [suggestion.supervisor] : []), ...suggestion.jury];
  return picks.every(p => ids.has(p.teacherId));
}

/** Messagerie utilisée pour répondre à un message de contact. */
export type ReplyTarget = 'gmail' | 'outlook' | 'mailto';

/** Lien de rédaction pré-rempli (destinataire, objet, corps) pour Gmail, Outlook web ou le logiciel de l'ordinateur. */
export function replyComposeUrl(target: ReplyTarget, to: string, subject: string, body: string): string {
  const enc = encodeURIComponent;
  if (target === 'gmail') {
    return `https://mail.google.com/mail/?view=cm&fs=1&to=${enc(to)}&su=${enc(subject)}&body=${enc(body)}`;
  }
  if (target === 'outlook') {
    return `https://outlook.office.com/mail/deeplink/compose?to=${enc(to)}&subject=${enc(subject)}&body=${enc(body)}`;
  }
  return `mailto:${to}?subject=${enc(subject)}&body=${enc(body)}`;
}
