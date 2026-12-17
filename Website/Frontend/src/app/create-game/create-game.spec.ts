import { ComponentFixture, TestBed } from '@angular/core/testing';

import { AiClueProposal, AiEvent, AiProposal, CreateGame } from './create-game';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { MyGames } from '../my-games/my-games';
import { GameRestService } from '../game-rest.service';
import { ApiService } from '../api.service';
import { csvTemplate } from '../game-csv';
import { Game } from '../model/game.model';

describe('CreateGame', () => {
  let component: CreateGame;
  let fixture: ComponentFixture<CreateGame>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [CreateGame],
      providers: [
        provideRouter([
          { path: 'createGame', component: CreateGame },
          { path: 'myGames', component: MyGames },
        ]),
        {
          provide: GameRestService,
          useValue: {
            getPublicGames: vi.fn().mockResolvedValue([]),
            copyGame: vi.fn(),
            updateGame: vi.fn().mockImplementation(async (_id, game) => game),
            createGame: vi.fn().mockImplementation(async (game) => game),
            getMyGames: vi.fn().mockResolvedValue([]),
          },
        },
        {
          provide: ApiService,
          useValue: { request: vi.fn().mockResolvedValue(undefined), stream: vi.fn() },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(CreateGame);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  function openContents(): void {
    component.gameName ||= 'Unterrichtsspiel';
    component.goToStep(2);
    fixture.detectChanges();
  }

  function fillFirstBrainQuestion(editor: CreateGame): void {
    editor.questions[0].frage = 'Welche Aussagen stimmen?';
    editor.questions[0].karten?.forEach((card, index) => (card.text = 'Karte ' + index));
  }

  it('suggests tags by subject, supports custom tags, and keeps selections between steps', async () => {
    const view = fixture.nativeElement as HTMLElement;
    component.gameName = 'Python im Unterricht';
    const subject = view.querySelector<HTMLInputElement>('input[name="subject"]')!;
    subject.value = 'Informatik';
    subject.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    view.querySelector<HTMLButtonElement>('[aria-label="Tag Python hinzufügen"]')!.click();
    await fixture.whenStable();
    const custom = view.querySelector<HTMLInputElement>('input[name="tagDraft"]')!;
    custom.value = 'python, Schulprojekt';
    custom.dispatchEvent(new Event('input'));
    custom.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
    await fixture.whenStable();
    expect(component.selectedTags).toEqual(['Python', 'Schulprojekt']);

    component.goToStep(2);
    component.goToStep(1);
    await fixture.whenStable();
    view.querySelector<HTMLButtonElement>('[aria-label="Tag Python entfernen"]')!.click();
    await fixture.whenStable();
    expect(component.selectedTags).toEqual(['Schulprojekt']);
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
  it('guides the form through setup and review, reopening the incomplete question', async () => {
    const element = fixture.nativeElement as HTMLElement;
    const click = async (label: string) => {
      const button = Array.from(element.querySelectorAll('button')).find(
        (entry) => entry.textContent?.trim() === label,
      );
      expect(button).toBeDefined();
      button!.click();
      await fixture.whenStable();
    };

    await click('Weiter zu den Inhalten');
    expect(component.step()).toBe(1);
    expect(element.querySelector('[role="alert"]')?.textContent).toContain('Spieltitel');
    expect(element.ownerDocument.activeElement).toBe(element.querySelector('[name="name"]'));

    component.gameName = 'Unterrichtsspiel';
    fixture.detectChanges();
    await click('Weiter zu den Inhalten');
    expect(element.querySelector('[aria-current="step"]')?.textContent).toContain(
      'Inhalte hinzufügen',
    );
    await click('Zum Frageneditor');
    expect(element.ownerDocument.activeElement).toBe(
      element.querySelector('[data-editor-heading]'),
    );
    fillFirstBrainQuestion(component);
    await click('Frage hinzufügen');
    const incomplete = component.questions[1];
    await click('Weiter zur Prüfung');

    expect(element.querySelector<HTMLButtonElement>('button[type="submit"]')?.disabled).toBe(true);
    expect(element.querySelector('.studio-status')?.textContent).toContain('1 Eintrag ist');
    element.querySelector<HTMLButtonElement>('.review-issue')!.click();
    await fixture.whenStable();
    expect(component.step()).toBe(2);
    expect(component.activeQuestion).toBe(incomplete);
    expect(element.ownerDocument.activeElement).toBe(
      element.querySelector('[data-question-heading]'),
    );
    expect(element.querySelectorAll('.question-panel')).toHaveLength(1);

    incomplete.frage = 'Noch eine Frage';
    incomplete.karten?.forEach((card, index) => (card.text = 'Neue Karte ' + index));
    await click('Zurück');
    expect(element.querySelector<HTMLInputElement>('[name="name"]')?.value).toBe(
      'Unterrichtsspiel',
    );
    await click('Weiter zu den Inhalten');
    expect(component.activeQuestion).toBe(incomplete);
    await click('Weiter zur Prüfung');
    expect(element.querySelector<HTMLButtonElement>('button[type="submit"]')?.disabled).toBe(false);
    expect(element.querySelector('.studio-status')?.textContent?.replace(/\s+/g, ' ')).toContain(
      '2 von 2 Fragen vollständig',
    );
  });

  it('flags both duplicate ranks in a Brain 12 ordering question', () => {
    component.smart10Mode = 'ORDERING';
    component.changeMode();
    component.gameName = 'Reihenfolge';
    fillFirstBrainQuestion(component);
    const question = component.questions[0];
    question.karten![1].loesung = 1;

    expect(component.completedCards(question)).toBe(10);
    expect(component.canSave).toBe(false);

    question.karten![1].loesung = 2;
    expect(component.canSave).toBe(true);
  });

  it('saves typed Smart10 cards as a private game and avoids duplicate submission', async () => {
    component.gameName = 'Privates Spiel';
    component.isPublic = false;
    component.questions[0].frage = 'Programmieren?';
    component.questions[0].karten?.forEach((card, index) => (card.text = 'Karte ' + index));
    await component.submit();
    await component.submit();
    const save = vi.mocked(TestBed.inject(GameRestService).createGame);
    expect(save).toHaveBeenCalledTimes(1);
    expect(save.mock.calls[0][0]).toMatchObject({ spiel_typ: 'Smart10', status: 'PRIVATE' });
    expect(save.mock.calls[0][0].fragen?.[0].karten).toHaveLength(12);
    expect(component.submitted).toBe(true);
  });

  it('loads public author library content without creating a copy or opening the editor', async () => {
    component.selectGameType('just-one');
    component.selectedGameId = 'public-game';
    const request = vi.mocked(TestBed.inject(ApiService).request);
    request.mockResolvedValue({
      spiel_typ: 'JustOne',
      fragen: [
        {
          typ: 'JUST_ONE',
          frage: 'Kategorie',
          antwortmoeglichkeiten: [
            { text: 'VerstecktesZielwort' },
            { text: 'Zwei' },
            { text: 'Drei' },
            { text: 'Vier' },
            { text: 'Fünf' },
          ],
        },
      ],
    });

    await component.loadLibrary();

    expect(request).toHaveBeenCalledWith('/api/games/public-game/library');
    expect(component.library[0].antwortmoeglichkeiten[0].text).toBe('VerstecktesZielwort');
    expect(component.saveError).toBe('');
    expect(TestBed.inject(GameRestService).createGame).not.toHaveBeenCalled();
  });

  it('opens a private legacy copy in the studio and saves it only after the sixth word is filled', async () => {
    const source: Game = {
      id: 'legacy',
      name: 'Altes Spiel',
      spiel_typ: 'JustOne',
      lehrer: 'Lehrkraft',
      status: 'PRIVATE',
      fach: 'Geschichte',
      tags: ['Einstieg'],
      gespielte_runden: 2,
      zweige: [],
      fragen: [
        {
          id: 8,
          typ: 'JUST_ONE',
          frage: 'Kategorie',
          antwortmoeglichkeiten: Array.from({ length: 5 }, (_, i) => ({ text: 'Begriff ' + i })),
        },
      ],
    };
    const games = TestBed.inject(GameRestService);
    vi.mocked(games.getMyGames).mockResolvedValue([source]);
    vi.mocked(games.copyGame).mockResolvedValue({ ...source, id: 'new-copy' });
    vi.mocked(TestBed.inject(ApiService).request).mockResolvedValue(source);

    const harness = await RouterTestingHarness.create('/createGame?copyGame=legacy');
    const editor = harness.routeDebugElement!.componentInstance as CreateGame;
    await vi.waitFor(() => expect(editor.copyLoaded).toBe(true));
    expect(editor.step()).toBe(2);
    expect(editor.gameName).toBe('Altes Spiel (Kopie)');
    expect(editor.subject).toBe('Geschichte');
    expect(editor.isPublic).toBe(false);
    expect(editor.questions[0].antwortmoeglichkeiten).toHaveLength(6);
    await editor.submit();
    expect(games.copyGame).not.toHaveBeenCalled();
    expect(source.fragen[0].antwortmoeglichkeiten).toHaveLength(5);

    editor.questions[0].antwortmoeglichkeiten[5].text = 'Sechster Begriff';
    editor.aiFile = new File(['PDF'], 'vorherige-vorlage.pdf');
    editor.selectSource('andere-vorlage');
    expect(editor.aiFile).toBeNull();
    editor.selectSource(source.id);
    await editor.loadLibrary();
    expect(editor.questions[0].antwortmoeglichkeiten[5].text).toBe('Sechster Begriff');
    editor.goToStep(3);
    await editor.submit();
    expect(games.copyGame).toHaveBeenCalledExactlyOnceWith(
      'legacy',
      expect.objectContaining({
        name: 'Altes Spiel (Kopie)',
        status: 'PRIVATE',
        tags: ['Einstieg'],
        fragen: [expect.objectContaining({ id: 8 })],
      }),
    );
    expect(games.updateGame).not.toHaveBeenCalled();
    expect(TestBed.inject(Router).url).toBe('/myGames');
  });

  it('exposes PDF generation as the first content tool with the upload visible', () => {
    openContents();
    const section = fixture.nativeElement.querySelector('.ai-panel') as HTMLElement;
    expect(section.querySelector('h3')?.textContent).toBe('Mit KI aus PDF erstellen');
    expect(section.querySelector('input[type="file"]')).not.toBeNull();
    expect(section.nextElementSibling?.querySelector('[name="creationMode"]')).not.toBeNull();
  });

  it('adds a sixth slot when editing an existing Clue Jam game', async () => {
    vi.mocked(TestBed.inject(ApiService).request).mockResolvedValue({
      id: 'legacy',
      name: 'Altes Spiel',
      spiel_typ: 'JustOne',
      status: 'PRIVATE',
      fragen: [
        {
          id: 8,
          typ: 'JUST_ONE',
          frage: 'Kategorie',
          antwortmoeglichkeiten: Array.from({ length: 5 }, (_, i) => ({ text: 'Begriff ' + i })),
        },
      ],
    });
    const harness = await RouterTestingHarness.create('/createGame?editClueJam=legacy');
    const editor = harness.routeDebugElement!.componentInstance as CreateGame;
    const card = editor.questions[0];
    expect(card.antwortmoeglichkeiten).toHaveLength(6);
    expect(card.antwortmoeglichkeiten[5].text).toBe('');
    card.antwortmoeglichkeiten[5].text = 'Sechster Begriff';
    await editor.submit();
    expect(TestBed.inject(GameRestService).updateGame).toHaveBeenCalledWith(
      'legacy',
      expect.objectContaining({
        status: 'PRIVATE',
        fragen: [card],
      }),
    );
  });

  it('opens the refreshed personal library with a dismissible success notice after saving', async () => {
    const harness = await RouterTestingHarness.create('/createGame');
    const editor = harness.routeDebugElement!.componentInstance as CreateGame;
    editor.gameName = 'Neues Spiel';
    fillFirstBrainQuestion(editor);
    const games = TestBed.inject(GameRestService);
    vi.mocked(games.createGame).mockImplementation(async (game) => {
      const saved = game as Awaited<ReturnType<typeof games.createGame>>;
      vi.mocked(games.getMyGames).mockResolvedValue([saved]);
      return saved;
    });

    await editor.submit();
    harness.detectChanges();
    await harness.fixture.whenStable();
    harness.detectChanges();
    expect(TestBed.inject(Router).url).toBe('/myGames');
    expect(harness.routeNativeElement?.textContent).toContain('Neues Spiel');
    expect(harness.routeNativeElement?.querySelector('[role="status"]')?.textContent).toContain(
      'Spiel erstellt!',
    );
    (
      harness.routeNativeElement?.querySelector('.success-notice button') as HTMLButtonElement
    ).click();
    harness.detectChanges();
    expect(harness.routeNativeElement?.querySelector('[role="status"]')).toBeNull();

    await harness.navigateByUrl('/createGame');
    await harness.navigateByUrl('/myGames');
    expect(harness.routeNativeElement?.querySelector('.success-notice')).toBeNull();
  });

  it('keeps the editor open with its content and error when saving fails', async () => {
    component.gameName = 'Nicht gespeichertes Spiel';
    fillFirstBrainQuestion(component);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');
    vi.mocked(TestBed.inject(GameRestService).createGame).mockRejectedValue(
      new Error('Speichern fehlgeschlagen'),
    );
    await component.submit();
    expect(navigate).not.toHaveBeenCalled();
    expect(component.gameName).toBe('Nicht gespeichertes Spiel');
    expect(component.saveError).toBe('Speichern fehlgeschlagen');
    expect(component.submitted).toBe(false);
    expect(component.busy).toBe(false);
  });

  const proposal: AiProposal = {
    filename: 'unterricht.pdf',
    sha256: 'abc',
    model: 'local',
    seconds: 123,
    warnings: [],
    proposal: {
      title: 'KI-Testspiel',
      question: 'Welche Aussagen sind richtig?',
      cards: Array.from({ length: 12 }, (_, i) => ({
        position: i + 1,
        statement: 'Aussage ' + (i + 1),
        answer: i % 2 === 0,
        explanation: 'Begründung',
        source: { page: 1, quote: 'Zitat aus dem PDF' },
      })),
    },
  };
  it('requires review and imports all twelve cards without saving or overwriting existing questions', () => {
    component.questions[0].frage = 'Vorhandene Frage';
    component.aiResult.set(proposal);
    component.importAi();
    expect(component.questions).toHaveLength(1);
    component.aiReviewed = true;
    component.importAi();
    component.importAi();
    expect(component.questions).toHaveLength(2);
    expect(component.questions[0].frage).toBe('Vorhandene Frage');
    expect(component.questions[1].karten).toHaveLength(12);
    expect(component.questions[1].karten?.[1].loesung).toBe(false);
    expect(TestBed.inject(GameRestService).createGame).not.toHaveBeenCalled();
  });

  function importProposal(result = proposal): void {
    component.aiResult.set(result);
    component.aiReviewed = true;
    component.importAi();
  }

  it('adds manual questions after AI import and restores the last deleted question without duplicates or network calls', () => {
    importProposal();
    const generated = component.questions[0];
    generated.frage = 'Bearbeitete KI-Frage';
    generated.karten![1].loesung = true;
    component.newQuestion();
    const manual = component.questions[1];
    manual.frage = 'Eigene Frage';
    component.removeQuestion(generated);
    expect(component.questions).toEqual([manual]);
    const removed = component.removedQuestions()[0];
    component.restoreQuestion(removed);
    component.restoreQuestion(removed);
    expect(component.questions).toEqual([generated, manual]);
    expect(component.questions[0].karten).toHaveLength(12);
    expect(component.questions[0].karten![1].loesung).toBe(true);
    component.removeQuestion(manual);
    component.removeQuestion(generated);
    expect(component.questions).toHaveLength(0);
    component.restoreQuestion(component.removedQuestions()[1]);
    expect(component.questions[0]).toBe(generated);
    expect(TestBed.inject(ApiService).stream).not.toHaveBeenCalled();
    expect(TestBed.inject(ApiService).request).not.toHaveBeenCalled();
    expect(TestBed.inject(GameRestService).createGame).not.toHaveBeenCalled();
  });

  it('clears only one card and restores its latest edited text and false solution', () => {
    importProposal();
    const question = component.questions[0];
    const cards = question.karten!;
    cards[1].text = 'Manuell geänderte Aussage';
    const neighbors = JSON.stringify(cards.filter((card) => card.position !== 2));
    component.clearCard(question, cards[1]);
    expect(cards).toHaveLength(12);
    expect(cards[1].text).toBe('');
    component.restoreCard(question, cards[1]);
    expect(cards[1].text).toBe('Manuell geänderte Aussage');
    expect(cards[1].loesung).toBe(false);
    expect(JSON.stringify(cards.filter((card) => card.position !== 2))).toBe(neighbors);
    expect(proposal.proposal.cards[1].statement).toBe('Aussage 2');
  });

  it('recovers directly erased AI fields and never overwrites filled cards when restoring empty ones', () => {
    importProposal();
    const question = component.questions[0];
    const cards = question.karten!;
    cards[0].text = 'Meine eigene Aussage';
    cards[0].loesung = false;
    cards.slice(1).forEach((card) => {
      card.text = '';
      card.loesung = true;
    });
    question.frage = '';
    expect(component.hasEmptyRecoverableCards(question)).toBe(true);
    component.restoreEmptyCards(question);
    component.restoreQuestionText(question);
    expect(cards).toHaveLength(12);
    expect(cards[0]).toMatchObject({ text: 'Meine eigene Aussage', loesung: false });
    expect(cards[1]).toMatchObject({ text: 'Aussage 2', loesung: false });
    expect(cards.slice(1).every((card) => !!card.text)).toBe(true);
    expect(question.frage).toBe(proposal.proposal.question);
    expect(component.hasEmptyRecoverableCards(question)).toBe(false);
  });

  it('keeps drafts, removed questions and card backups across mode and game selections', () => {
    importProposal();
    const question = component.questions[0];
    component.selectGameType('smart10');
    expect(component.questions[0]).toBe(question);
    component.clearCard(question, question.karten![1]);
    component.removeQuestion(question);
    component.smart10Mode = 'ORDERING';
    component.changeMode();
    const ordering = component.questions[0];
    ordering.frage = 'Reihenfolge';
    expect(ordering.typ).toBe('ORDERING');
    component.smart10Mode = 'TRUE_FALSE';
    component.changeMode();
    expect(component.questions).toHaveLength(0);
    expect(component.removedQuestions()[0].question).toBe(question);
    component.restoreQuestion(component.removedQuestions()[0]);
    component.restoreCard(question, question.karten![1]);
    expect(question.karten![1].text).toBe('Aussage 2');
    component.selectGameType('just-one');
    const justOne = component.questions[0];
    justOne.antwortmoeglichkeiten[0].text = 'Variable';
    component.selectGameType('smart10');
    expect(component.questions[0]).toBe(question);
    component.smart10Mode = 'ORDERING';
    component.changeMode();
    expect(component.questions[0]).toBe(ordering);
    component.selectGameType('just-one');
    expect(component.questions[0]).toBe(justOne);
    expect(component.questions[0].antwortmoeglichkeiten[0].text).toBe('Variable');
  });

  it('renders Brain 12 questions after an asynchronous file selection', async () => {
    fixture.detectChanges();
    await fixture.whenStable();
    openContents();
    const input: HTMLInputElement = fixture.nativeElement.querySelector(
      'input[accept=".csv,text/csv"]',
    );
    let completeFileRead!: (csv: string) => void;
    const pendingRead = new Promise<string>((resolve) => (completeFileRead = resolve));
    Object.defineProperty(input, 'files', {
      value: [{ size: 1000, text: () => pendingRead }],
    });
    input.dispatchEvent(new Event('change'));
    await fixture.whenStable();

    completeFileRead(csvTemplate('TRUE_FALSE'));
    await pendingRead;
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('.question-count').textContent.trim()).toBe('2');
    expect(fixture.nativeElement.querySelectorAll('.question-panel .answer-card')).toHaveLength(12);
    const titles = Array.from(
      fixture.nativeElement.querySelectorAll('.question-list strong'),
      (entry) => (entry as HTMLElement).textContent.trim(),
    );
    expect(titles).toEqual([
      '1. Welche Aussagen über das Sonnensystem stimmen?',
      '2. Welche Aussagen über Tiere stimmen?',
    ]);

    const firstCard: HTMLInputElement = fixture.nativeElement.querySelector(
      '.question-panel .answer-card input',
    );
    expect(firstCard.value).toBe('Die Erde umkreist die Sonne.');
  });

  it('explains an incomplete Brain 12 CSV next to the file input', async () => {
    openContents();
    const csv = csvTemplate('TRUE_FALSE').split('\r\n').slice(0, -1).join('\r\n');
    await component.readCsv({
      target: { files: [{ size: csv.length, text: async () => csv }] },
    } as unknown as Event);
    await fixture.whenStable();
    const alert = fixture.nativeElement
      .querySelector('input[accept=".csv,text/csv"]')
      .closest('details')
      .querySelector('[role="alert"]');
    expect(alert.textContent).toContain('11 von 12 benötigten Karten');
    expect(component.questions.map((question) => question.frage)).toEqual(['']);
  });

  it('appends CSV questions and preserves AI originals and removed entries', async () => {
    importProposal();
    const question = component.questions[0];
    component.newQuestion();
    component.removeQuestion(component.questions[1]);
    const csv = csvTemplate('TRUE_FALSE');
    await component.readCsv({
      target: { files: [{ size: csv.length, text: async () => csv }] },
    } as unknown as Event);
    expect(component.questions).toHaveLength(3);
    expect(component.questions[0]).toBe(question);
    expect(component.questions.slice(1).map((question) => question.karten?.length)).toEqual([
      12, 12,
    ]);
    expect(component.csvMessage).toContain('2 Fragen hinzugefügt');
    expect(component.removedQuestions()).toHaveLength(1);
    question.karten![0].text = '';
    component.restoreCard(question, question.karten![0]);
    expect(question.karten![0].text).toBe('Aussage 1');
  });

  it('keeps fully erased recoverable AI content when another PDF proposal is imported', () => {
    importProposal();
    const original = component.questions[0];
    original.frage = '';
    original.karten!.forEach((card) => (card.text = ''));
    component.chooseAiPdf({
      target: { files: [new File(['PDF'], 'zweite.pdf')] },
    } as unknown as Event);
    importProposal({
      ...proposal,
      filename: 'zweite.pdf',
      proposal: {
        ...proposal.proposal,
        question: 'Welche Aussagen gelten im zweiten Dokument?',
        cards: proposal.proposal.cards.map((card) => ({
          ...card,
          statement: 'Neuer Punkt: ' + card.statement,
        })),
      },
    });
    expect(component.questions).toHaveLength(2);
    expect(component.questions[0]).toBe(original);
    component.restoreEmptyCards(original);
    component.restoreQuestionText(original);
    expect(original.karten!.every((card) => !!card.text)).toBe(true);
    expect(original.frage).toBe(proposal.proposal.question);
  });

  it('saves only active questions and excludes recovery data and deleted content', async () => {
    importProposal();
    component.newQuestion();
    component.questions[1].frage = 'Nicht zu speichern';
    component.removeQuestion(component.questions[1]);
    await component.submit();
    const save = vi.mocked(TestBed.inject(GameRestService).createGame);
    expect(save.mock.calls[0][0].fragen).toHaveLength(1);
    expect(save.mock.calls[0][0].fragen![0].karten).toHaveLength(12);
    expect(JSON.stringify(save.mock.calls[0][0])).not.toContain('Nicht zu speichern');
    expect(Object.keys(save.mock.calls[0][0].fragen![0]).sort()).toEqual([
      'antwortmoeglichkeiten',
      'frage',
      'id',
      'karten',
      'modus',
      'typ',
    ]);
  });

  it('wires add, single-card recovery and last-question removal in the form without losing neighboring inputs', async () => {
    importProposal();
    fixture.detectChanges();
    await fixture.whenStable();
    openContents();
    await fixture.whenStable();
    const generated = component.questions[0];
    const firstCard = fixture.nativeElement.querySelector('.answer-card input') as HTMLInputElement;
    firstCard.value = '';
    firstCard.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();
    expect(component.canRestoreCard(generated, generated.karten![0])).toBe(true);
    (fixture.nativeElement.querySelector('.restore-card-button') as HTMLButtonElement).click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(firstCard.value).toBe('Aussage 1');
    (fixture.nativeElement.querySelector('.add-question-button') as HTMLButtonElement).click();
    fixture.detectChanges();
    await fixture.whenStable();
    const manual = component.questions[1];
    manual.frage = 'Neue manuelle Frage';
    component.openQuestion(generated);
    fixture.detectChanges();
    await fixture.whenStable();
    (fixture.nativeElement.querySelector('.remove-question-button') as HTMLButtonElement).click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(
      (fixture.nativeElement.querySelector('.question-panel textarea') as HTMLTextAreaElement)
        .value,
    ).toBe('Neue manuelle Frage');
    (fixture.nativeElement.querySelector('.remove-question-button') as HTMLButtonElement).click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelectorAll('.question-panel')).toHaveLength(0);
    expect(fixture.nativeElement.querySelectorAll('.restore-question-button')).toHaveLength(2);
    (fixture.nativeElement.querySelector('.restore-question-button') as HTMLButtonElement).click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(component.questions[0]).toBe(generated);
    expect(fixture.nativeElement.querySelectorAll('.answer-card')).toHaveLength(12);
    expect(
      (fixture.nativeElement.querySelector('.answer-card input') as HTMLInputElement).value,
    ).toBe('Aussage 1');
    expect(fixture.nativeElement.querySelectorAll('.restore-question-button')).toHaveLength(1);
  });
  it('keeps content on generation failure and rejects oversized PDFs', async () => {
    const file = new File(['PDF'], 'unterricht.pdf', { type: 'application/pdf' });
    component.chooseAiPdf({ target: { files: [file] } } as unknown as Event);
    vi.mocked(TestBed.inject(ApiService).stream).mockRejectedValue(
      new Error('Ollama nicht erreichbar'),
    );
    await component.generateAi();
    expect(component.aiError()).toBe('Ollama nicht erreichbar');
    expect(component.questions).toHaveLength(1);
    expect(component.aiBusy()).toBe(false);
    const limit = 10 * 1024 * 1024;
    const largestPdf = new File([new Uint8Array(limit)], 'large.pdf');
    component.chooseAiPdf({ target: { files: [largestPdf] } } as unknown as Event);
    expect(component.aiFile).toBe(largestPdf);
    component.chooseAiPdf({
      target: { files: [new File([new Uint8Array(limit + 1)], 'too-large.pdf')] },
    } as unknown as Event);
    expect(component.aiFile).toBeNull();
    expect(component.aiError()).toContain('10 MiB');
  });
  it('uploads the selected PDF and pages and shows source evidence before import', async () => {
    openContents();
    component.chooseAiPdf({
      target: { files: [new File(['PDF'], 'unterricht.pdf')] },
    } as unknown as Event);
    component.aiPageScope = 'range';
    component.aiPages = '2-3';
    vi.mocked(TestBed.inject(ApiService).stream).mockImplementation(
      async (_path, _body, notify) => {
        (notify as (event: AiEvent) => void)({ type: 'complete', result: proposal });
      },
    );
    await component.generateAi();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(TestBed.inject(ApiService).stream).toHaveBeenCalledWith(
      '/api/ai/smart10/stream',
      {
        filename: 'unterricht.pdf',
        pdfBase64: 'UERG',
        pages: '2-3',
      },
      expect.any(Function),
      expect.any(AbortSignal),
    );
    expect(fixture.nativeElement.querySelectorAll('.ai-cards li')).toHaveLength(12);
    expect(fixture.nativeElement.querySelector('.ai-preview').textContent).toContain('PDF-Seite 1');
    expect(component.questions[0].frage).toBe('');
  });

  it('uses the PDF text reference and current questions to generate another Brain 12 block', async () => {
    openContents();
    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    const api = TestBed.inject(ApiService);
    const stream = vi.mocked(api.stream);
    const first = { ...proposal, sourceId: 'pdf-source' };
    const second: AiProposal = {
      ...first,
      proposal: {
        ...first.proposal,
        question: 'Welche Aussagen gelten für den zweiten Abschnitt?',
        cards: first.proposal.cards.map((card, index) => ({
          ...card,
          statement: 'Neuer Inhalt ' + (index + 1),
        })),
      },
    };
    stream
      .mockImplementationOnce(async (_path, _body, notify) => {
        (notify as (event: AiEvent) => void)({ type: 'complete', result: first });
      })
      .mockImplementationOnce(async (_path, _body, notify) => {
        (notify as (event: AiEvent) => void)({ type: 'complete', result: second });
      });

    await component.generateAi();
    component.aiReviewed = true;
    component.importAi();
    fixture.detectChanges();
    const nextBlock = Array.from(
      fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>,
    ).find((button) => button.textContent?.includes('Weiteren Block aus demselben PDF'));
    expect(nextBlock).toBeDefined();
    nextBlock!.click();
    await vi.waitFor(() => expect(component.aiResult()).toEqual(second));
    expect(stream.mock.calls[0][1]).toEqual({ filename: 'unterricht.pdf', pdfBase64: 'UERG' });
    expect(stream.mock.calls[1][1]).toEqual({
      sourceId: 'pdf-source',
      exclude: {
        questions: [first.proposal.question],
        statements: first.proposal.cards.map((card) => card.statement),
      },
    });

    component.aiReviewed = true;
    component.importAi();
    expect(component.questions.map((question) => question.frage)).toEqual([
      first.proposal.question,
      second.proposal.question,
    ]);
    component.changeAiPages();
    expect(api.request).toHaveBeenCalledWith(
      '/api/ai/smart10/sources/pdf-source',
      undefined,
      'DELETE',
    );
    expect(component.canReuseBrainSource).toBe(false);
  });

  it('blocks a duplicate received during generation and recovers when the source has expired', async () => {
    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    component.questions[0].frage = 'Manuelle Frage';
    component.questions[0].karten![0].text = 'AUSSAGE 1!';
    component.clearCard(component.questions[0], component.questions[0].karten![0]);
    expect(component.questions[0].karten![0].text).toBe('');
    const stream = vi.mocked(TestBed.inject(ApiService).stream);
    stream
      .mockImplementationOnce(async (_path, _body, notify) => {
        (notify as (event: AiEvent) => void)({
          type: 'complete',
          result: { ...proposal, sourceId: 'pdf-source' },
        });
      })
      .mockImplementationOnce(async (_path, _body, notify) => {
        (notify as (event: AiEvent) => void)({ type: 'error', status: 410, message: 'Abgelaufen' });
      })
      .mockImplementationOnce(async (_path, _body, notify) => {
        (notify as (event: AiEvent) => void)({
          type: 'complete',
          result: {
            ...proposal,
            sourceId: 'new-source',
            proposal: {
              ...proposal.proposal,
              cards: proposal.proposal.cards.map((card) => ({
                ...card,
                statement: 'Neu: ' + card.statement,
              })),
            },
          },
        });
      });

    await component.generateAi();
    expect(stream.mock.calls[0][1]).toMatchObject({
      exclude: { statements: ['AUSSAGE 1!'] },
    });
    expect(component.aiResult()).toBeNull();
    expect(component.aiError()).toContain('bereits verwendete Frage oder Aussage');
    expect(component.canReuseBrainSource).toBe(true);
    await component.generateAi();
    expect(component.aiError()).toContain('erneut auszulesen');
    expect(component.canReuseBrainSource).toBe(false);
    expect(stream).toHaveBeenCalledTimes(2);
    await component.generateAi();
    expect(stream.mock.calls[2][1]).toMatchObject({
      filename: 'unterricht.pdf',
      pdfBase64: 'UERG',
    });
    expect(component.aiResult()?.sourceId).toBe('new-source');
  });

  it('defaults to the whole PDF and exposes the optional range in the editor', async () => {
    openContents();
    fixture.detectChanges();
    await fixture.whenStable();
    const scope = fixture.nativeElement.querySelector('[name=aiPageScope]') as HTMLSelectElement;
    expect(scope.value).toBe('all');
    expect(fixture.nativeElement.querySelector('[name=aiPages]')).toBeNull();

    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    const stream = vi.mocked(TestBed.inject(ApiService).stream);
    stream.mockImplementation(async (_path, _body, notify) => {
      (notify as (event: AiEvent) => void)({ type: 'complete', result: proposal });
    });
    await component.generateAi();
    expect(stream.mock.calls[0][1]).toEqual({
      filename: 'unterricht.pdf',
      pdfBase64: 'UERG',
    });

    scope.value = 'range';
    scope.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('[name=aiPages]')).not.toBeNull();
    await component.generateAi();
    expect(stream).toHaveBeenCalledTimes(1);
    expect(component.aiError()).toContain('Seitenbereich');
  });

  it('clears the PDF selection when switching to a mode without PDF generation', async () => {
    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    component.smart10Mode = 'ORDERING';
    component.changeMode();
    component.smart10Mode = 'TRUE_FALSE';
    component.changeMode();
    expect(component.aiFile).toBeNull();
    await component.generateAi();
    expect(TestBed.inject(ApiService).stream).not.toHaveBeenCalled();
  });

  it('generates and imports a Clue Jam card with six editable terms and downloads the source evidence', async () => {
    const clueProposal: AiClueProposal = {
      ...proposal,
      proposal: {
        kind: 'CLUE_JAM',
        title: 'Datenbanken',
        question: 'NoSQL',
        cards: ['Sharding', 'Replikation', 'Graph', 'Knoten', 'Dokument', 'Index'].map(
          (word, index) => ({
            position: index + 1,
            word,
            source: { page: 20 + index, quote: 'Ein Zitat zu ' + word },
          }),
        ),
      },
    };
    component.selectGameType('just-one');
    openContents();
    const existing = component.questions[0];
    existing.frage = 'Vorhandene Karte';
    existing.antwortmoeglichkeiten.forEach((word, index) => (word.text = 'Begriff ' + index));
    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    vi.mocked(TestBed.inject(ApiService).stream).mockImplementation(
      async (_path, _body, notify) => {
        (notify as (event: AiEvent) => void)({ type: 'complete', result: clueProposal });
      },
    );
    await component.generateAi();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(TestBed.inject(ApiService).stream).toHaveBeenCalledWith(
      '/api/ai/clue-jam/stream',
      { filename: 'unterricht.pdf', pdfBase64: 'UERG' },
      expect.any(Function),
      expect.any(AbortSignal),
    );
    expect(fixture.nativeElement.querySelectorAll('.ai-cards li')).toHaveLength(6);
    expect(fixture.nativeElement.querySelector('.ai-preview').textContent).toContain(
      'PDF-Seite 20',
    );
    expect(fixture.nativeElement.querySelector('.ai-preview').textContent).not.toContain('Lösung:');
    component.importAi();
    expect(component.questions).toEqual([existing]);
    component.aiReviewed = true;
    component.importAi();
    component.importAi();
    expect(component.questions).toHaveLength(2);
    expect(component.questions[0]).toBe(existing);
    expect(component.questions[1].typ).toBe('JUST_ONE');
    expect(component.questions[1].antwortmoeglichkeiten.map((option) => option.text)).toEqual(
      clueProposal.proposal.cards.map((card) => card.word),
    );
    const download = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:ki-vorschlag');
    const revoke = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      expect(this.download).toBe('clue-jam-ki-vorschlag.json');
    });
    try {
      component.downloadAi();
      const blob = download.mock.calls[0][0] as Blob;
      expect(blob.type).toBe('application/json');
      const text = await new Promise<string>((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(String(reader.result));
        reader.onerror = reject;
        reader.readAsText(blob);
      });
      expect(JSON.parse(text)).toEqual(clueProposal);
      expect(click).toHaveBeenCalledOnce();
      expect(revoke).toHaveBeenCalledWith('blob:ki-vorschlag');
    } finally {
      download.mockRestore();
      revoke.mockRestore();
      click.mockRestore();
    }
    expect(TestBed.inject(GameRestService).createGame).not.toHaveBeenCalled();
    await component.submit();
    expect(TestBed.inject(GameRestService).createGame).toHaveBeenCalledWith(
      expect.objectContaining({ spiel_typ: 'JustOne', fragen: component.questions }),
    );
  });

  it('downloads the Clue Jam CSV template and imports multiple complete cards', async () => {
    component.selectGameType('just-one');
    const download = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:spiel-vorlage');
    const revoke = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      expect(this.download).toBe('clue-jam-vorlage.csv');
    });
    try {
      component.downloadTemplate();
      const blob = download.mock.calls[0][0] as Blob;
      expect(blob.type).toContain('text/csv');
      const template = await new Promise<string>((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(String(reader.result));
        reader.onerror = reject;
        reader.readAsText(blob);
      });
      expect(template.trim().split(/\r?\n/)).toHaveLength(13);
      const csv = template;
      await component.readCsv({
        target: { files: [{ size: csv.length, text: async () => csv }] },
      } as unknown as Event);
      expect(component.questions.map((card) => card.frage)).toEqual(['Schule', 'Küche']);
      expect(component.questions.every((card) => card.antwortmoeglichkeiten.length === 6)).toBe(
        true,
      );
      expect(component.csvMessage).toContain('2 Kategorien hinzugefügt');
      expect(TestBed.inject(GameRestService).createGame).not.toHaveBeenCalled();
    } finally {
      download.mockRestore();
      revoke.mockRestore();
      click.mockRestore();
    }
  });

  it('shows real intermediate card counts without making a partial proposal importable', async () => {
    openContents();
    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    let emit!: (event: AiEvent) => void;
    let finish!: () => void;
    vi.mocked(TestBed.inject(ApiService).stream).mockImplementation((_path, _body, notify) => {
      emit = notify as typeof emit;
      return new Promise<void>((resolve) => {
        finish = resolve;
      });
    });
    const generating = component.generateAi();
    await vi.waitFor(() => expect(emit).toBeDefined());
    emit({ type: 'progress', progress: { stage: 'PREPARING', cards: 0 } });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('progress').hasAttribute('value')).toBe(false);
    emit({
      type: 'progress',
      progress: { stage: 'GENERATING', cards: 5, batch: 2, batches: 3 },
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('progress').value).toBe(5);
    expect(fixture.nativeElement.querySelector('#ai-progress-status').textContent).toContain(
      '5 von 12',
    );
    expect(fixture.nativeElement.querySelector('#ai-progress-status').textContent).toContain(
      'Abschnitt 2 von 3',
    );
    emit({
      type: 'progress',
      progress: { stage: 'GENERATING', cards: 5, batch: 2, batches: 3, retry: true },
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#ai-progress-status').textContent).toContain(
      'Karten werden erneut erzeugt',
    );
    expect(fixture.nativeElement.querySelector('progress').value).toBe(5);
    expect(component.aiResult()).toBeNull();
    emit({ type: 'progress', progress: { stage: 'VALIDATING', cards: 12 } });
    expect(component.aiResult()).toBeNull();
    expect(component.aiBusy()).toBe(true);
    emit({ type: 'complete', result: proposal });
    finish();
    await generating;
    expect(component.aiProgress()?.stage).toBe('COMPLETED');
    expect(component.aiResult()).toEqual(proposal);
    expect(TestBed.inject(GameRestService).createGame).not.toHaveBeenCalled();
  });

  it('cancels the request, preserves questions and can retry from zero', async () => {
    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    component.questions[0].frage = 'Vorhandene Frage';
    const stream = vi.mocked(TestBed.inject(ApiService).stream);
    stream.mockImplementation(
      (_path, _body, _notify, signal) =>
        new Promise((_resolve, reject) => {
          signal.addEventListener('abort', () => reject(signal.reason), { once: true });
        }),
    );
    const generating = component.generateAi();
    await vi.waitFor(() => expect(stream).toHaveBeenCalledTimes(1));
    component.cancelAi();
    await generating;
    expect(component.aiProgress()?.stage).toBe('CANCELLED');
    expect(component.aiError()).toBe('');
    expect(component.aiBusy()).toBe(false);
    expect(component.aiResult()).toBeNull();
    expect(component.questions[0].frage).toBe('Vorhandene Frage');
    stream.mockImplementation(async (_path, _body, notify) => {
      (notify as (event: AiEvent) => void)({ type: 'complete', result: proposal });
    });
    await component.generateAi();
    expect(component.aiProgress()?.stage).toBe('COMPLETED');
  });

  it('rejects premature stream completion and reports validation errors instead of success', async () => {
    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    const stream = vi.mocked(TestBed.inject(ApiService).stream);
    stream.mockResolvedValue(undefined);
    await component.generateAi();
    expect(component.aiError()).toContain('vorzeitig beendet');
    stream.mockImplementation(async (_path, _body, notify) => {
      (notify as (event: AiEvent) => void)({
        type: 'error',
        message: 'Quellenzitat passt nicht',
        status: 502,
      });
    });
    await component.generateAi();
    expect(component.aiError()).toBe('Quellenzitat passt nicht');
    expect(component.aiResult()).toBeNull();
    expect(component.aiBusy()).toBe(false);
  });

  it('aborts an active request when leaving the editor', async () => {
    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    let activeSignal!: AbortSignal;
    vi.mocked(TestBed.inject(ApiService).stream).mockImplementation(
      (_path, _body, _notify, signal) => {
        activeSignal = signal;
        return new Promise((_resolve, reject) =>
          signal.addEventListener('abort', () => reject(signal.reason)),
        );
      },
    );
    const generating = component.generateAi();
    await vi.waitFor(() => expect(activeSignal).toBeDefined());
    fixture.destroy();
    await generating;
    expect(activeSignal.aborted).toBe(true);
    expect(component.aiResult()).toBeNull();
  });
});
