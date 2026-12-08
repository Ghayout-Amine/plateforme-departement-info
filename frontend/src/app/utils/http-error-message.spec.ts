import { httpErrorMessage } from './http-error-message';

describe('download HTTP errors (PGDI2026-107)', () => {
  it('provides specific messages for access and validation failures', async () => {
    expect(await httpErrorMessage({ status: 401 }, 'fallback')).toContain('session a expiré');
    expect(await httpErrorMessage({ status: 403 }, 'fallback')).toContain('Accès réservé');
    expect(await httpErrorMessage({ status: 404 }, 'fallback')).toContain('introuvables');
    expect(await httpErrorMessage({ status: 400 }, 'fallback')).toContain('invalides');
  });

  it('reads JSON messages returned as blob errors', async () => {
    const message = await httpErrorMessage({ status: 409, error: new Blob(['{"message":"Conflit métier"}']) }, 'fallback');
    expect(message).toBe('Conflit métier');
  });
});
