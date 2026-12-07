// PGDI2026-105 : état d'une demande IA affichée dans un AiPanel (une entrée par article / message / offre)
export interface AiState<T> {
  loading: boolean;
  error: string | null;
  data: T | null;
}

export function aiLoading<T>(): AiState<T> {
  return { loading: true, error: null, data: null };
}

export function aiDone<T>(data: T): AiState<T> {
  return { loading: false, error: null, data };
}

export function aiFailed<T>(error: string): AiState<T> {
  return { loading: false, error, data: null };
}

/** Copie d'un dictionnaire d'états sans la clé donnée (fermeture d'un panneau). */
export function withoutKey<T>(states: Record<string, T>, key: string | number): Record<string, T> {
  const copy = { ...states };
  delete copy[String(key)];
  return copy;
}
