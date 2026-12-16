import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { GameRestService } from '../game-rest.service';
import { ApiService } from '../api.service';
import { Game, Question, Smart10Mode } from '../model/game.model';
import { parseGameCsv, csvTemplate } from '../game-csv';

export interface AiProposal {
  proposal: {
    title: string;
    question: string;
    cards: {
      position: number;
      statement: string;
      answer: boolean;
      explanation: string;
      source: { page: number; quote: string };
    }[];
  };
  filename: string;
  sha256: string;
  model: string;
  seconds: number;
  warnings: string[];
}

export interface AiProgress {
  stage:
    | 'READING'
    | 'EXTRACTING'
    | 'PREPARING'
    | 'GENERATING'
    | 'VALIDATING'
    | 'COMPLETED'
    | 'CANCELLED'
    | 'ERROR';
  cards: number;
}
export type AiEvent =
  | { type: 'heartbeat' }
  | { type: 'progress'; progress: AiProgress }
  | { type: 'complete'; result: AiProposal }
  | { type: 'error'; message: string; status: number };

@Component({
  selector: 'app-create-game',
  imports: [FormsModule, RouterLink],
  templateUrl: './create-game.html',
  styleUrl: './create-game.css',
})
export class CreateGame implements OnInit {
  private readonly games = inject(GameRestService);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  selectedGameType: 'smart10' | 'just-one' = 'smart10';
  smart10Mode: Smart10Mode = 'TRUE_FALSE';
  creationMode: 'new-questions' | 'reuse-game' | 'reuse-questions' = 'new-questions';
  isPublic = true;
  gameName = '';
  description = '';
  subject = '';
  tags = '';
  questions: Question[] = [];
  catalog: Game[] = [];
  selectedGameId = '';
  submitted = false;
  saveError = '';
  busy = false;
  saved: Game | null = null;
  csvMessage = '';
  library: Question[] = [];
  selectedQuestions = new Set<number>();
  aiFile: File | null = null;
  aiPages = '1-2';
  readonly aiBusy = signal(false);
  readonly aiError = signal('');
  readonly aiResult = signal<AiProposal | null>(null);
  aiReviewed = false;
  readonly aiImported = signal(false);
  readonly aiProgress = signal<AiProgress | null>(null);
  readonly aiElapsed = signal(0);
  private aiAbort: AbortController | null = null;
  readonly aiSteps = ['PDF auslesen', 'KI vorbereiten', '12 Karten erstellen', 'Quellen prüfen'];

  get aiStep(): number {
    return ['READING', 'EXTRACTING'].includes(this.aiProgress()?.stage ?? '')
      ? 0
      : ['PREPARING', 'GENERATING', 'VALIDATING', 'COMPLETED'].indexOf(
          this.aiProgress()?.stage ?? '',
        ) + 1;
  }

  constructor() {
    this.destroyRef.onDestroy(() => this.aiAbort?.abort());
  }

  get aiProgressLabel(): string {
    switch (this.aiProgress()?.stage) {
      case 'READING':
        return 'PDF wird hochgeladen …';
      case 'EXTRACTING':
        return 'Ausgewählte PDF-Seiten werden ausgelesen …';
      case 'PREPARING':
        return 'KI wird vorbereitet und liest den Text …';
      case 'GENERATING':
        return 'Wahr/Falsch-Karten werden erstellt …';
      case 'VALIDATING':
        return 'Karten und Quellen werden geprüft …';
      case 'COMPLETED':
        return 'Vorschlag fertig – bitte Inhalte prüfen.';
      case 'CANCELLED':
        return 'Generierung abgebrochen.';
      case 'ERROR':
        return 'Generierung fehlgeschlagen.';
      default:
        return '';
    }
  }

  cancelAi(): void {
    this.aiAbort?.abort();
  }
  chooseAiPdf(event: Event): void {
    if (this.aiBusy()) return;
    this.aiFile = (event.target as HTMLInputElement).files?.[0] ?? null;
    this.aiResult.set(null);
    this.aiReviewed = false;
    this.aiImported.set(false);
    this.aiError.set('');
    this.aiProgress.set(null);
    this.aiElapsed.set(0);
    if (
      this.aiFile &&
      (!this.aiFile.name.toLowerCase().endsWith('.pdf') || this.aiFile.size > 5 * 1024 * 1024)
    ) {
      this.aiFile = null;
      this.aiError.set('Bitte eine PDF-Datei mit höchstens 5 MiB auswählen.');
    }
  }
  async generateAi(): Promise<void> {
    if (this.aiBusy() || this.justOne || this.smart10Mode !== 'TRUE_FALSE') return;
    this.aiError.set('');
    if (!this.aiFile || !this.aiPages.trim()) {
      this.aiError.set('Bitte ein PDF und die Seiten auswählen.');
      return;
    }
    this.aiBusy.set(true);
    this.aiResult.set(null);
    this.aiReviewed = false;
    this.aiImported.set(false);
    const abort = new AbortController();
    this.aiAbort = abort;
    this.aiProgress.set({ stage: 'READING', cards: 0 });
    this.aiElapsed.set(0);
    const started = Date.now();
    const clock = setInterval(
      () => this.aiElapsed.set(Math.floor((Date.now() - started) / 1000)),
      1000,
    );
    const deadline = setTimeout(
      () =>
        abort.abort(
          new Error('Die KI-Anfrage hat das Zeitlimit erreicht. Bitte erneut versuchen.'),
        ),
      660_000,
    );
    try {
      const pdfBase64 = await new Promise<string>((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(String(reader.result).split(',')[1]);
        reader.onerror = () => reject(new Error('PDF konnte nicht gelesen werden.'));
        reader.readAsDataURL(this.aiFile!);
      });
      abort.signal.throwIfAborted();
      await this.api.stream<AiEvent>(
        '/api/ai/smart10/stream',
        {
          filename: this.aiFile.name,
          pdfBase64,
          pages: this.aiPages.trim(),
        },
        (event) => {
          if (abort.signal.aborted || this.destroyRef.destroyed) return;
          if (event.type === 'error') throw new Error(event.message);
          if (event.type === 'progress') this.aiProgress.set(event.progress);
          if (event.type === 'complete') {
            this.aiResult.set(event.result);
            this.aiProgress.set({ stage: 'COMPLETED', cards: 12 });
          }
        },
        abort.signal,
      );
      if (!this.aiResult())
        throw new Error('Die KI-Verbindung wurde vorzeitig beendet. Bitte erneut versuchen.');
    } catch (error) {
      this.aiResult.set(null);
      if (
        abort.signal.aborted &&
        !(abort.signal.reason instanceof Error && abort.signal.reason.name !== 'AbortError')
      ) {
        this.aiProgress.set({ stage: 'CANCELLED', cards: this.aiProgress()?.cards ?? 0 });
      } else {
        this.aiProgress.set({ stage: 'ERROR', cards: this.aiProgress()?.cards ?? 0 });
        const cause = abort.signal.aborted ? abort.signal.reason : error;
        this.aiError.set(
          cause instanceof TypeError
            ? 'Die Verbindung zur KI wurde unterbrochen. Bitte erneut versuchen.'
            : cause instanceof Error
              ? cause.message
              : 'KI-Generierung fehlgeschlagen.',
        );
      }
    } finally {
      clearInterval(clock);
      clearTimeout(deadline);
      this.aiElapsed.set(Math.floor((Date.now() - started) / 1000));
      this.aiAbort = null;
      this.aiBusy.set(false);
    }
  }
  importAi(): void {
    const result = this.aiResult();
    if (
      !result ||
      !this.aiReviewed ||
      this.aiImported() ||
      this.aiBusy() ||
      this.justOne ||
      this.smart10Mode !== 'TRUE_FALSE' ||
      this.creationMode !== 'new-questions'
    )
      return;
    const proposal = result.proposal;
    this.questions = this.questions.filter(
      (q) => q.frage.trim() || q.karten?.some((c) => c.text.trim()),
    );
    this.questions.push({
      typ: 'TRUE_FALSE',
      modus: 'TRUE_FALSE',
      frage: proposal.question,
      antwortmoeglichkeiten: [],
      karten: proposal.cards.map((c) => ({
        position: c.position,
        text: c.statement,
        loesung: c.answer,
      })),
    });
    if (!this.gameName.trim()) this.gameName = proposal.title;
    this.aiImported.set(true);
    this.submitted = false;
    this.saved = null;
  }
  downloadAi(): void {
    if (!this.aiResult()) return;
    const url = URL.createObjectURL(
      new Blob([JSON.stringify(this.aiResult(), null, 2)], { type: 'application/json' }),
    );
    const link = document.createElement('a');
    link.href = url;
    link.download = 'smart10-ki-vorschlag.json';
    link.click();
    URL.revokeObjectURL(url);
  }
  async ngOnInit(): Promise<void> {
    this.newQuestion();
    try {
      this.catalog = await this.games.getPublicGames();
    } catch {
      this.saveError =
        'Spielekatalog konnte nicht geladen werden. Neue Spiele können weiterhin erstellt werden.';
    }
  }
  get justOne(): boolean {
    return this.selectedGameType === 'just-one';
  }
  selectGameType(type: 'smart10' | 'just-one'): void {
    if (this.aiBusy()) return;
    this.selectedGameType = type;
    this.questions = [];
    this.newQuestion();
    this.library = [];
    this.selectedQuestions.clear();
  }
  newQuestion(): void {
    this.questions.push({
      typ: this.justOne ? 'JUST_ONE' : this.smart10Mode,
      modus: this.justOne ? undefined : this.smart10Mode,
      frage: '',
      antwortmoeglichkeiten: this.justOne
        ? Array.from({ length: 5 }, () => ({ text: '', ist_richtig: false }))
        : [],
      karten: this.justOne
        ? undefined
        : Array.from({ length: 12 }, (_, i) => ({
            position: i + 1,
            text: '',
            loesung:
              this.smart10Mode === 'TRUE_FALSE'
                ? true
                : this.smart10Mode === 'ORDERING'
                  ? i + 1
                  : '',
          })),
    });
  }
  changeMode(): void {
    if (this.aiBusy()) return;
    this.questions = [];
    this.newQuestion();
  }
  async loadLibrary(): Promise<void> {
    try {
      const game = await this.api.request<Game>(
        '/api/games/' + encodeURIComponent(this.selectedGameId) + '/library',
      );
      if (game.spiel_typ !== (this.justOne ? 'JustOne' : 'Smart10'))
        throw new Error('Bitte passenden Spieltyp auswählen.');
      this.library = game.fragen;
      this.selectedQuestions.clear();
      this.saveError = '';
    } catch (error) {
      this.saveError = error instanceof Error ? error.message : 'Laden fehlgeschlagen';
    }
  }
  toggleQuestion(index: number): void {
    this.selectedQuestions.has(index)
      ? this.selectedQuestions.delete(index)
      : this.selectedQuestions.add(index);
  }
  async readCsv(event: Event): Promise<void> {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) return;
    try {
      if (file.size > 2_000_000) throw new Error('CSV-Datei ist größer als 2 MB.');
      const parsed = parseGameCsv(await file.text(), this.justOne);
      this.questions = parsed;
      this.creationMode = 'new-questions';
      this.csvMessage =
        parsed.length +
        ' Fragen/Karten importiert. Bitte Vorschau prüfen und anschließend speichern.';
      this.saveError = '';
    } catch (error) {
      this.csvMessage = '';
      this.saveError = error instanceof Error ? error.message : 'CSV ungültig';
    }
  }
  downloadTemplate(): void {
    const url = URL.createObjectURL(
      new Blob([csvTemplate(this.justOne ? 'JUST_ONE' : this.smart10Mode)], {
        type: 'text/csv;charset=utf-8',
      }),
    );
    const link = document.createElement('a');
    link.href = url;
    link.download = 'spiel-vorlage.csv';
    link.click();
    URL.revokeObjectURL(url);
  }
  async submit(): Promise<void> {
    if (this.busy || this.submitted || this.aiBusy()) return;
    this.busy = true;
    this.saveError = '';
    this.submitted = false;
    try {
      if (!this.gameName.trim()) throw new Error('Bitte einen Spieltitel eingeben.');
      if (this.creationMode === 'reuse-game') {
        if (!this.selectedGameId) throw new Error('Bitte ein Spiel auswählen.');
        const copied = await this.games.copyGame(this.selectedGameId);
        this.saved = await this.games.updateGame(copied.id, {
          ...(await this.api.request<Game>('/api/games/' + copied.id + '/editor')),
          name: this.gameName,
          beschreibung: this.description,
          status: this.isPublic ? 'PUBLIC' : 'PRIVATE',
        });
      } else {
        const questions =
          this.creationMode === 'reuse-questions'
            ? [...this.selectedQuestions].map((i) => this.library[i])
            : this.questions;
        if (!questions.length) throw new Error('Bitte mindestens eine Frage/Karte auswählen.');
        this.saved = await this.games.createGame({
          id: crypto.randomUUID(),
          spiel_typ: this.justOne ? 'JustOne' : 'Smart10',
          name: this.gameName,
          beschreibung: this.description,
          fach: this.subject,
          zweige: [],
          status: this.isPublic ? 'PUBLIC' : 'PRIVATE',
          tags: this.tags
            .split(',')
            .map((tag) => tag.trim())
            .filter(Boolean),
          fragen: questions.map((q) => ({
            ...q,
            id: undefined,
            karten: q.karten?.map((c) => ({ ...c, id: undefined })),
          })),
        });
      }
      this.submitted = true;
      await this.router.navigate(['/myGames'], { info: { gameCreated: true } });
    } catch (error) {
      this.saveError = error instanceof Error ? error.message : 'Speichern fehlgeschlagen';
    } finally {
      this.busy = false;
    }
  }
}
