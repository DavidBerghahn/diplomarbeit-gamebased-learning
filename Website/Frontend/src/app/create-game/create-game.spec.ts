import { ComponentFixture, TestBed } from '@angular/core/testing';

import { AiProposal, CreateGame } from './create-game';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { MyGames } from '../my-games/my-games';
import { GameRestService } from '../game-rest.service';
import { ApiService } from '../api.service';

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
            createGame: vi.fn().mockImplementation(async (game) => game),
            getMyGames: vi.fn().mockResolvedValue([]),
          },
        },
        {
          provide: ApiService,
          useValue: { request: vi.fn() },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(CreateGame);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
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

  it('opens the refreshed personal library with a dismissible success notice after saving', async () => {
    const harness = await RouterTestingHarness.create('/createGame');
    const editor = harness.routeDebugElement!.componentInstance as CreateGame;
    editor.gameName = 'Neues Spiel';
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
    expect(harness.routeNativeElement?.querySelector('[role="status"]')?.textContent).toContain('Spiel erstellt!');
    (harness.routeNativeElement?.querySelector('.success-notice button') as HTMLButtonElement).click();
    harness.detectChanges();
    expect(harness.routeNativeElement?.querySelector('[role="status"]')).toBeNull();

    await harness.navigateByUrl('/createGame');
    await harness.navigateByUrl('/myGames');
    expect(harness.routeNativeElement?.querySelector('[role="status"]')).toBeNull();
  });

  it('keeps the editor open with its content and error when saving fails', async () => {
    component.gameName = 'Nicht gespeichertes Spiel';
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');
    vi.mocked(TestBed.inject(GameRestService).createGame).mockRejectedValue(new Error('Speichern fehlgeschlagen'));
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
    component.chooseAiPdf({
      target: { files: [new File([new Uint8Array(6 * 1024 * 1024)], 'large.pdf')] },
    } as unknown as Event);
    expect(component.aiFile).toBeNull();
  });
  it('uploads the selected PDF and pages and shows source evidence before import', async () => {
    component.chooseAiPdf({
      target: { files: [new File(['PDF'], 'unterricht.pdf')] },
    } as unknown as Event);
    component.aiPages = '2-3';
    vi.mocked(TestBed.inject(ApiService).request).mockResolvedValue(proposal);
    await component.generateAi();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(TestBed.inject(ApiService).request).toHaveBeenCalledWith('/api/ai/smart10', {
      filename: 'unterricht.pdf',
      pdfBase64: 'UERG',
      pages: '2-3',
    });
    expect(fixture.nativeElement.querySelectorAll('.ai-cards li')).toHaveLength(12);
    expect(fixture.nativeElement.querySelector('.ai-preview').textContent).toContain('PDF-Seite 1');
    expect(component.questions[0].frage).toBe('');
  });
});
