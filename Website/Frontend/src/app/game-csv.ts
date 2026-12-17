import type { Question, Smart10Mode } from './model/game.model';

export const CLUE_JAM_WORD_COUNT = 6;

export function parseGameCsv(content: string, justOne: boolean): Question[] {
  if (content.length > 2_000_000) throw new Error('Die CSV-Datei darf höchstens 2 MB groß sein.');
  const header = 'question;mode;position;text;solution';
  const input = content
    .replace(/^\uFEFF/, '')
    .replace(/\r\n?/g, '\n')
    .replace(/^(?:[ \t]*\n)+/, '')
    .replace(/^sep=[;,\t][ \t]*\n/i, '');
  const firstLine = input.split('\n', 1)[0];
  const delimiter = [';', ',', '\t'].find(
    (candidate) =>
      firstLine
        .split(candidate)
        .map((cell) =>
          cell
            .trim()
            .replace(/^"(.*)"$/, '$1')
            .trim()
            .toLowerCase(),
        )
        .join(';') === header,
  );
  if (!delimiter) {
    throw new Error(
      'Die erste Tabellenzeile muss question;mode;position;text;solution enthalten. Bitte die Vorlage direkt als CSV hochladen.',
    );
  }
  const rows: string[][] = [];
  let row: string[] = [],
    cell = '',
    quoted = false;
  for (let i = 0; i < input.length; i++) {
    const char = input[i];
    if (char === '"') {
      if (quoted && input[i + 1] === '"') {
        cell += '"';
        i++;
      } else quoted = !quoted;
    } else if (!quoted && (char === delimiter || char === '\n')) {
      row.push(cell.replace(/\r$/, '').trim());
      cell = '';
      if (char === '\n') {
        if (row.some(Boolean)) rows.push(row);
        row = [];
      }
    } else cell += char;
  }
  if (quoted) throw new Error('Ein Anführungszeichen in der CSV ist nicht geschlossen.');
  row.push(cell.replace(/\r$/, '').trim());
  if (row.some(Boolean)) rows.push(row);
  if (rows.length < 2 || rows.length > 5001) throw new Error('CSV benötigt 1–5000 Datenzeilen.');

  const groupSize = justOne ? CLUE_JAM_WORD_COUNT : 12;
  const groups = new Map<
    string,
    {
      mode: string;
      entries: { position: number; text: string; solution: string | boolean | number }[];
    }
  >();
  for (const [index, fields] of rows.slice(1).entries()) {
    const [question, mode, position, text, solution] = fields;
    if (fields.length !== 5 || !question || !text)
      throw new Error('Unvollständige CSV-Zeile ' + (index + 2));
    if (!(justOne ? ['JUST_ONE'] : ['TRUE_FALSE', 'FREE_TEXT', 'ORDERING']).includes(mode))
      throw new Error('Ungültiger Modus in Zeile ' + (index + 2));
    const n = Number(position);
    if (!Number.isInteger(n) || n < 1 || n > groupSize)
      throw new Error('Ungültige Position in Zeile ' + (index + 2));
    let value: string | boolean | number = solution;
    if (!justOne && mode === 'TRUE_FALSE') {
      if (!['true', 'false', 'wahr', 'falsch'].includes(solution.toLowerCase()))
        throw new Error('Wahr/Falsch-Lösung fehlt in Zeile ' + (index + 2));
      value = ['true', 'wahr'].includes(solution.toLowerCase());
    } else if (!justOne && mode === 'ORDERING') {
      value = Number(solution);
      if (!solution || !Number.isInteger(value) || value < 1 || value > 12)
        throw new Error('Rang muss 1–12 sein, Zeile ' + (index + 2));
    } else if (!justOne && !solution) throw new Error('Lösung fehlt in Zeile ' + (index + 2));
    const group = groups.get(question) ?? { mode, entries: [] };
    if (group.mode !== mode || group.entries.some((c) => c.position === n))
      throw new Error('Doppelte Position oder verschiedene Modi für ' + question);
    group.entries.push({ position: n, text, solution: value });
    groups.set(question, group);
  }
  return [...groups].map(([question, group]) => {
    if (group.entries.length !== groupSize) {
      const unit = justOne ? 'Begriffe' : 'Karten';
      throw new Error(
        `„${question}“ enthält ${group.entries.length} von ${groupSize} benötigten ${unit}.`,
      );
    }
    if (group.mode === 'ORDERING' && new Set(group.entries.map((c) => c.solution)).size !== 12)
      throw new Error('Reihenfolge muss jeden Rang von 1–12 genau einmal enthalten.');
    const cards = group.entries.sort((a, b) => a.position - b.position);
    return {
      typ: justOne ? 'JUST_ONE' : group.mode,
      modus: justOne ? undefined : (group.mode as Smart10Mode),
      frage: question,
      antwortmoeglichkeiten: justOne
        ? cards.map((c) => ({ text: c.text, ist_richtig: false }))
        : [],
      karten: justOne
        ? undefined
        : cards.map((c) => ({ position: c.position, text: c.text, loesung: c.solution })),
    };
  });
}

const trueFalseExamples = [
  {
    question: 'Welche Aussagen über das Sonnensystem stimmen?',
    texts: [
      'Die Erde umkreist die Sonne.',
      'Der Mond ist ein Planet.',
      'Die Sonne ist ein Stern.',
      'Mars ist größer als Jupiter.',
      'Saturn hat Ringe.',
      'Neptun ist der sonnennächste Planet.',
      'Pluto ist ein Zwergplanet.',
      'Die Erde hat zwei natürliche Monde.',
      'Merkur hat keinen natürlichen Mond.',
      'Uranus ist ein Stern.',
      'Unser Sonnensystem hat acht Planeten.',
      'Jupiter ist kleiner als die Erde.',
    ],
  },
  {
    question: 'Welche Aussagen über Tiere stimmen?',
    texts: [
      'Delfine sind Säugetiere.',
      'Pinguine können fliegen.',
      'Spinnen haben acht Beine.',
      'Ein Frosch ist ein Insekt.',
      'Honigbienen bauen Waben.',
      'Fledermäuse sind Vögel.',
      'Wale atmen Luft.',
      'Schmetterlinge haben vier Beine.',
      'Hühner legen Eier.',
      'Ein Oktopus hat zehn Arme.',
      'Krokodile sind Reptilien.',
      'Haie sind Säugetiere.',
    ],
  },
];

const clueJamExamples = [
  {
    question: 'Schule',
    texts: ['Tafel', 'Pausenhof', 'Lineal', 'Turnhalle', 'Klassenbuch', 'Schulrucksack'],
  },
  {
    question: 'Küche',
    texts: ['Schneebesen', 'Backofen', 'Schneidebrett', 'Kochlöffel', 'Kühlschrank', 'Messbecher'],
  },
];

function csvCell(value: string): string {
  return /[;"\r\n]/.test(value) ? '"' + value.replaceAll('"', '""') + '"' : value;
}

type CsvMode = Smart10Mode | 'JUST_ONE';

interface CsvExample {
  question: string;
  texts: string[];
  solutions?: string[];
}

function exampleRows(mode: CsvMode, examples: CsvExample[]): string[] {
  return examples.flatMap(({ question, texts, solutions }) =>
    texts.map((text, index) => {
      const position = String(index + 1);
      const solution =
        solutions?.[index] ??
        (mode === 'JUST_ONE'
          ? ''
          : mode === 'TRUE_FALSE'
            ? String(index % 2 === 0)
            : mode === 'ORDERING'
              ? position
              : 'Lösung ' + position);
      return [question, mode, position, text, solution].map(csvCell).join(';');
    }),
  );
}

export function csvTemplate(mode: CsvMode | 'MIXED'): string {
  const header = '\uFEFFquestion;mode;position;text;solution';
  if (mode === 'MIXED') {
    const numbers = [24, 2, 22, 4, 20, 6, 18, 8, 16, 10, 14, 12];
    return [
      header,
      ...exampleRows('TRUE_FALSE', [trueFalseExamples[0]]),
      ...exampleRows('FREE_TEXT', [
        {
          question: 'Wie lautet das Ergebnis?',
          texts: numbers.map((number) => `${number} + 1`),
          solutions: numbers.map((number) => String(number + 1)),
        },
      ]),
      ...exampleRows('ORDERING', [
        {
          question: 'Ordne die Zahlen aufsteigend.',
          texts: numbers.map(String),
          solutions: numbers.map((number) => String(number / 2)),
        },
      ]),
    ].join('\r\n');
  }

  const examples =
    mode === 'JUST_ONE'
      ? clueJamExamples
      : mode === 'TRUE_FALSE'
        ? trueFalseExamples
        : ['Beispielfrage 1', 'Beispielfrage 2'].map((question) => ({
            question,
            texts: Array.from({ length: 12 }, (_, index) => 'Karte ' + (index + 1)),
          }));
  return [header, ...exampleRows(mode, examples)].join('\r\n');
}
