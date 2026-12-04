import { TestBed } from '@angular/core/testing';
import { DefenseInfo } from './defense-info';
import { Defense } from '../../models/internship.model';

const base: Defense = {
  id: 1,
  internshipId: 5,
  defenseDate: '2026-12-20',
  startTime: '10:00:00',
  endTime: '11:00:00',
  mode: 'ONSITE',
  meetingLink: null,
  salleId: 3,
  salleName: 'Amphi A',
  finalScore: null,
  mention: null,
  status: 'PLANNED',
  jury: [
    { teacherId: 7, teacherName: 'Karim Alaoui', role: 'SUPERVISOR' },
    { teacherId: 8, teacherName: 'Sara Idrissi', role: 'PRESIDENT' },
  ],
};

function render(defense: Defense): HTMLElement {
  const fixture = TestBed.createComponent(DefenseInfo);
  fixture.componentRef.setInput('defense', defense);
  fixture.detectChanges();
  return fixture.nativeElement as HTMLElement;
}

describe('DefenseInfo (PGDI2026-100)', () => {
  it('affiche la date, la salle et le jury d’une soutenance planifiée', () => {
    const text = render(base).textContent ?? '';
    expect(text).toContain('Soutenance planifiée');
    expect(text).toContain('20/12/2026');
    expect(text).toContain('10:00');
    expect(text).toContain('Amphi A');
    expect(text).toContain('Président');
    expect(text).toContain('Sara Idrissi');
    expect(text).toContain('Encadrant');
  });

  it('affiche la note finale et la mention une fois soutenue', () => {
    const text = render({ ...base, status: 'DONE', finalScore: 15.5, mention: 'Bien' }).textContent ?? '';
    expect(text).toContain('Soutenu');
    expect(text).toContain('15.50 / 20');
    expect(text).toContain('Bien');
  });

  it('affiche le lien en mode en ligne et masque les détails si annulée', () => {
    const online = render({ ...base, mode: 'ONLINE', salleId: null, salleName: null, meetingLink: 'https://meet.test/x' });
    expect(online.textContent).toContain('https://meet.test/x');

    const cancelled = render({ ...base, status: 'CANCELLED' });
    expect(cancelled.textContent).toContain('Annulée');
    expect(cancelled.textContent).not.toContain('Amphi A');
  });
});
