import { attachmentFilename } from './download-response';

describe('download response filenames (PGDI2026-107)', () => {
  it('reads UTF-8 and plain attachment filenames', () => {
    expect(attachmentFilename("attachment; filename*=UTF-8''notes%20%C3%A9tudiants.csv", 'fallback.csv'))
      .toBe('notes étudiants.csv');
    expect(attachmentFilename('attachment; filename="absences.csv"', 'fallback.csv'))
      .toBe('absences.csv');
  });

  it('rejects path components and falls back for invalid headers', () => {
    expect(attachmentFilename('attachment; filename="../secret.csv"', 'safe.csv')).toBe('secret.csv');
    expect(attachmentFilename('attachment; filename=".."', 'safe.csv')).toBe('safe.csv');
    expect(attachmentFilename(null, 'safe.csv')).toBe('safe.csv');
  });
});
