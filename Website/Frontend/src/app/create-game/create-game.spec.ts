import { ComponentFixture, TestBed } from '@angular/core/testing';

import { AiClueProposal, AiProposal, CreateGame } from './create-game';
import { AiJob, AiJobRequest, AiJobsService } from '../ai-jobs.service';
import { AiJobs } from '../ai-jobs/ai-jobs';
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
          { path: 'aiJobs', component: AiJobs },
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

    view.querySelector<HTMLButtonElement>('[aria-label="Schlagwort Python hinzufügen"]')!.click();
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
    view.querySelector<HTMLButtonElement>('[aria-label="Schlagwort Python entfernen"]')!.click();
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
    await click('Zu meinen Fragekarten');
    expect(element.ownerDocument.activeElement).toBe(
      element.querySelector('[data-editor-heading]'),
    );
    fillFirstBrainQuestion(component);
    await click('Fragekarte hinzufügen');
    const incomplete = component.questions[1];
    await click('Weiter zur Prüfung');

    expect(element.querySelector<HTMLButtonElement>('button[type="submit"]')?.disabled).toBe(true);
    expect(element.querySelector('.studio-status')?.textContent).toContain('1 Karte ist');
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
      '2 von 2 Fragekarten vollständig',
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
    expect(section.querySelector('h3')?.textContent).toBe('Mit KI Fragekarten aus PDFs erstellen');
    expect(section.querySelector('input[type="file"]')).not.toBeNull();
    const options = section.nextElementSibling as HTMLDetailsElement;
    expect(options.open).toBe(false);
    expect(options.querySelector('[name="creationMode"]')).not.toBeNull();
    expect(options.querySelector('input[accept=".csv,text/csv"]')).not.toBeNull();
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
  it('imports all twelve cards once without saving or overwriting existing questions', () => {
    component.questions[0].frage = 'Vorhandene Frage';
    component.aiResult.set(proposal);
    component.importAi();
    component.importAi();
    expect(component.questions).toHaveLength(2);
    expect(component.questions[0].frage).toBe('Vorhandene Frage');
    expect(component.questions[1].karten).toHaveLength(12);
    expect(component.questions[1].karten?.[1].loesung).toBe(false);
    expect(component.questionOrigin(component.questions[1])).toBe(proposal.filename);
    expect(TestBed.inject(GameRestService).createGame).not.toHaveBeenCalled();
  });

  function importProposal(result = proposal): void {
    component.aiResult.set(result);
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
    expect(component.questionOrigin(generated)).toBe(proposal.filename);
    expect(TestBed.inject(AiJobsService).jobs()).toEqual([]);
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

  it('imports all three Brain 12 modes from one file and submits the reviewed game', async () => {
    component.selectBrainMode('FREE_TEXT');
    openContents();
    const csv = csvTemplate('MIXED');
    await component.readCsv({
      target: {
        files: [{ name: 'brain12-gemischt.csv', size: csv.length, text: async () => csv }],
      },
    } as unknown as Event);
    expect(component.csvMessage).toContain('3 Fragekarten hinzugefügt');
    expect(component.questions.map((question) => question.typ)).toEqual([
      'TRUE_FALSE',
      'FREE_TEXT',
      'ORDERING',
    ]);
    expect(component.questions.every((question) => question.karten?.length === 12)).toBe(true);

    const ranks = component.questions[2].karten!;
    component.openQuestion(component.questions[2]);
    fixture.detectChanges();
    await fixture.whenStable();
    const inputs = fixture.nativeElement.querySelectorAll(
      '.question-panel input[type="number"]',
    ) as NodeListOf<HTMLInputElement>;
    expect(inputs).toHaveLength(12);
    inputs[0].value = '1';
    inputs[0].dispatchEvent(new Event('input'));
    inputs[1].value = '12';
    inputs[1].dispatchEvent(new Event('input'));
    expect(ranks.slice(0, 2).map((card) => card.loesung)).toEqual([1, 12]);

    component.goToStep(3);
    fixture.detectChanges();
    const review = fixture.nativeElement.querySelector('.review-list') as HTMLElement;
    expect(review.textContent).toContain('Wahr oder falsch');
    expect(review.textContent).toContain('Konkrete Antwort');
    expect(review.textContent).toContain('Reihenfolge');
    expect(component.canSave).toBe(true);
    await component.submit();

    const games = TestBed.inject(GameRestService);
    expect(games.createGame).toHaveBeenCalledTimes(1);
    const sent = vi.mocked(games.createGame).mock.calls[0][0];
    const blocks = sent.fragen!;
    expect(blocks.map((question) => question.typ)).toEqual(['TRUE_FALSE', 'FREE_TEXT', 'ORDERING']);
    expect(blocks.map((question) => question.karten!.length)).toEqual([12, 12, 12]);
    expect(blocks.map((question) => question.karten![0].loesung)).toEqual([true, '25', 1]);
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
    expect(component.csvMessage).toContain('2 Fragekarten hinzugefügt');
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
  it('queues several PDFs as one batch with independent block counts and ranges', async () => {
    const first = new File(['PDF A'], 'a.pdf');
    const second = new File(['PDF B'], 'b.pdf');
    component.chooseAiPdf({ target: { files: [first, second] } } as unknown as Event);
    expect(component.aiSelections).toHaveLength(2);
    component.aiSelections[0].questionCount = 3;
    component.aiSelections[1].questionCount = 2;
    component.aiSelections[1].pageScope = 'range';
    component.aiSelections[1].pages = '2-4';
    expect(component.aiTotalQuestions).toBe(5);
    const api = vi.mocked(TestBed.inject(ApiService).request);
    const jobs: AiJob[] = Array.from({ length: 5 }, (_, index) => ({
      id: 'block-' + index, kind: 'BRAIN_12', draftId: 'draft',
      gameTitle: 'Spiel', filename: index < 3 ? first.name : second.name,
      uploadId: index < 3 ? 'upload-a' : 'upload-b',
      blockNumber: index < 3 ? index + 1 : index - 2,
      blockCount: index < 3 ? 3 : 2, status: 'QUEUED',
    }));
    api.mockResolvedValueOnce({ sourceId: 'source-a', pageCount: 40 })
      .mockResolvedValueOnce({ sourceId: 'source-b', pageCount: 100 })
      .mockResolvedValueOnce(jobs);
    await component.generateAi();
    expect(api.mock.calls[0]).toEqual(['/api/ai/smart10/jobs/sources', {
      filename: 'a.pdf', pdfBase64: 'UERGIEE=',
    }]);
    expect(api.mock.calls[1]).toEqual(['/api/ai/smart10/jobs/sources', {
      filename: 'b.pdf', pdfBase64: 'UERGIEI=', pages: '2-4',
    }]);
    expect(api.mock.calls[2]).toEqual(['/api/ai/smart10/jobs/batch', expect.objectContaining({
      kind: 'BRAIN_12',
      sources: [{ sourceId: 'source-a', questionCount: 3 }, { sourceId: 'source-b', questionCount: 2 }],
    })]);
    expect(component.aiJobs.activeCount()).toBe(2);
    expect(component.aiJobs.uploadGroups().map(group => group.jobs.length)).toEqual([3, 2]);
    expect(component.aiSelections).toHaveLength(0);
    expect(component.aiNotice()).toContain('5 Fragekarten');
  });

  it('continues preparing and queuing PDFs when the teacher navigates to AI jobs', async () => {
    const harness = await RouterTestingHarness.create('/createGame');
    const editor = harness.routeDebugElement!.componentInstance as CreateGame;
    editor.gameName = 'Mehrere PDFs';
    editor.chooseAiPdf({ target: { files: [
      new File(['PDF A'], 'a.pdf'), new File(['PDF B'], 'b.pdf'),
    ] } } as unknown as Event);
    editor.aiSelections[0].questionCount = 2;
    const api = vi.mocked(TestBed.inject(ApiService).request);
    let resolveFirst!: (source: { sourceId: string; pageCount: number }) => void;
    const waiting = new Promise<{ sourceId: string; pageCount: number }>(
      resolve => { resolveFirst = resolve; },
    );
    let stages = 0;
    api.mockImplementation(async (path, body) => {
      if (path.endsWith('/sources')) {
        return ++stages === 1 ? waiting : { sourceId: 'b', pageCount: 20 };
      }
      if (path.endsWith('/batch')) {
        const batch = body as { draftId: string };
        return [
          { id: 'a1', uploadId: 'a', blockNumber: 1, blockCount: 2, kind: 'BRAIN_12',
            gameTitle: 'Mehrere PDFs', draftId: batch.draftId, filename: 'a.pdf', status: 'QUEUED' },
          { id: 'a2', uploadId: 'a', blockNumber: 2, blockCount: 2, kind: 'BRAIN_12',
            gameTitle: 'Mehrere PDFs', draftId: batch.draftId, filename: 'a.pdf', status: 'QUEUED' },
          { id: 'b1', uploadId: 'b', blockNumber: 1, blockCount: 1, kind: 'BRAIN_12',
            gameTitle: 'Mehrere PDFs', draftId: batch.draftId, filename: 'b.pdf', status: 'QUEUED' },
        ];
      }
      return [];
    });
    const running = editor.generateAi();
    await vi.waitFor(() => expect(stages).toBe(1));
    await harness.navigateByUrl('/aiJobs');
    expect(harness.routeNativeElement?.textContent).toContain('werden eingelesen');
    resolveFirst({ sourceId: 'a', pageCount: 40 });
    await running;
    harness.detectChanges();
    expect(harness.routeNativeElement?.textContent).toContain('2 von 5 PDFs in Bearbeitung');
    expect(harness.routeNativeElement?.querySelectorAll('.job-group')).toHaveLength(2);
    expect(harness.routeNativeElement?.textContent).toContain('Fragekarte 2 von 2');
  });

  it('rejects a combined page count over 200 and releases staged sources without creating jobs', async () => {
    component.chooseAiPdf({ target: { files: [
      new File(['PDF A'], 'a.pdf'), new File(['PDF B'], 'b.pdf'),
    ] } } as unknown as Event);
    const api = vi.mocked(TestBed.inject(ApiService).request);
    api.mockResolvedValueOnce({ sourceId: 'source-a', pageCount: 101 })
      .mockResolvedValueOnce({ sourceId: 'source-b', pageCount: 100 })
      .mockResolvedValue(undefined);
    await component.generateAi();
    expect(component.aiError()).toContain('200 Seiten');
    expect(api.mock.calls.some(([path]) => path.endsWith('/batch'))).toBe(false);
    expect(api).toHaveBeenCalledWith('/api/ai/smart10/jobs/sources/source-a', undefined, 'DELETE');
    expect(api).toHaveBeenCalledWith('/api/ai/smart10/jobs/sources/source-b', undefined, 'DELETE');
    expect(component.aiJobs.activeCount()).toBe(0);
    expect(component.aiSelections).toHaveLength(2);
  });

  it('keeps content on generation failure and rejects oversized PDFs', async () => {
    const file = new File(['PDF'], 'unterricht.pdf', { type: 'application/pdf' });
    component.chooseAiPdf({ target: { files: [file] } } as unknown as Event);
    vi.mocked(TestBed.inject(ApiService).request).mockRejectedValue(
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
  it('keeps an upload on navigation and opens its completed proposal in the original draft', async () => {
    const harness = await RouterTestingHarness.create('/createGame');
    const editor = harness.routeDebugElement!.componentInstance as CreateGame;
    editor.gameName = 'Mein Unterrichtsspiel';
    editor.goToStep(2);
    fillFirstBrainQuestion(editor);
    const original = editor.questions[0];
    editor.aiFile = new File(['PDF'], 'unterricht.pdf');
    editor.aiPageScope = 'range';
    editor.aiPages = '2-3';
    const api = vi.mocked(TestBed.inject(ApiService).request);
    const job: AiJob = {
      id: 'bg-job',
      kind: 'BRAIN_12',
      draftId: '',
      gameTitle: editor.gameName,
      filename: 'unterricht.pdf',
      status: 'QUEUED',
      canReuseSource: true,
      pages: '2-3',
    };
    api.mockImplementation(async (path, body) => {
      if (path === '/api/ai/smart10/jobs') {
        if (!body) return [job];
        job.draftId = (body as AiJobRequest).draftId;
        return job;
      }
      return { ...job, status: 'COMPLETED', result: { ...proposal, sourceId: 'pdf-source' } };
    });

    await editor.generateAi();
    expect(api).toHaveBeenCalledWith(
      '/api/ai/smart10/jobs',
      expect.objectContaining({
        kind: 'BRAIN_12',
        gameTitle: 'Mein Unterrichtsspiel',
        input: expect.objectContaining({
          filename: 'unterricht.pdf',
          pdfBase64: 'UERG',
          pages: '2-3',
        }),
      }),
    );
    expect(editor.aiResult()).toBeNull();
    await harness.navigateByUrl('/aiJobs');
    expect(api.mock.calls.every((args) => args[2] !== 'DELETE')).toBe(true);
    const restored = await harness.navigateByUrl('/createGame?aiJob=bg-job', CreateGame);
    await vi.waitFor(() => expect(restored.aiResult()).not.toBeNull());
    expect(restored.step()).toBe(2);
    expect(restored.questions).toEqual([original]);
    expect(restored.aiFile).toBeNull();
    restored.importAi();
    expect(restored.questionOrigin(restored.questions[1])).toBe(proposal.filename + ' · S. 2-3');
    expect(restored.questions.map((question) => question.frage)).toEqual([
      original.frage,
      proposal.proposal.question,
    ]);
    expect(api.mock.calls.every((args) => args[2] !== 'DELETE')).toBe(true);
    expect(TestBed.inject(AiJobsService).isImported(job)).toBe(true);

    await restored.generateAi(job.id);
    expect(api).toHaveBeenCalledWith(
      '/api/ai/smart10/jobs',
      expect.objectContaining({
        kind: 'BRAIN_12',
        sourceJobId: job.id,
        input: {
          exclude: {
            questions: [original.frage, proposal.proposal.question],
            statements: [
              ...original.karten!.map((card) => card.text),
              ...proposal.proposal.cards.map((card) => card.statement),
            ],
          },
        },
      }),
    );
  });

  it('resumes a running game draft and queues the same or another PDF before the first block completes', async () => {
    const harness = await RouterTestingHarness.create('/createGame');
    const editor = harness.routeDebugElement!.componentInstance as CreateGame;
    editor.gameName = 'Mein offenes Spiel';
    editor.goToStep(2);
    fillFirstBrainQuestion(editor);
    const original = editor.questions[0];
    const api = vi.mocked(TestBed.inject(ApiService).request);
    const firstJob: AiJob = {
      id: 'first-job',
      kind: 'BRAIN_12',
      filename: 'eins.pdf',
      draftId: '',
      gameTitle: editor.gameName,
      status: 'RUNNING',
      canReuseSource: true,
      pages: '3-5',
      progress: { stage: 'GENERATING', cards: 4 },
    };
    let posts = 0;
    api.mockImplementation(async (path, body, method) => {
      if (method === 'DELETE') return undefined;
      if (path === '/api/ai/smart10/jobs/first-job') return firstJob;
      if (!body) return [firstJob];
      const submission = body as AiJobRequest;
      firstJob.draftId = submission.draftId;
      return ++posts === 1
        ? firstJob
        : {
            ...firstJob,
            id: 'job-' + posts,
            filename: submission.input.filename ?? firstJob.filename,
            status: 'QUEUED',
          };
    });
    editor.aiFile = new File(['PDF'], 'eins.pdf');
    await editor.generateAi();
    await harness.navigateByUrl('/aiJobs');
    expect(harness.routeNativeElement?.textContent).toContain('Spiel weiterbearbeiten');
    expect(harness.routeNativeElement?.querySelector('progress')?.getAttribute('value')).toBe('4');

    const resumed = await harness.navigateByUrl('/createGame?aiJob=first-job', CreateGame);
    await vi.waitFor(() => expect(resumed.step()).toBe(2));
    harness.detectChanges();
    expect(resumed.questions).toEqual([original]);
    expect(resumed.aiResult()).toBeNull();
    expect(resumed.aiPageScope).toBe('range');
    expect(resumed.aiPages).toBe('3-5');
    expect(harness.routeNativeElement?.textContent).toContain('Seiten 3-5');
    expect(harness.routeNativeElement?.querySelector('progress')?.getAttribute('value')).toBe('4');
    expect(harness.routeNativeElement?.textContent).toContain(
      'Weitere Fragekarte aus diesem PDF erstellen',
    );

    await resumed.generateAi('first-job');
    resumed.aiFile = new File(['ANDERES PDF'], 'zwei.pdf');
    await resumed.generateAi();
    const bodies = api.mock.calls
      .filter(([path, body]) => path === '/api/ai/smart10/jobs' && !!body)
      .map(([, body]) => body as AiJobRequest);
    expect(bodies).toHaveLength(3);
    expect(bodies.every((body) => body.draftId === firstJob.draftId)).toBe(true);
    expect(bodies[1].sourceJobId).toBe(firstJob.id);
    expect(bodies[1].input.pdfBase64).toBeUndefined();
    expect(bodies[2].sourceJobId).toBeUndefined();
    expect(bodies[2].input.filename).toBe('zwei.pdf');
    resumed.goToStep(1);
    api.mockRejectedValueOnce(new Error('Abbruch fehlgeschlagen'));
    await resumed.cancelAiJob('first-job');
    harness.detectChanges();
    expect(harness.routeNativeElement?.querySelector('[role="alert"]')?.textContent).toContain(
      'Abbruch fehlgeschlagen',
    );
    await resumed.cancelAiJob('first-job');
    expect(api).toHaveBeenCalledWith('/api/ai/smart10/jobs/first-job', undefined, 'DELETE');
  });

  it.each(['change source', 'save copy', 'newer saved copy'] as const)(
    'opens a completed job in its own copy draft after %s',
    async (action) => {
      const library = (id: string, questionId: number) => ({
        id,
        spiel_typ: 'Smart10',
        name: id,
        lehrer: 'Lehrkraft',
        zweige: [],
        gespielte_runden: 0,
        fragen: [
          {
            id: questionId,
            typ: 'TRUE_FALSE',
            frage: id,
            antwortmoeglichkeiten: [],
            karten: proposal.proposal.cards.map((card) => ({
              position: card.position,
              loesung: card.answer,
              text: 'Quelle: ' + card.statement,
            })),
          },
        ],
      });
      const first = library('Vorlage A', 31);
      const second = library('Vorlage B', 41);
      const games = TestBed.inject(GameRestService);
      vi.mocked(games.getPublicGames).mockResolvedValue([first, second]);
      const savedGame = {
        ...first,
        id: 'neue-kopie',
        currentVersionId: 'v1',
        fragen: first.fragen.map((question) => ({ ...question, id: 700 })),
      };
      vi.mocked(games.copyGame).mockResolvedValue({
        ...savedGame,
        fragen: savedGame.fragen.map((question) => ({ ...question, karten: [] })),
      });

      const job: AiJob = {
        id: 'copy-job',
        kind: 'BRAIN_12',
        draftId: '',
        gameTitle: 'Vorlage A (Kopie)',
        filename: 'unterricht.pdf',
        status: 'QUEUED',
      };
      vi.mocked(TestBed.inject(ApiService).request).mockImplementation(async (path, body) => {
        if (path === '/api/ai/smart10/jobs') {
          if (!body) return [];
          job.draftId = (body as AiJobRequest).draftId;
          return job;
        }
        if (path === '/api/games/neue-kopie/editor') return action === 'newer saved copy'
          ? { ...savedGame, currentVersionId: 'v2', name: 'Neue Version' }
          : savedGame;
        if (path.endsWith('/library')) return path.includes('Vorlage%20A') ? first : second;
        return { ...job, status: 'COMPLETED', result: proposal };
      });

      const harness = await RouterTestingHarness.create('/createGame?copyGame=Vorlage%20A');
      const editor = harness.routeDebugElement!.componentInstance as CreateGame;
      await vi.waitFor(() => expect(editor.copyLoaded).toBe(true));
      editor.aiFile = new File(['PDF'], 'unterricht.pdf');
      await editor.generateAi();
      if (action === 'change source') {
        editor.selectSource(second.id);
        await editor.loadLibrary();
        expect(editor.questions[0].id).toBe(41);
      } else {
        expect(editor.canSave).toBe(true);
        await editor.submit();
        expect(games.copyGame).toHaveBeenCalledWith(
          first.id,
          expect.objectContaining({ aiDraftId: job.draftId }),
        );
      }
      await harness.navigateByUrl('/aiJobs');
      const opened = await harness.navigateByUrl('/createGame?aiJob=copy-job', CreateGame);
      await vi.waitFor(() => expect(opened.aiResult()).toEqual(proposal));
      expect(opened.questions[0].frage).toBe(first.id);
      if (action === 'change source') {
        expect(opened.selectedGameId).toBe(first.id);
        expect(opened.questions[0].id).toBe(31);
      } else {
        expect(opened.questions[0].id).toBe(700);
        expect(opened.questions[0].karten).toHaveLength(12);
        if (action === 'newer saved copy') expect(opened.gameName).toBe('Neue Version');
        opened.importAi();
        await opened.submit();
        expect(games.updateGame).toHaveBeenCalledWith(
          'neue-kopie',
          expect.objectContaining({
            fragen: [expect.objectContaining({ id: 700 }), expect.anything()],
          }),
        );
      }
    },
  );

  it('opens a saved Brain 12 game for an associated job without a browser draft', async () => {
    const saved: Game = {
      id: 'gespeichert',
      spiel_typ: 'Smart10',
      lehrer: 'Lehrkraft',
      zweige: [],
      gespielte_runden: 0,
      name: 'Bereits gespeichertes Spiel',
      status: 'PRIVATE',
      fragen: [
        {
          id: 42,
          typ: 'FREE_TEXT',
          frage: 'Vorhandene Frage',
          antwortmoeglichkeiten: [],
          karten: Array.from({ length: 12 }, (_, i) => ({
            position: i + 1,
            text: 'Aufgabe ' + i,
            loesung: 'Antwort ' + i,
          })),
        },
      ],
    };
    const job: AiJob = {
      id: 'fertig',
      kind: 'BRAIN_12',
      draftId: 'neuer-tab',
      gameId: saved.id,
      gameTitle: saved.name,
      filename: 'unterricht.pdf',
      status: 'COMPLETED',
      result: proposal,
    };
    const api = vi.mocked(TestBed.inject(ApiService).request);
    api.mockImplementation(async (path) => (path.endsWith('/editor') ? saved : job));
    const harness = await RouterTestingHarness.create(
      '/createGame?editGame=gespeichert&aiJob=fertig',
    );
    const editor = harness.routeDebugElement!.componentInstance as CreateGame;
    await vi.waitFor(() => expect(editor.aiResult()).toEqual(proposal));
    expect(api).toHaveBeenCalledWith('/api/games/gespeichert/editor');
    expect(editor.gameName).toBe(saved.name);
    expect(editor.questions[0].karten?.[0].loesung).toBe('Antwort 0');
    editor.importAi();
    editor.selectBrainMode('ORDERING');
    expect(editor.questions.map((question) => question.typ)).toEqual(['FREE_TEXT', 'TRUE_FALSE']);
    await editor.submit();
    const games = TestBed.inject(GameRestService);
    expect(games.createGame).not.toHaveBeenCalled();
    expect(games.updateGame).toHaveBeenCalledWith(
      saved.id,
      expect.objectContaining({
        aiDraftId: job.draftId,
        aiImportedJobIds: [job.id],
        fragen: [
          expect.objectContaining({ id: 42 }),
          expect.objectContaining({ typ: 'TRUE_FALSE' }),
        ],
      }),
    );
  });

  it('opens the saved game without reoffering an applied job after reload', async () => {
    const saved: Game = {
      id: 'saved', spiel_typ: 'Smart10', lehrer: 'Lehrkraft',
      name: 'Gespeichert', zweige: [], gespielte_runden: 0,
      fragen: [{
        id: 1, typ: 'TRUE_FALSE', frage: 'Gespeicherte Frage',
        antwortmoeglichkeiten: [], karten: proposal.proposal.cards.map(card => ({
          position: card.position, text: card.statement, loesung: card.answer,
        })),
      }],
    };
    const job: AiJob = {
      id: 'applied', kind: 'BRAIN_12', draftId: 'draft', gameId: saved.id,
      gameTitle: saved.name, filename: 'unterricht.pdf',
      status: 'COMPLETED', applied: true, result: proposal,
    };
    vi.mocked(TestBed.inject(ApiService).request).mockImplementation(
      async path => path.endsWith('/editor') ? saved : job,
    );
    const harness = await RouterTestingHarness.create('/createGame?editGame=saved&aiJob=applied');
    const editor = harness.routeDebugElement!.componentInstance as CreateGame;
    await vi.waitFor(() => expect(editor.gameName).toBe(saved.name));
    expect(editor.aiResult()).toBeNull();
    expect(editor.questions).toHaveLength(1);
    expect(editor.aiJobs.isImported(job)).toBe(true);
  });

  it('saves metadata of a legacy game without submitting its questions for replacement', async () => {
    const legacy: Game = {
      id: 'alt',
      spiel_typ: 'Quizbattle',
      lehrer: 'Lehrkraft',
      name: 'Alt',
      zweige: [],
      status: 'PUBLIC',
      gespielte_runden: 0,
      fragen: [
        { id: 8, typ: 'single_choice', frage: 'Historische Frage', antwortmoeglichkeiten: [] },
      ],
    };
    vi.mocked(TestBed.inject(ApiService).request).mockResolvedValue(legacy);
    const harness = await RouterTestingHarness.create('/createGame?editGame=alt');
    const editor = harness.routeDebugElement!.componentInstance as CreateGame;
    await vi.waitFor(() => expect(editor.legacyEdit).toBe(true));
    editor.gameName = 'Neuer Titel';
    editor.goToStep(2);
    expect(editor.step()).toBe(3);
    await editor.submit();
    expect(TestBed.inject(GameRestService).updateGame).toHaveBeenCalledWith('alt', {
      metadataOnly: true,
      name: 'Neuer Titel',
      beschreibung: '',
      fach: '',
      tags: [],
      status: 'PUBLIC',
    });
  });

  it('includes manually cleared cards in the queued exclusions and blocks their reimport', async () => {
    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    component.questions[0].frage = 'Manuelle Frage';
    component.questions[0].karten![0].text = 'AUSSAGE 1!';
    component.clearCard(component.questions[0], component.questions[0].karten![0]);
    const api = vi.mocked(TestBed.inject(ApiService).request);
    api.mockResolvedValue({
      id: 'new-job',
      status: 'QUEUED',
      kind: 'BRAIN_12',
      filename: 'unterricht.pdf',
    });
    await component.generateAi();
    expect(api).toHaveBeenCalledWith(
      '/api/ai/smart10/jobs',
      expect.objectContaining({
        input: expect.objectContaining({
          exclude: { questions: ['Manuelle Frage'], statements: ['AUSSAGE 1!'] },
        }),
      }),
    );
    importProposal();
    expect(component.aiError()).toContain('bereits verwendete Frage oder Aussage');
    expect(component.questions).toHaveLength(1);
  });

  it('defaults to the whole PDF and exposes the optional range in the editor', async () => {
    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    openContents();
    await fixture.whenStable();
    const scope = fixture.nativeElement.querySelector('[name=aiPageScope]') as HTMLSelectElement;
    expect(scope.value).toBe('all');
    expect(fixture.nativeElement.querySelector('[name=aiPages]')).toBeNull();

    component.aiFile = new File(['PDF'], 'unterricht.pdf');
    const api = vi.mocked(TestBed.inject(ApiService).request);
    api.mockResolvedValue({ id: 'new-job', status: 'QUEUED', kind: 'BRAIN_12' });
    await component.generateAi();
    expect(api.mock.calls[0][1]).toMatchObject({
      input: { filename: 'unterricht.pdf', pdfBase64: 'UERG' },
    });
    expect((api.mock.calls[0][1] as AiJobRequest).input.pages).toBeUndefined();

    component.aiFile = new File(['PDF'], 'weitere.pdf');
    fixture.detectChanges();
    await fixture.whenStable();
    const nextScope = fixture.nativeElement.querySelector(
      '[name=aiPageScope]',
    ) as HTMLSelectElement;
    nextScope.value = 'range';
    nextScope.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('[name=aiPages]')).not.toBeNull();
    await component.generateAi();
    expect(api).toHaveBeenCalledTimes(1);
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
    expect(TestBed.inject(AiJobsService).jobs()).toEqual([]);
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
    const api = vi.mocked(TestBed.inject(ApiService).request);
    api.mockResolvedValue({ id: 'clue-job', status: 'QUEUED', kind: 'CLUE_JAM' });
    await component.generateAi();
    expect(api).toHaveBeenCalledWith(
      '/api/ai/smart10/jobs',
      expect.objectContaining({
        kind: 'CLUE_JAM',
        input: {
          filename: 'unterricht.pdf', pdfBase64: 'UERG',
          exclude: {
            questions: ['Vorhandene Karte'],
            statements: Array.from({ length: 6 }, (_, index) => 'Begriff ' + index),
          },
        },
      }),
    );
    component.aiResult.set({
      ...clueProposal,
      proposal: {
        ...clueProposal.proposal,
        cards: clueProposal.proposal.cards.map((card, index) =>
          index === 0 ? { ...card, word: 'Begriff 0' } : card),
      },
    });
    component.importAi();
    expect(component.aiError()).toContain('bereits verwendetes');
    expect(component.questions).toHaveLength(1);
    component.aiResult.set(clueProposal);
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelectorAll('.ai-cards li')).toHaveLength(6);
    const closedSource = fixture.nativeElement.querySelector(
      '.ai-cards details',
    ) as HTMLDetailsElement;
    expect(closedSource.open).toBe(false);
    expect(closedSource.querySelector('blockquote')?.textContent).toContain('Ein Zitat zu');
    expect(fixture.nativeElement.querySelector('[name="aiReviewed"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('.ai-preview').textContent).toContain('S. 20');
    expect(fixture.nativeElement.querySelector('.ai-preview').textContent).not.toContain('Lösung:');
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
      expect(component.csvMessage).toContain('2 Begriffskarten hinzugefügt');
      expect(TestBed.inject(GameRestService).createGame).not.toHaveBeenCalled();
    } finally {
      download.mockRestore();
      revoke.mockRestore();
      click.mockRestore();
    }
  });
});
