import { ApplicationTracking } from './application-tracking.model';

// PGDI2026-102 : réponse de GET /api/dashboard/stats (indicateurs calculés côté serveur selon le rôle)
export interface DashboardKpi {
  key: string;
  label: string;
  value: string;
  sub: string;
  tone: 'blue' | 'teal' | 'amber' | 'violet' | 'red' | 'green';
  route: string;
}

export interface DashboardStats {
  role: string;
  kpis: DashboardKpi[];
  applicationsByStatus: Record<string, number>;
  internshipsByStatus: Record<string, number>;
  studentsTrackingOffers: number;
  upcomingSteps: ApplicationTracking[];
  generatedAt: string;
}
