import { formatReply, inlineSegments } from './assistant-format';

describe('assistant-format', () => {
  it('découpe le gras et les liens sans HTML', () => {
    expect(inlineSegments('Moyenne **13,25/20** voir https://pgdi.ma/notes.')).toEqual([
      { text: 'Moyenne ' },
      { text: '13,25/20', bold: true },
      { text: ' voir ' },
      { text: 'https://pgdi.ma/notes', href: 'https://pgdi.ma/notes' },
      { text: '.' }
    ]);
  });

  it('ne transforme pas un lien javascript: en lien cliquable', () => {
    expect(inlineSegments('javascript:alert(1)').some(s => s.href)).toBe(false);
    expect(inlineSegments('<img src=x onerror=alert(1)>')).toEqual([{ text: '<img src=x onerror=alert(1)>' }]);
  });

  it('reconnaît paragraphes et listes à puces ou numérotées', () => {
    const blocks = formatReply('Tes cours :\n- Lundi : CM\n* Mardi : TD\n\n1. Point un\n2) Point deux\n\n### Fin');
    expect(blocks.map(b => b.kind)).toEqual(['p', 'ul', 'ul', 'p']);
    expect(blocks[1].lines.length).toBe(2);
    expect(blocks[2].lines[1]).toEqual([{ text: 'Point deux' }]);
    expect(blocks[3].lines[0]).toEqual([{ text: 'Fin' }]);
  });

  it('gère un texte vide', () => {
    expect(formatReply('')).toEqual([]);
  });
});
