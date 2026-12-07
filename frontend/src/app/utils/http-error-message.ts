export async function httpErrorMessage(error: unknown, fallback: string): Promise<string> {
  const response = error as { status?: number; error?: unknown } | null;
  const body = response?.error;
  if (body instanceof Blob) {
    try {
      const parsed = JSON.parse(await body.text()) as { message?: unknown };
      if (typeof parsed.message === 'string' && parsed.message.trim()) return parsed.message;
    } catch {
      // Blob error bodies can also contain a plain text proxy or gateway error.
    }
  } else if (body && typeof body === 'object' && 'message' in body) {
    const message = (body as { message?: unknown }).message;
    if (typeof message === 'string' && message.trim()) return message;
  }

  switch (response?.status) {
    case 400: return 'Les critères transmis sont invalides.';
    case 401: return 'Votre session a expiré. Veuillez vous reconnecter.';
    case 403: return 'Accès réservé à l’administration du département.';
    case 404: return 'Les données demandées sont introuvables.';
    case 500: return 'Le serveur n’a pas pu générer le fichier.';
    default: return fallback;
  }
}
