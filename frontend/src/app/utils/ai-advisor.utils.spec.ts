import { StaffingSuggestion, TeacherPick } from '../models/ai-advisor.model';
import { juryToPlan, knownTeacherIds, scoreTone, slotFromPlan, wordCount } from './ai-advisor.utils';
import { aiDone, aiFailed, aiLoading, withoutKey } from './ai-state';

const pick = (teacherId: number, role: TeacherPick['role']): TeacherPick =>
  ({ teacherId, role, name: 'T' + teacherId, specialty: null, reason: '', supervisions: 0, matchScore: 0 });

describe('PGDI2026-105 : utilitaires de l’agent IA', () => {
  it('jauge de compatibilité', () => {
    expect(scoreTone(85)).toBe('high');
    expect(scoreTone(70)).toBe('high');
    expect(scoreTone(50)).toBe('mid');
    expect(scoreTone(10)).toBe('low');
  });

  it('compte les mots d’un brouillon', () => {
    expect(wordCount('  Madame,   Monsieur,\nJe vous écris ')).toBe(5);
    expect(wordCount(null)).toBe(0);
  });

  it('convertit le jury proposé en champs du formulaire de soutenance', () => {
    expect(juryToPlan([pick(4, 'EXAMINER'), pick(2, 'PRESIDENT')])).toEqual({ president: 2, examiner: 4, rapporteur: null });
    expect(juryToPlan([pick(2, 'PRESIDENT'), pick(4, 'EXAMINER'), pick(5, 'RAPPORTEUR')]).rapporteur).toBe(5);
  });

  it('n’envoie un créneau que s’il est complet et cohérent', () => {
    expect(slotFromPlan({ defenseDate: '2026-12-15', startTime: '09:00', endTime: '10:30' }))
      .toEqual({ defenseDate: '2026-12-15', startTime: '09:00', endTime: '10:30' });
    expect(slotFromPlan({ defenseDate: '2026-12-15', startTime: '11:00', endTime: '10:30' })).toBeNull();
    expect(slotFromPlan({ defenseDate: '', startTime: '09:00', endTime: '10:30' })).toBeNull();
  });

  it('vérifie que les enseignants proposés sont dans la liste de la page', () => {
    const suggestion = { supervisor: pick(1, 'SUPERVISOR'), jury: [pick(2, 'PRESIDENT')] } as StaffingSuggestion;
    expect(knownTeacherIds(suggestion, [1, 2, 3])).toBe(true);
    expect(knownTeacherIds(suggestion, [2, 3])).toBe(false);
  });

  it('états de demande IA', () => {
    expect(aiLoading()).toEqual({ loading: true, error: null, data: null });
    expect(aiDone(3).data).toBe(3);
    expect(aiFailed('x').error).toBe('x');
    expect(withoutKey({ '1': 'a', '2': 'b' }, 1)).toEqual({ '2': 'b' });
  });
});
