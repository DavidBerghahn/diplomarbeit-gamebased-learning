import { gameTitleLabel } from '../model/game-branding';
import {
  ChangeDetectorRef,
  Component,
  DestroyRef,
  ElementRef,
  Injector,
  OnInit,
  afterNextRender,
  inject,
  signal,
} from '@angular/core';
import { AppIcon } from '../app-icon';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { GameRestService } from '../game-rest.service';
import { ApiService } from '../api.service';
import { AiJob, AiJobsService, AiPdfSelection, isActiveJob, readPdfBase64 } from '../ai-jobs.service';
import { AiJobProgress } from '../ai-jobs/ai-job-progress';
import { Game, Question, Smart10Mode } from '../model/game.model';
import { parseGameCsv, csvTemplate } from '../game-csv';

const subjectTags: Readonly<Record<string, readonly string[]>> = {
  Informatik: ['Programmieren', 'Python', 'Algorithmen', 'Datenbanken'],
  Mathematik: ['Bruchrechnen', 'Funktionen', 'Geometrie', 'Statistik'],
  Netzwerktechnik: ['IP-Adressen', 'Routing', 'Protokolle', 'Netzwerksicherheit'],
  Deutsch: ['Grammatik', 'Rechtschreibung', 'Literatur', 'Textanalyse'],
  Englisch: ['Vokabeln', 'Grammatik', 'Leseverstehen', 'Landeskunde'],
  Physik: ['Mechanik', 'Optik', 'Elektrizität', 'Wärme'],
  Elektronik: ['Schaltungen', 'Bauteile', 'Messtechnik', 'Digitaltechnik'],
  Medientechnik: ['Bildbearbeitung', 'Typografie', 'Audio', 'Video'],
};

const generalTags = ['Grundlagen', 'Wiederholung', 'Übung', 'Prüfungsvorbereitung'];
const normalizeLabel = (label: string): string => label.trim().toLocaleLowerCase('de');

interface AiSource {
  page: number;
  quote: string;
}

interface AiBrainCard {
  position: number;
  statement: string;
  answer: boolean;
  explanation: string;
  source: AiSource;
}

interface AiClueCard {
  position: number;
  word: string;
  source: AiSource;
}

interface AiResult<P> {
  proposal: P;
  filename: string;
  sha256: string;
  model: string;
  seconds: number;
  warnings: string[];
  sourceId?: string;
}

export type AiProposal = AiResult<{
  kind?: never;
  title: string;
  question: string;
  cards: AiBrainCard[];
}>;

export type AiClueProposal = AiResult<{
  kind: 'CLUE_JAM';
  title: string;
  question: string;
  cards: AiClueCard[];
}>;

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
  batch?: number;
  batches?: number;
  retry?: boolean;
}
type StudioStep = 1 | 2 | 3;
type CreationMode = 'new-questions' | 'reuse-game' | 'reuse-questions';
type Smart10Card = NonNullable<Question['karten']>[number];
interface RemovedQuestion {
  question: Question;
  index: number;
}
interface EditorDraft {
  questions: Question[];
  removed: RemovedQuestion[];
}

export interface JobDraft {
  fields: {
    gameName: string;
    description: string;
    subject: string;
    tags: string;
    tagDraft: string;
    isPublic: boolean;
    selectedGameType: 'smart10' | 'just-one';
    smart10Mode: Smart10Mode;
    creationMode: CreationMode;
    selectedGameId: string;
    loadedCopyId: string;
    editingGame: Game | null;
    questions: Question[];
  };
  removed: RemovedQuestion[];
  drafts: Map<string, EditorDraft>;
  activeDraft: string;
  selectedQuestion?: Question;
  originals: WeakMap<Question, Question>;
  origins: WeakMap<Question, string>;
  importedQuestions: WeakMap<Question, string>;
  cleared: WeakMap<Question, Map<number, Smart10Card>>;
  importedJobs: Set<string>;
}

@Component({
  selector: 'app-create-game',
  imports: [FormsModule, RouterLink, AppIcon, AiJobProgress],
  templateUrl: './create-game.html',
  styleUrl: './create-game.css',
})
export class CreateGame implements OnInit {
  readonly gameTitleLabel = gameTitleLabel;
  private readonly games = inject(GameRestService);
  private readonly api = inject(ApiService);
  readonly aiJobs = inject(AiJobsService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  editingGame: Game | null = null;
  readonly editId =
    this.route.snapshot.queryParamMap.get('editGame') ??
    this.route.snapshot.queryParamMap.get('editClueJam');
  private readonly destroyRef = inject(DestroyRef);
  private readonly changeDetector = inject(ChangeDetectorRef);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly injector = inject(Injector);
  readonly csvLoading = signal(false);
  readonly libraryLoading = signal(false);

  get sourcesBusy(): boolean {
    return this.aiBusy() || this.csvLoading() || this.libraryLoading() || this.aiJobs.isPreparingDraft(this.jobDraftId);
  }
  selectedGameType: 'smart10' | 'just-one' = 'smart10';
  smart10Mode: Smart10Mode = 'TRUE_FALSE';
  creationMode: CreationMode = 'new-questions';
  loadedCopyId = '';
  isPublic = true;
  gameName = '';
  description = '';
  subject = '';
  tags = '';
  tagDraft = '';
  questions: Question[] = [];
  readonly steps = [
    { number: 1, title: 'Spiel einrichten' },
    { number: 2, title: 'Inhalte hinzufügen' },
    { number: 3, title: 'Prüfen und speichern' },
  ] as const;
  readonly step = signal<StudioStep>(1);
  stepError = '';
  private selectedQuestion: Question | undefined;
  readonly removedQuestions = signal<RemovedQuestion[]>([]);
  private drafts = new Map<string, EditorDraft>();
  private activeDraft = 'smart10:TRUE_FALSE';
  private aiOriginals = new WeakMap<Question, Question>();
  private questionOrigins = new WeakMap<Question, string>();
  private questionJobs = new WeakMap<Question, string>();
  private clearedCards = new WeakMap<Question, Map<number, Smart10Card>>();
  private readonly questionKeys = new WeakMap<Question, number>();
  private nextQuestionKey = 0;
  catalog: Game[] = [];
  selectedGameId = '';
  submitted = false;
  saveError = '';
  busy = false;
  saved: Game | null = null;
  csvMessage = '';
  csvFilename = '';
  csvError = '';
  library: Question[] = [];
  selectedQuestions = new Set<number>();
  readonly aiMaxPdfMiB = 10;
  readonly aiQuestionCounts = [1, 2, 3, 4, 5];
  aiSelections: AiPdfSelection[] = [];
  private defaultPageScope: 'all' | 'range' = 'all';
  private defaultPages = '';

  get aiFile(): File | null {
    return this.aiSelections[0]?.file ?? null;
  }

  set aiFile(file: File | null) {
    this.aiSelections = file ? [{
      file, questionCount: 1, pageScope: this.defaultPageScope, pages: this.defaultPages,
    }] : [];
  }

  get aiPageScope(): 'all' | 'range' {
    return this.aiSelections[0]?.pageScope ?? this.defaultPageScope;
  }

  set aiPageScope(scope: 'all' | 'range') {
    if (this.aiSelections[0]) this.aiSelections[0].pageScope = scope;
    else this.defaultPageScope = scope;
  }

  get aiPages(): string {
    return this.aiSelections[0]?.pages ?? this.defaultPages;
  }

  set aiPages(pages: string) {
    if (this.aiSelections[0]) this.aiSelections[0].pages = pages;
    else this.defaultPages = pages;
  }

  aiCardCountLabel(count: number): string {
    return this.justOne
      ? (count === 1 ? 'Begriffskarte' : 'Begriffskarten')
      : (count === 1 ? 'Fragekarte' : 'Fragekarten');
  }

  get aiTotalQuestions(): number {
    return this.aiSelections.reduce((total, selection) => total + selection.questionCount, 0);
  }

  get canQueuePdfSelections(): boolean {
    return this.aiSelections.length > 0 &&
      this.aiSelections.length + this.aiJobs.activeCount() <= 5 &&
      this.aiSelections.every(selection => selection.pageScope !== 'range' || !!selection.pages.trim());
  }
  readonly aiBusy = signal(false);
  readonly aiError = signal('');
  readonly aiResult = signal<AiProposal | AiClueProposal | null>(null);
  readonly aiImported = signal(false);
  readonly aiNotice = signal('');
  readonly cancellingAiJob = signal<string | null>(null);
  readonly aiJobActionError = signal('');
  readonly isActiveJob = isActiveJob;
  private jobDraftId: string | null = null;
  private reviewedJobId: string | null = null;
  proposalPages?: string;
  private importedJobs = new Set<string>();

  get activeQuestion(): Question | undefined {
    return this.selectedQuestion && this.questions.includes(this.selectedQuestion)
      ? this.selectedQuestion
      : this.questions[0];
  }

  get reviewQuestions(): Question[] {
    return this.creationMode === 'reuse-questions'
      ? this.library.filter((_, index) => this.selectedQuestions.has(index))
      : this.questions;
  }

  get legacyEdit(): boolean {
    return !!this.editingGame && !['Smart10', 'JustOne'].includes(this.editingGame.spiel_typ);
  }

  get usesEditor(): boolean {
    return !this.legacyEdit && (this.creationMode === 'new-questions' || this.copyLoaded);
  }

  get copyLoaded(): boolean {
    return (
      this.creationMode === 'reuse-game' &&
      !!this.loadedCopyId &&
      this.loadedCopyId === this.selectedGameId
    );
  }

  get contentError(): string {
    if (this.legacyEdit) return '';
    if (this.creationMode === 'reuse-game' && !this.copyLoaded)
      return 'Wähle ein Spiel aus und lade seine Inhalte zum Kopieren.';
    if (!this.reviewQuestions.length)
      return this.justOne
        ? 'Füge mindestens eine Begriffskarte hinzu.'
        : 'Füge mindestens eine Fragekarte hinzu.';
    return '';
  }

  get setupError(): string {
    return this.gameName.trim() ? '' : 'Gib einen Spieltitel ein.';
  }

  readonly brainModes: { value: Smart10Mode; label: string; example: string }[] = [
    {
      value: 'TRUE_FALSE',
      label: 'Wahr oder falsch',
      example: '„Python unterscheidet Groß- und Kleinschreibung.“',
    },
    {
      value: 'FREE_TEXT',
      label: 'Konkrete Antwort',
      example: '„Aus welchem Land stammt Python?“ → Niederlande',
    },
    {
      value: 'ORDERING',
      label: 'Reihenfolge',
      example: 'Programmiersprachen nach ihrem Erscheinungsjahr ordnen.',
    },
  ];

  get subjectSuggestions(): string[] {
    const subjects = [...Object.keys(subjectTags), ...this.catalog.map((game) => game.fach ?? '')];
    return this.uniqueLabels(subjects).sort((a, b) => a.localeCompare(b, 'de'));
  }

  get selectedTags(): string[] {
    return this.uniqueLabels(this.tags.split(','));
  }

  get suggestedTags(): string[] {
    const subject = normalizeLabel(this.subject);
    const predefined = Object.keys(subjectTags).find((key) => normalizeLabel(key) === subject);
    const related = this.catalog
      .filter((game) => !!subject && normalizeLabel(game.fach ?? '') === subject)
      .flatMap((game) => game.tags ?? []);
    const selected = new Set(this.selectedTags.map(normalizeLabel));
    return this.uniqueLabels([
      ...(predefined ? subjectTags[predefined] : []),
      ...related,
      ...generalTags,
    ])
      .filter((tag) => !selected.has(normalizeLabel(tag)))
      .slice(0, 8);
  }

  addTag(value = this.tagDraft): void {
    this.tags = this.uniqueLabels([...this.selectedTags, ...value.split(',')]).join(', ');
    if (value === this.tagDraft) this.tagDraft = '';
  }

  removeTag(tag: string): void {
    this.tags = this.selectedTags.filter((entry) => entry !== tag).join(', ');
  }

  private uniqueLabels(labels: string[]): string[] {
    const unique = new Map<string, string>();
    for (const label of labels) {
      const key = normalizeLabel(label);
      if (key && !unique.has(key)) unique.set(key, label.trim());
    }
    return [...unique.values()];
  }

  selectBrainMode(mode: Smart10Mode): void {
    if (this.sourcesBusy || this.smart10Mode === mode) return;
    this.smart10Mode = mode;
    this.changeMode();
  }

  brainModeLabel(mode: string): string {
    return this.brainModes.find((item) => item.value === mode)?.label ?? '';
  }

  goToStep(step: StudioStep, focusTarget = '[data-step-heading]'): void {
    if (step === 2 && this.legacyEdit) step = this.step() === 3 ? 1 : 3;
    if (this.busy || this.sourcesBusy || (this.editId && !this.editingGame)) return;
    if (step > 1 && this.setupError) {
      this.stepError = this.setupError;
      this.focusContent('input[name="name"]');
      return;
    }
    if (this.step() === 1 && step !== 1) this.addTag();
    this.stepError = '';
    const changed = this.step() !== step;
    this.step.set(step);
    if (changed) {
      afterNextRender(() => this.focusContent(focusTarget), { injector: this.injector });
    }
  }

  focusContent(selector: string): void {
    this.element.nativeElement.querySelector<HTMLElement>(selector)?.focus();
  }

  openQuestion(question: Question): void {
    this.selectedQuestion = question;
    this.goToStep(2, '[data-question-heading]');
  }

  completedCards(question: Question): number {
    if (this.justOne)
      return question.antwortmoeglichkeiten.filter((option) => option.text.trim()).length;
    const cards = question.karten ?? [];
    const ranks = new Map<number, number>();
    if (question.typ === 'ORDERING') {
      for (const card of cards) {
        if (typeof card.loesung === 'number')
          ranks.set(card.loesung, (ranks.get(card.loesung) ?? 0) + 1);
      }
    }
    return cards.filter(({ text, loesung }) => {
      if (!text.trim()) return false;
      switch (question.typ) {
        case 'TRUE_FALSE':
          return typeof loesung === 'boolean';
        case 'FREE_TEXT':
          return typeof loesung === 'string' && !!loesung.trim();
        case 'ORDERING':
          return (
            typeof loesung === 'number' &&
            Number.isInteger(loesung) &&
            loesung >= 1 &&
            loesung <= 12 &&
            ranks.get(loesung) === 1
          );
        default:
          return false;
      }
    }).length;
  }

  questionComplete(question: Question): boolean {
    if (this.justOne) return this.completedCards(question) > 0;
    const count = question.karten?.length;
    return (
      !!question.frage.trim() &&
      count === 12 &&
      this.completedCards(question) === 12
    );
  }

  get completedQuestionCount(): number {
    return this.reviewQuestions.filter((question) => this.questionComplete(question)).length;
  }

  get canSave(): boolean {
    return (
      !this.sourcesBusy &&
      !this.setupError &&
      !this.contentError &&
      (this.legacyEdit || this.reviewQuestions.every((q) => this.questionComplete(q)))
    );
  }

  get sourceGameName(): string {
    return this.catalog.find((game) => game.id === this.selectedGameId)?.name ?? '';
  }

  changeCreationMode(mode: CreationMode): void {
    if (mode !== this.creationMode) this.detachJobDraft();
    this.creationMode = mode;
    if (mode === 'reuse-game') this.isPublic = false;
    this.resetLibrary();
  }

  selectSource(id: string): void {
    if (id !== this.selectedGameId) this.detachJobDraft();
    this.resetLibrary();
    this.selectedGameId = id;
  }

  private resetLibrary(): void {
    this.clearAiSelection();
    if (this.loadedCopyId) {
      this.loadedCopyId = '';
      this.activateDraft();
    }
    this.saveError = '';
    this.library = [];
    this.selectedQuestions.clear();
  }

  get supportsAi(): boolean {
    return this.justOne || this.smart10Mode === 'TRUE_FALSE';
  }

  get draftJobs(): AiJob[] {
    return this.aiJobs
      .jobs()
      .filter(
        (job) =>
          job.draftId === this.jobDraftId || (!!job.gameId && job.gameId === this.editingGame?.id),
      );
  }

  async cancelAiJob(id: string): Promise<void> {
    if (this.cancellingAiJob()) return;
    this.cancellingAiJob.set(id);
    this.aiJobActionError.set('');
    try {
      await this.aiJobs.remove(id);
    } catch (error) {
      this.aiJobActionError.set(
        error instanceof Error ? error.message : 'Die KI-Erstellung konnte nicht abgebrochen werden.',
      );
    } finally {
      this.cancellingAiJob.set(null);
    }
  }

  private get aiPageSelection(): string | undefined {
    return this.aiPageScope === 'range' ? this.aiPages.trim() : undefined;
  }

  aiCardText(card: AiBrainCard | AiClueCard): string {
    return 'word' in card ? card.word : card.statement;
  }

  isBrainCard(card: AiBrainCard | AiClueCard): card is AiBrainCard {
    return 'answer' in card;
  }

  constructor() {
    this.destroyRef.onDestroy(() => {
      this.rememberJobDraft();
    });
  }

  private rememberJobDraft(): void {
    if (!this.jobDraftId) return;
    this.aiJobs.rememberDraft(this.jobDraftId, {
      fields: {
        gameName: this.gameName,
        description: this.description,
        subject: this.subject,
        tags: this.tags,
        tagDraft: this.tagDraft,
        isPublic: this.isPublic,
        selectedGameType: this.selectedGameType,
        smart10Mode: this.smart10Mode,
        creationMode: this.creationMode,
        selectedGameId: this.selectedGameId,
        loadedCopyId: this.loadedCopyId,
        editingGame: this.editingGame,
        questions: this.questions,
      },
      removed: this.removedQuestions(),
      drafts: new Map(this.drafts),
      activeDraft: this.activeDraft,
      selectedQuestion: this.selectedQuestion,
      originals: this.aiOriginals,
      origins: this.questionOrigins,
      importedQuestions: this.questionJobs,
      cleared: this.clearedCards,
      importedJobs: this.importedJobs,
    });
  }

  private detachJobDraft(): void {
    if (!this.jobDraftId) return;
    this.rememberJobDraft();
    this.jobDraftId = null;
    this.importedJobs = new Set();
  }

  private keepJobsWithSavedGame(game: Game): void {
    if (!this.jobDraftId) return;
    this.rememberJobDraft();
    const draft = this.aiJobs.getDraft(this.jobDraftId);
    if (draft) {
      const currentQuestions = this.reviewQuestions;
      draft.fields.editingGame = game;
      draft.fields.creationMode = 'new-questions';
      draft.fields.selectedGameId = '';
      draft.fields.loadedCopyId = '';
      draft.fields.questions = game.fragen.map((savedQuestion, index) => {
        const previous = currentQuestions[index];
        const question = { ...savedQuestion, karten: previous?.karten ?? savedQuestion.karten };
        const origin = previous && this.questionOrigins.get(previous);
        if (origin) draft.origins.set(question, origin);
        const jobId = previous && this.questionJobs.get(previous);
        if (jobId) draft.importedQuestions.set(question, jobId);
        return question;
      });
      draft.removed = [];
      draft.selectedQuestion = draft.fields.questions[0];
      draft.drafts = new Map();
      draft.activeDraft = this.justOne ? 'just-one' : 'smart10:' + this.smart10Mode;
    }
    this.jobDraftId = null;
  }

  async openAiJob(id: string): Promise<void> {
    if (this.busy || this.sourcesBusy) return;
    this.rememberJobDraft();
    this.busy = true;
    this.saveError = '';
    try {
      const job = await this.aiJobs.detail(id);
      if (this.destroyRef.destroyed) return;
      const clueJam = job.kind === 'CLUE_JAM';
      if (job.result && (job.result.proposal.kind === 'CLUE_JAM') !== clueJam)
        throw new Error('Die erstellte Karte passt nicht zum ausgewählten Spieltyp.');
      const draft = this.aiJobs.getDraft(job.draftId);
      const target = job.gameId ?? draft?.fields.editingGame?.id;
      if (this.editId && this.editId !== target)
        throw new Error('Die KI-Erstellung gehört zu einem anderen Spiel.');
      const alreadyEditingTarget = !!target && this.editingGame?.id === target;
      const game = target && !alreadyEditingTarget ? await this.requestEditorGame(target) : null;
      if (this.destroyRef.destroyed) return;
      const sameDraft = this.jobDraftId === job.draftId;
      this.aiJobs.rememberJob(job);
      if (!sameDraft && !alreadyEditingTarget) {
        const currentDraft = draft && (!target || (
          game?.currentVersionId && draft.fields.editingGame?.id === target &&
          draft.fields.editingGame.currentVersionId === game.currentVersionId
        ));
        if (draft && currentDraft) {
          Object.assign(this, draft.fields);
          this.removedQuestions.set(draft.removed);
          this.drafts = draft.drafts;
          this.activeDraft = draft.activeDraft;
          this.selectedQuestion = draft.selectedQuestion;
          this.aiOriginals = draft.originals;
          this.questionOrigins = draft.origins;
          this.questionJobs = draft.importedQuestions;
          this.clearedCards = draft.cleared;
          this.importedJobs = draft.importedJobs;
        } else if (game) {
          this.populateEditor(game);
        } else {
          this.selectGameType(clueJam ? 'just-one' : 'smart10');
          this.gameName = job.gameTitle || job.result?.proposal.title || 'Neues Spiel';
          this.isPublic = false;
        }
      }
      if (target && (this.legacyEdit || this.justOne !== clueJam))
        throw new Error('Die erstellte Karte passt nicht zum gespeicherten Spiel.');
      if (this.justOne !== clueJam) {
        // The job belongs to a game-type draft other than the one open on departure.
        this.selectGameType(clueJam ? 'just-one' : 'smart10');
      }
      if (!clueJam && this.smart10Mode !== 'TRUE_FALSE') this.useAiMode();
      if (!this.usesEditor) this.changeCreationMode('new-questions');
      this.jobDraftId = job.draftId;
      if (!this.aiFile) {
        this.aiPageScope = job.pages ? 'range' : 'all';
        this.aiPages = job.pages ?? '';
      }
      this.step.set(2);
      this.resetAiPreview();
      if (job.status === 'COMPLETED' && job.result && !job.applied && !this.importedJobs.has(id)) {
        this.reviewedJobId = id;
        this.proposalPages = job.pages;
        this.aiResult.set(job.result);
        afterNextRender(() => this.focusContent('[data-ai-preview]'), { injector: this.injector });
      }
    } catch (error) {
      this.saveError =
        error instanceof Error ? error.message : 'Die erstellte Karte konnte nicht geladen werden.';
    } finally {
      this.busy = false;
      if (!this.destroyRef.destroyed) this.changeDetector.markForCheck();
    }
  }

  chooseAiPdf(event: Event): void {
    if (this.aiBusy()) return;
    const input = event.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = '';
    if (!files.length) return;
    this.resetAiPreview();
    this.aiSelections = [];
    if (files.length > 5) {
      this.aiError.set('Bitte höchstens fünf PDFs gleichzeitig auswählen.');
      return;
    }
    if (files.some(file => !file.name.toLowerCase().endsWith('.pdf') ||
          file.size > this.aiMaxPdfMiB * 1024 * 1024)) {
      this.aiError.set(`Bitte nur PDF-Dateien mit höchstens ${this.aiMaxPdfMiB} MiB pro Datei auswählen.`);
      return;
    }
    this.defaultPages = '';
    this.defaultPageScope = 'all';
    this.aiSelections = files.map(file => ({ file, questionCount: 1, pageScope: 'all', pages: '' }));
  }

  removeAiPdf(selection: AiPdfSelection): void {
    this.aiSelections = this.aiSelections.filter(item => item !== selection);
    this.aiError.set('');
  }

  clearAiSelection(): void {
    this.aiFile = null;
    this.defaultPageScope = 'all';
    this.defaultPages = '';
    this.resetAiPreview();
  }

  changeAiPages(): void {
    this.resetAiPreview();
  }

  private contentExclusions(): { questions: string[]; statements: string[] } {
    const texts = (entries: string[]) => [
      ...new Set(entries.map((text) => text.trim()).filter(Boolean)),
    ];
    const current = [...this.questions, ...this.removedQuestions().map((entry) => entry.question)];
    const all = current.flatMap((question) => {
      const original = this.aiOriginals.get(question);
      return original ? [question, original] : [question];
    });
    return {
      questions: texts(all.map((question) => question.frage)),
      statements: texts([
        ...all.flatMap(question => this.justOne
          ? question.antwortmoeglichkeiten.map(word => word.text)
          : question.karten?.map(card => card.text) ?? []),
        ...current.flatMap((question) =>
          Array.from(this.clearedCards.get(question)?.values() ?? [], (card) => card.text),
        ),
      ]),
    };
  }

  private repeatsAiContent(proposal: AiProposal['proposal'] | AiClueProposal['proposal']): boolean {
    const normalize = (text: string) =>
      text
        .normalize('NFKC')
        .toLowerCase()
        .replace(/[\p{P}\p{Z}\s]+/gu, ' ')
        .trim();
    const exclude = this.contentExclusions();
    const question = normalize(proposal.question);
    if (exclude.questions.some((previous) => normalize(previous) === question)) return true;
    const statements = new Set(exclude.statements.map(normalize));
    for (const card of proposal.cards) {
      const statement = normalize('word' in card ? card.word : card.statement);
      if (statements.has(statement)) return true;
      statements.add(statement);
    }
    return false;
  }

  resetAiPreview(): void {
    this.aiResult.set(null);
    this.aiImported.set(false);
    this.aiError.set('');
    this.aiNotice.set('');
    this.reviewedJobId = null;
    this.proposalPages = undefined;
  }

  async generateAi(sourceJobId?: string): Promise<void> {
    if (this.sourcesBusy || this.busy || !this.supportsAi || !this.usesEditor) return;
    this.aiError.set('');
    this.aiNotice.set('');
    const file = this.aiFile;
    const pages = this.aiPageSelection;
    const selections = this.aiSelections.map(selection => ({ ...selection }));
    if (!sourceJobId && (!file || selections.some(selection => selection.pageScope === 'range' && !selection.pages.trim()))) {
      this.aiError.set(
        file ? 'Bitte für jedes PDF mit Seitenbereich die Seiten angeben.' : 'Bitte ein PDF auswählen.',
      );
      return;
    }

    if (!sourceJobId && selections.length + this.aiJobs.activeCount() > 5) {
      this.aiError.set('Du kannst die KI für höchstens fünf PDFs gleichzeitig verwenden.');
      return;
    }
    const source = sourceJobId ? this.draftJobs.find((job) => job.id === sourceJobId) : undefined;
    this.jobDraftId =
      source?.draftId ?? this.jobDraftId ?? this.draftJobs[0]?.draftId ?? crypto.randomUUID();
    const draftId = this.jobDraftId;
    this.rememberJobDraft();
    this.aiBusy.set(true);
    try {
      const exclude = this.contentExclusions();
      const request = {
        kind: this.justOne ? 'CLUE_JAM' as const : 'BRAIN_12' as const,
        gameTitle: this.gameName.trim() || 'Neues Spiel',
        draftId,
        ...(this.editingGame ? { gameId: this.editingGame.id } : {}),
      };
      const exclusionFields = exclude && (exclude.questions.length || exclude.statements.length)
        ? { exclude } : {};
      const multi = !sourceJobId && (selections.length > 1 || selections[0].questionCount > 1);
      if (multi) {
        await this.aiJobs.submitBatch({ ...request, ...exclusionFields }, selections);
      } else {
        const input = {
          ...(sourceJobId ? {} : {
            filename: file!.name,
            pdfBase64: await readPdfBase64(file!),
            ...(pages === undefined ? {} : { pages }),
          }),
          ...exclusionFields,
        };
        await this.aiJobs.submit({ ...request, ...(sourceJobId ? { sourceJobId } : {}), input });
      }
      if (!this.destroyRef.destroyed) {
        if (!sourceJobId) this.aiSelections = [];
        const count = selections.reduce((total, pdf) => total + pdf.questionCount, 0);
        this.aiNotice.set(multi
          ? `${count} ${this.aiCardCountLabel(count)} werden erstellt. Du kannst die App weiterverwenden.`
          : 'Die KI-Erstellung wurde gestartet. Du kannst die App weiterverwenden.');
      }
    } catch (error) {
      this.aiError.set(
        error instanceof Error ? error.message : 'Die KI-Erstellung konnte nicht gestartet werden.',
      );
    } finally {
      this.aiBusy.set(false);
    }
  }
  importAi(): void {
    const result = this.aiResult();
    if (
      !result ||
      this.aiImported() ||
      this.aiBusy() ||
      !this.supportsAi ||
      (result.proposal.kind === 'CLUE_JAM') !== this.justOne ||
      !this.usesEditor
    )
      return;
    const proposal = result.proposal;
    if (this.repeatsAiContent(proposal)) {
      this.aiError.set(this.justOne
        ? 'Die erstellte Karte enthält ein bereits verwendetes Thema oder einen Begriff.'
        : 'Die erstellte Karte enthält eine bereits verwendete Frage oder Aussage.');
      return;
    }
    this.questions = this.questions.filter((q) => this.hasQuestionContent(q));
    const question: Question =
      proposal.kind === 'CLUE_JAM'
        ? {
            typ: 'JUST_ONE',
            frage: proposal.question,
            antwortmoeglichkeiten: proposal.cards.map((card) => ({
              text: card.word,
              ist_richtig: false,
            })),
          }
        : {
            typ: 'TRUE_FALSE',
            modus: 'TRUE_FALSE',
            frage: proposal.question,
            antwortmoeglichkeiten: [],
            karten: proposal.cards.map((card) => ({
              position: card.position,
              text: card.statement,
              loesung: card.answer,
            })),
          };
    this.aiOriginals.set(question, structuredClone(question));
    this.questionOrigins.set(
      question,
      this.proposalPages ? result.filename + ' · S. ' + this.proposalPages : result.filename,
    );
    this.questions.push(question);
    this.selectedQuestion = question;
    if (!this.gameName.trim()) this.gameName = proposal.title;
    this.aiImported.set(true);
    if (this.reviewedJobId) {
      const jobId = this.reviewedJobId;
      this.importedJobs.add(jobId);
      this.questionJobs.set(question, jobId);
      this.reviewedJobId = null;
      this.rememberJobDraft();
    }
    this.submitted = false;
    this.saved = null;
  }
  questionOrigin(question: Question): string | undefined {
    return this.questionOrigins.get(question);
  }

  downloadAi(): void {
    const result = this.aiResult();
    if (!result) return;
    const url = URL.createObjectURL(
      new Blob([JSON.stringify({ ...result, sourceId: undefined }, null, 2)], {
        type: 'application/json',
      }),
    );
    const link = document.createElement('a');
    link.href = url;
    link.download =
      result.proposal.kind === 'CLUE_JAM'
        ? 'clue-jam-ki-vorschlag.json'
        : 'brain-12-ki-vorschlag.json';
    link.click();
    URL.revokeObjectURL(url);
  }
  async ngOnInit(): Promise<void> {
    const jobId = this.route.snapshot.queryParamMap.get('aiJob');
    if (jobId) {
      await this.openAiJob(jobId);
      return;
    }
    if (this.editId) {
      await this.loadGameForEdit(this.editId);
      return;
    }
    this.newQuestion();
    const [publicGames, manageableGames] = await Promise.allSettled([
      this.games.getPublicGames(),
      this.games.getManageableGames(),
    ]);
    this.catalog = [
      ...new Map(
        [publicGames, manageableGames]
          .flatMap((result) => (result.status === 'fulfilled' ? result.value : []))
          .map((game) => [game.id, game]),
      ).values(),
    ].filter((game) => game.spiel_typ === 'Smart10' || game.spiel_typ === 'JustOne');

    const copyId = this.route.snapshot.queryParamMap.get('copyGame');
    if (copyId) {
      const source = this.catalog.find((game) => game.id === copyId);
      if (!source) {
        this.saveError = 'Dieses Spiel ist im Katalog nicht zum Kopieren verfügbar.';
        this.changeDetector.markForCheck();
        return;
      }
      this.selectGameType(source.spiel_typ === 'JustOne' ? 'just-one' : 'smart10');
      this.changeCreationMode('reuse-game');
      this.selectSource(source.id);
      const title = gameTitleLabel(source.name);
      this.gameName = `${title.slice(0, 152)} (Kopie)`;
      this.goToStep(2);
      await this.loadLibrary();
    } else if (publicGames.status === 'rejected' && manageableGames.status === 'rejected') {
      this.saveError = 'Der Spielekatalog konnte nicht geladen werden.';
    }
    this.changeDetector.markForCheck();
  }

  private requestEditorGame(id: string): Promise<Game> {
    return this.api.request<Game>('/api/games/' + encodeURIComponent(id) + '/editor');
  }

  private async loadGameForEdit(id: string): Promise<void> {
    this.busy = true;
    try {
      const game = await this.requestEditorGame(id);
      if (!this.destroyRef.destroyed) this.populateEditor(game);
    } catch (error) {
      this.saveError =
        error instanceof Error ? error.message : 'Spiel konnte nicht geladen werden.';
    } finally {
      this.busy = false;
      if (!this.destroyRef.destroyed) this.changeDetector.markForCheck();
    }
  }

  private populateEditor(game: Game): void {
    this.selectGameType(game.spiel_typ === 'JustOne' ? 'just-one' : 'smart10');
    this.editingGame = game;
    this.gameName = game.name;
    this.description = game.beschreibung ?? '';
    this.subject = game.fach ?? '';
    this.tags = game.tags?.join(', ') ?? '';
    this.isPublic = game.status === 'PUBLIC';
    this.questions = this.justOne
      ? game.fragen.map((question) => this.withClueJamWordSlots(question))
      : game.fragen;
    this.selectedQuestion = this.questions[0];
  }

  get editorGameLabel(): string {
    return this.legacyEdit ? 'Spiel' : this.justOne ? 'Clue Jam' : 'Brain 12';
  }

  private withClueJamWordSlots(question: Question): Question {
    const options = question.antwortmoeglichkeiten.map((option) => ({ ...option }));
    return { ...question, antwortmoeglichkeiten: options };
  }

  addClueWord(question: Question): void {
    question.antwortmoeglichkeiten.push({ text: '', ist_richtig: false });
    this.markEdited();
  }

  removeClueWord(question: Question, index: number): void {
    question.antwortmoeglichkeiten.splice(index, 1);
    this.markEdited();
  }

  editSelectedClueCards(): void {
    this.questions = [...this.selectedQuestions].map((index) =>
      this.withClueJamWordSlots(this.library[index]),
    );
    this.creationMode = 'new-questions';
    this.markEdited();
  }

  get justOne(): boolean {
    return this.selectedGameType === 'just-one';
  }
  selectGameType(type: 'smart10' | 'just-one'): void {
    if (this.aiBusy() || type === this.selectedGameType) return;
    this.detachJobDraft();
    this.clearAiSelection();
    this.selectedGameType = type;
    this.loadedCopyId = '';
    this.activateDraft();
    this.library = [];
    this.selectedQuestions.clear();
    this.selectedGameId = '';
  }
  newQuestion(): void {
    this.markEdited();
    const question: Question = {
      typ: this.justOne ? 'JUST_ONE' : this.smart10Mode,
      modus: this.justOne ? undefined : this.smart10Mode,
      frage: '',
      antwortmoeglichkeiten: this.justOne
        ? [{ text: '', ist_richtig: false }]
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
    };
    this.questionOrigins.set(question, 'Manuell');
    this.questions.push(question);
    this.selectedQuestion = question;
  }
  changeMode(): void {
    if (this.aiBusy()) return;
    if (this.copyLoaded || this.editingGame) {
      this.clearAiSelection();
      return;
    }
    this.activateDraft();
  }
  useAiMode(): void {
    this.smart10Mode = 'TRUE_FALSE';
    this.changeMode();
  }
  private activateDraft(): void {
    const key = this.copyLoaded
      ? 'copy:' + this.loadedCopyId
      : this.justOne
        ? 'just-one'
        : 'smart10:' + this.smart10Mode;
    if (key === this.activeDraft) return;
    this.drafts.set(this.activeDraft, {
      questions: this.questions,
      removed: this.removedQuestions(),
    });
    this.activeDraft = key;
    if (this.supportsAi) this.resetAiPreview();
    else this.clearAiSelection();
    const draft = this.drafts.get(key);
    this.questions = draft?.questions ?? [];
    this.removedQuestions.set(draft?.removed ?? []);
    this.markEdited();
    if (!draft) this.newQuestion();
  }
  private markEdited(): void {
    this.submitted = false;
    this.saved = null;
    this.saveError = '';
  }
  private hasQuestionContent(question: Question): boolean {
    return !!(
      question.frage.trim() ||
      question.karten?.some((card) => card.text.trim()) ||
      question.antwortmoeglichkeiten.some((option) => option.text.trim()) ||
      this.aiOriginals.has(question) ||
      this.clearedCards.get(question)?.size
    );
  }
  questionKey(question: Question): number {
    if (!this.questionKeys.has(question)) this.questionKeys.set(question, this.nextQuestionKey++);
    return this.questionKeys.get(question)!;
  }
  removeQuestion(question: Question): void {
    const index = this.questions.indexOf(question);
    if (index < 0 || this.busy) return;
    this.removedQuestions.update((removed) => [...removed, { question, index }]);
    this.questions = this.questions.filter((entry) => entry !== question);
    if (this.selectedQuestion === question)
      this.selectedQuestion = this.questions[Math.min(index, this.questions.length - 1)];
    this.markEdited();
  }
  restoreQuestion(removed: RemovedQuestion): void {
    if (!this.removedQuestions().includes(removed) || this.busy) return;
    this.questions.splice(Math.min(removed.index, this.questions.length), 0, removed.question);
    this.removedQuestions.update((entries) => entries.filter((entry) => entry !== removed));
    this.selectedQuestion = removed.question;
    this.markEdited();
  }
  clearCard(question: Question, card: Smart10Card): void {
    if (!card.text.trim() || this.busy) return;
    let backups = this.clearedCards.get(question);
    if (!backups) {
      backups = new Map();
      this.clearedCards.set(question, backups);
    }
    backups.set(card.position, { ...card });
    card.text = '';
    card.loesung =
      question.typ === 'TRUE_FALSE' ? true : question.typ === 'ORDERING' ? card.position : '';
    this.markEdited();
  }
  private cardBackup(question: Question, position: number): Smart10Card | undefined {
    return (
      this.clearedCards.get(question)?.get(position) ??
      this.aiOriginals.get(question)?.karten?.find((card) => card.position === position)
    );
  }
  canRestoreCard(question: Question, card: Smart10Card): boolean {
    const backup = this.cardBackup(question, card.position);
    return !!backup && (backup.text !== card.text || backup.loesung !== card.loesung);
  }
  restoreCard(question: Question, card: Smart10Card): void {
    const backup = this.cardBackup(question, card.position);
    if (!backup || this.busy) return;
    Object.assign(card, backup);
    this.clearedCards.get(question)?.delete(card.position);
    this.markEdited();
  }
  hasEmptyRecoverableCards(question: Question): boolean {
    return !!question.karten?.some(
      (card) => !card.text.trim() && this.canRestoreCard(question, card),
    );
  }
  restoreEmptyCards(question: Question): void {
    question.karten
      ?.filter((card) => !card.text.trim())
      .forEach((card) => this.restoreCard(question, card));
  }
  canRestoreQuestionText(question: Question): boolean {
    const original = this.aiOriginals.get(question);
    return !!original && question.frage !== original.frage;
  }
  restoreQuestionText(question: Question): void {
    const original = this.aiOriginals.get(question);
    if (!original || this.busy) return;
    question.frage = original.frage;
    this.markEdited();
  }
  async loadLibrary(): Promise<void> {
    if (!this.selectedGameId || this.sourcesBusy) return;
    this.libraryLoading.set(true);
    try {
      const game = await this.api.request<Game>(
        '/api/games/' + encodeURIComponent(this.selectedGameId) + '/library',
      );
      if (game.spiel_typ !== (this.justOne ? 'JustOne' : 'Smart10'))
        throw new Error('Bitte passenden Spieltyp auswählen.');
      if (this.creationMode === 'reuse-game') {
        this.loadedCopyId = this.selectedGameId;
        const hasCopyDraft = this.drafts.has('copy:' + this.loadedCopyId);
        this.activateDraft();
        if (!hasCopyDraft) {
          this.questions = this.justOne
            ? game.fragen.map((question) => this.withClueJamWordSlots(question))
            : game.fragen;
        }
        this.selectedQuestion =
          this.questions.find((question) => !this.questionComplete(question)) ?? this.questions[0];
        const source = this.catalog.find((entry) => entry.id === this.selectedGameId);
        this.description ||= source?.beschreibung ?? '';
        this.subject ||= source?.fach ?? '';
        this.tags ||= source?.tags?.join(', ') ?? '';
        this.markEdited();
      } else {
        this.library = game.fragen;
        this.selectedQuestions.clear();
      }
      this.saveError = '';
    } catch (error) {
      this.saveError = error instanceof Error ? error.message : 'Laden fehlgeschlagen';
    } finally {
      this.libraryLoading.set(false);
      this.changeDetector.markForCheck();
    }
  }
  toggleQuestion(index: number): void {
    this.selectedQuestions.has(index)
      ? this.selectedQuestions.delete(index)
      : this.selectedQuestions.add(index);
  }
  async readCsv(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file || this.sourcesBusy) return;
    input.value = '';
    this.csvFilename = file.name;
    this.csvError = '';
    this.csvLoading.set(true);
    try {
      if (file.size > 2_000_000) throw new Error('CSV-Datei ist größer als 2 MB.');
      const parsed = parseGameCsv(await file.text(), this.justOne);
      for (const question of parsed) this.questionOrigins.set(question, 'CSV-Import');
      this.questions = [...this.questions.filter((q) => this.hasQuestionContent(q)), ...parsed];
      this.selectedQuestion = parsed[0];
      const unit = this.aiCardCountLabel(parsed.length);
      this.csvMessage = `${parsed.length} ${unit} hinzugefügt. Prüfe die Karten und speichere das Spiel.`;
      this.markEdited();
    } catch (error) {
      this.csvMessage = '';
      this.csvError = error instanceof Error ? error.message : 'CSV ungültig';
    } finally {
      this.csvLoading.set(false);
      this.changeDetector.markForCheck();
    }
  }
  downloadTemplate(): void {
    const url = URL.createObjectURL(
      new Blob([csvTemplate(this.justOne ? 'JUST_ONE' : 'MIXED')], {
        type: 'text/csv;charset=utf-8',
      }),
    );
    const link = document.createElement('a');
    link.href = url;
    link.download = this.justOne ? 'clue-jam-vorlage.csv' : 'smart10-vorlage.csv';
    link.click();
    URL.revokeObjectURL(url);
  }
  async submit(): Promise<void> {
    if (this.busy || this.submitted || this.sourcesBusy || (this.editId && !this.editingGame))
      return;
    if (!this.canSave) {
      this.saveError =
        this.setupError || this.contentError || 'Vervollständige zuerst die markierten Inhalte.';
      return;
    }
    this.busy = true;
    this.saveError = '';
    this.submitted = false;
    const aiDraftId = this.jobDraftId ?? undefined;
    const availableJobIds = new Set(this.aiJobs.jobs().filter(job => !job.applied).map(job => job.id));
    const aiImportedJobIds = [...new Set(this.reviewQuestions
      .map(question => this.questionJobs.get(question))
      .filter((id): id is string => !!id && availableJobIds.has(id)))];
    const fields = {
      ...(aiDraftId ? { aiDraftId, aiImportedJobIds } : {}),
      name: this.gameName,
      beschreibung: this.description,
      fach: this.subject,
      tags: this.selectedTags,
    };
    const questions = (this.justOne ? this.reviewQuestions.map((question) => ({
      ...question,
      frage: question.frage.trim(),
      antwortmoeglichkeiten: question.antwortmoeglichkeiten.filter((option) => option.text.trim()),
    })) : this.reviewQuestions);
    try {
      if (this.editingGame) {
        this.saved = await this.games.updateGame(this.editingGame.id, {
          ...(this.legacyEdit ? { metadataOnly: true } : { ...this.editingGame, fragen: questions }),
          ...fields,
          status: this.isPublic
            ? 'PUBLIC'
            : this.editingGame.status === 'DRAFT'
              ? 'DRAFT'
              : 'PRIVATE',
        });
      } else if (this.copyLoaded) {
        this.saved = await this.games.copyGame(this.loadedCopyId, {
          ...fields,
          status: this.isPublic ? 'PUBLIC' : 'PRIVATE',
          fragen: questions,
        });
      } else {
        this.saved = await this.games.createGame({
          ...fields,
          id: crypto.randomUUID(),
          spiel_typ: this.justOne ? 'JustOne' : 'Smart10',
          zweige: [],
          status: this.isPublic ? 'PUBLIC' : 'PRIVATE',
          fragen: questions.map((q) => ({
            ...q,
            id: undefined,
            karten: q.karten?.map((c) => ({ ...c, id: undefined })),
          })),
        });
      }
      this.submitted = true;
      if (this.saved) {
        this.keepJobsWithSavedGame(this.saved);
        if (aiDraftId) void this.aiJobs.refresh();
      }
      await this.router.navigate(
        ['/myGames'],
        this.editingGame ? {} : { info: { gameCreated: true } },
      );
    } catch (error) {
      this.saveError = error instanceof Error ? error.message : 'Speichern fehlgeschlagen';
    } finally {
      this.busy = false;
    }
  }
}
