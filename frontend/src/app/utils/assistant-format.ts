// Assistant PGDI : mise en forme des réponses sans innerHTML (pas de HTML venant du modèle).
// Gère les paragraphes, les listes à puces ou numérotées, le **gras** et les liens http(s).

export interface Segment {
  text: string;
  bold?: boolean;
  href?: string;
}

export interface ReplyBlock {
  kind: 'p' | 'ul';
  lines: Segment[][];
}

const LINK = /<?(https?:\/\/[^\s<>()]+[^\s<>().,;:!?»"'])>?/g;

/** Découpe une ligne en morceaux : texte, **gras** et liens. */
export function inlineSegments(line: string): Segment[] {
  const segments: Segment[] = [];
  const parts = line.split(/(\*\*[^*]+\*\*)/g).filter(p => p.length > 0);
  for (const part of parts) {
    const bold = part.startsWith('**') && part.endsWith('**') && part.length > 4;
    const text = bold ? part.slice(2, -2) : part;
    let last = 0;
    for (const match of text.matchAll(LINK)) {
      const start = match.index ?? 0;
      if (start > last) segments.push({ text: text.slice(last, start), bold });
      const href = match[1];
      segments.push({ text: href, href, bold });
      last = start + match[0].length;
    }
    if (last < text.length) segments.push({ text: text.slice(last), bold });
  }
  return segments.map(s => (s.bold ? s : { text: s.text, ...(s.href ? { href: s.href } : {}) }));
}

/** Texte du modèle → blocs (paragraphes et listes). */
export function formatReply(text: string): ReplyBlock[] {
  const blocks: ReplyBlock[] = [];
  let paragraph: string[] = [];
  let list: string[] = [];

  const flushParagraph = () => {
    if (paragraph.length) blocks.push({ kind: 'p', lines: paragraph.map(inlineSegments) });
    paragraph = [];
  };
  const flushList = () => {
    if (list.length) blocks.push({ kind: 'ul', lines: list.map(inlineSegments) });
    list = [];
  };

  for (const raw of (text ?? '').replace(/\r\n/g, '\n').split('\n')) {
    const line = raw.trim().replace(/^#{1,6}\s+/, '');
    const item = line.match(/^(?:[-*•]|\d+[.)])\s+(.*)$/);
    if (!line) {
      flushParagraph();
      flushList();
    } else if (item) {
      flushParagraph();
      list.push(item[1]);
    } else {
      flushList();
      paragraph.push(line);
    }
  }
  flushParagraph();
  flushList();
  return blocks;
}

/** Suggestions de secours si le profil n'a pas pu être chargé. */
export const FALLBACK_SUGGESTIONS: Record<string, string[]> = {
  ETUDIANT: ['Quelle est ma moyenne du semestre S3 ?', 'Combien d’absences non justifiées ai-je ?', 'Quels cours ai-je cette semaine ?'],
  ENSEIGNANT: ['Quel est mon emploi du temps cette semaine ?', 'Quels stages et PFE est-ce que j’encadre ?'],
  CHEF_DEPARTEMENT: ['Fais-moi un point sur le département', 'Combien de stages sont en attente de validation ?'],
  ADMIN: ['Fais-moi un point sur le département', 'Résume les messages de contact non lus']
};
