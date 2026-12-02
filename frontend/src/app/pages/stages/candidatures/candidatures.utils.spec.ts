import { ApplicationStatus, ApplicationTracking } from '../../../models/application-tracking.model';
import { JobOffer } from '../../../models/job-offer.model';
import {
  countByStatus,
  dueLabel,
  filterTrackings,
  frDate,
  indexByUrl,
  isApplied,
  responseRate,
  toTrackingRequest,
  upcomingSteps,
} from './candidatures.utils';

let nextId = 1;
const tracking = (p: Partial<ApplicationTracking>): ApplicationTracking => ({
  id: p.id ?? nextId++, title: p.title ?? 'Stage', company: p.company ?? 'Acme', location: p.location ?? null,
  url: p.url ?? null, source: p.source ?? 'Jooble', externalId: null, snippet: null, postedDate: null,
  status: p.status ?? 'TO_REVIEW', appliedAt: p.appliedAt ?? null, nextStepAt: p.nextStepAt ?? null,
  notes: p.notes ?? null, createdAt: '2026-11-20T10:00:00', updatedAt: '2026-11-20T10:00:00',
});

describe('PGDI2026-102 : suivi des candidatures', () => {
  const list = [
    tracking({ title: 'Stage Développeur Java', status: 'TO_REVIEW', url: 'https://x/1' }),
    tracking({ title: 'Stage Data', company: 'Beta', status: 'SENT', nextStepAt: '2026-12-05', notes: 'relancer le RH' }),
    tracking({ title: 'Stage DevOps', status: 'INTERVIEW', nextStepAt: '2026-12-02' }),
    tracking({ title: 'Stage Mobile', status: 'REJECTED', nextStepAt: '2026-12-03' }),
    tracking({ title: 'Stage Web', status: 'SENT', nextStepAt: '2026-11-25' }),
  ];

  it('« À voir » est le seul état avant la candidature', () => {
    expect(isApplied('TO_REVIEW')).toBe(false);
    (['SENT', 'INTERVIEW', 'OFFER_RECEIVED', 'ACCEPTED', 'REJECTED', 'WITHDRAWN'] as ApplicationStatus[])
      .forEach((s) => expect(isApplied(s)).toBe(true));
  });

  it('compte chaque état, y compris ceux à zéro', () => {
    const counts = countByStatus(list);
    expect(counts).toEqual({ TO_REVIEW: 1, SENT: 2, INTERVIEW: 1, OFFER_RECEIVED: 0, ACCEPTED: 0, REJECTED: 1, WITHDRAWN: 0 });
  });

  it('filtre par état, par « en cours » et par texte (accents ignorés, notes comprises)', () => {
    expect(filterTrackings(list, 'SENT').length).toBe(2);
    expect(filterTrackings(list, 'ACTIVE').map((t) => t.title)).not.toContain('Stage Mobile');
    expect(filterTrackings(list, 'ALL', 'developpeur').length).toBe(1);
    expect(filterTrackings(list, 'ALL', 'RELANCER').map((t) => t.title)).toEqual(['Stage Data']);
  });

  it('prochaines étapes : à venir, non clôturées, la plus proche d’abord', () => {
    expect(upcomingSteps(list, '2026-12-01').map((t) => t.title)).toEqual(['Stage DevOps', 'Stage Data']);
  });

  it('libellés d’échéance', () => {
    expect(dueLabel('2026-12-01', '2026-12-01')).toBe("aujourd'hui");
    expect(dueLabel('2026-12-02', '2026-12-01')).toBe('demain');
    expect(dueLabel('2026-12-08', '2026-12-01')).toBe('dans 7 jours');
    expect(dueLabel('2026-11-29', '2026-12-01')).toBe('en retard de 2 jours');
    expect(dueLabel(null, '2026-12-01')).toBe('');
  });

  it('taux de réponse sur les candidatures envoyées (abandons exclus)', () => {
    expect(responseRate(countByStatus(list))).toBe(50); // 2 réponses (entretien, refus) / 4 envoyées
    expect(responseRate(countByStatus([tracking({ status: 'TO_REVIEW' })]))).toBeNull();
  });

  it('copie les données de l’offre externe dans la requête', () => {
    const offer: JobOffer = {
      id: 'jooble-42', title: 'Stage PFE Angular', company: '', location: 'Oujda', url: 'https://jooble.org/42',
      snippet: 'x'.repeat(1500), source: 'Jooble', postedDate: '2026-11-28',
    };
    const req = toTrackingRequest(offer, 'SENT');
    expect(req).toEqual(expect.objectContaining({
      title: 'Stage PFE Angular', company: null, location: 'Oujda', url: 'https://jooble.org/42',
      source: 'Jooble', externalId: 'jooble-42', postedDate: '2026-11-28', status: 'SENT',
    }));
    expect(req.snippet?.length).toBe(1000);
    expect(toTrackingRequest({ ...offer, postedDate: '' }).postedDate).toBeNull();
    expect(toTrackingRequest(offer).status).toBe('TO_REVIEW');
  });

  it('indexe par URL et formate les dates', () => {
    const index = indexByUrl(list);
    expect(index.size).toBe(1);
    expect(index.get('https://x/1')?.title).toBe('Stage Développeur Java');
    expect(frDate('2026-12-01')).toBe('01/12/2026');
    expect(frDate('2026-12-01T09:30:00')).toBe('01/12/2026');
    expect(frDate(null)).toBe('');
  });
});
