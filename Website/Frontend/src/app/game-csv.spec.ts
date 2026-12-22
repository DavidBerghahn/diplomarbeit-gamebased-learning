import { csvTemplate, parseGameCsv } from './game-csv';

describe('CSV game import', () => {
  it.each(['TRUE_FALSE', 'FREE_TEXT', 'ORDERING', 'JUST_ONE'] as const)(
    'roundtrips the %s template',
    (mode) => {
      const result = parseGameCsv(csvTemplate(mode), mode === 'JUST_ONE');
      expect(result).toHaveLength(2);
      expect(result[0].frage).not.toBe(result[1].frage);
      for (const question of result) {
        expect(mode === 'JUST_ONE' ? question.antwortmoeglichkeiten : question.karten).toHaveLength(
          mode === 'JUST_ONE' ? 6 : 12,
        );
      }
    },
  );
  it('rejects duplicate ordering ranks and incomplete cards', () => {
    expect(() =>
      parseGameCsv(csvTemplate('ORDERING').replace('Karte 12;12', 'Karte 12;11'), false),
    ).toThrow(/Reihenfolge/);
    expect(() =>
      parseGameCsv(csvTemplate('TRUE_FALSE').split('\r\n').slice(0, -1).join('\r\n'), false),
    ).toThrow(/11 von 12 benötigten Karten/);
  });
  it('accepts a blank line and Excel separator directive before the header', () => {
    const csv = '\uFEFF\r\nsep=;\r\n' + csvTemplate('TRUE_FALSE').slice(1);
    expect(parseGameCsv(csv, false)).toHaveLength(2);
  });

  it('accepts quoted headings and tab-separated exports', () => {
    const csv = csvTemplate('TRUE_FALSE').slice(1).replaceAll(';', '\t');
    const quotedHeader = '"question"\t"mode"\t"position"\t"text"\t"solution"';
    expect(parseGameCsv(csv.replace(/^[^\r]+/, quotedHeader), false)).toHaveLength(2);
  });

  it('still imports a single question from a five-column CSV', () => {
    const singleQuestion = csvTemplate('TRUE_FALSE').split('\r\n').slice(0, 13).join('\r\n');
    expect(parseGameCsv(singleQuestion, false)).toHaveLength(1);
  });
  it('accepts Clue Jam cards of different sizes and an empty category', () => {
    const fiveTerms = csvTemplate('JUST_ONE').split('\r\n').slice(0, -1).join('\r\n');
    expect(parseGameCsv(fiveTerms, true).map((card) => card.antwortmoeglichkeiten.length)).toEqual([6, 5]);
    const unnamed = parseGameCsv('question;mode;position;text;solution\n;JUST_ONE;1;Mathe;', true);
    expect(unnamed[0].frage).toBe('');
    expect(unnamed[0].antwortmoeglichkeiten).toEqual([{ text: 'Mathe', ist_richtig: false }]);
  });
  it('supports quoted delimiters, escaped quotes, and multiline text', () => {
    const csv = csvTemplate('TRUE_FALSE').replace(
      'Die Erde umkreist die Sonne.;',
      '"Ein; ""Zitat""\nmehrzeilig";',
    );
    expect(parseGameCsv(csv, false)[0].karten?.[0].text).toBe('Ein; "Zitat"\nmehrzeilig');
  });
});
