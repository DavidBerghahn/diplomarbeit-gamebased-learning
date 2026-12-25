import { gameTitleLabel, gameTypeLabel, turnClock } from '../model/game-branding';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { PlayerName } from '../player-name';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../auth.service';
import { GameRestService } from '../game-rest.service';
import { DEMO_SMART10_GAMES } from '../model/demo-games';
import { Game } from '../model/game.model';
import {
  MultiplayerRoomState,
  MultiplayerTeam,
  MultiplayerWebSocketService,
} from '../multiplayer-websocket.service';

@Component({
  selector: 'app-lobby',
  imports: [FormsModule, PlayerName],
  templateUrl: './lobby.html',
  styleUrl: './lobby.css',
})
export class Lobby implements OnInit, OnDestroy {
  readonly gameTitleLabel = gameTitleLabel;
  readonly gameTypeLabel = gameTypeLabel;
  readonly turnClock = turnClock;
  private readonly teamColors = [
    'var(--team-sse)',
    'var(--team-medt)',
    'var(--team-medz)',
    'var(--team-elt)',
    '#586b31',
    '#685586',
  ];
  teamColor(number: number): string {
    return this.teamColors[number] ?? 'var(--app-border)';
  }

  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly gameRestService = inject(GameRestService);
  readonly multiplayer = inject(MultiplayerWebSocketService);

  readonly game = signal<Game | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly profileName = signal('Spieler');
  readonly teamCount = signal(4);
  readonly assignmentMode = signal<'self' | 'random'>('self');
  readonly answerDraft = signal('');
  readonly turnSeconds = signal(20);
  readonly configuredSeconds = signal(20);
  readonly hostPlays = signal(false);
  readonly allowUneven = signal(false);
  readonly busy = signal(false);
  readonly clueDraft = signal('');
  readonly secondClueDraft = signal('');
  readonly guessDraft = signal('');
  readonly uneven = computed(() => {
    const sizes = this.room()?.teams.map((team) => team.members.length) ?? [0];
    return Math.max(...sizes) - Math.min(...sizes) > 1;
  });
  private timer?: ReturnType<typeof setInterval>;

  readonly room = this.multiplayer.room;
  readonly playingBrain12 = computed(() => {
    const room = this.room();
    return room?.phase === 'PLAYING' && room.gameType === 'Smart10';
  });
  readonly displayedTeams = computed(() => {
    const room = this.room();
    const teams = room?.teams ?? [];
    return room?.gameType === 'Smart10' && room.phase === 'FINISHED'
      ? teams.filter((team) => team.members.length > 0)
      : teams;
  });
  readonly currentPlayer = computed(
    () =>
      this.room()?.players.find((player) => player.id === this.multiplayer.connectionId) ?? null,
  );
  readonly currentTeam = computed(() => {
    const room = this.room();
    return room?.teams.find((team) => team.number === room.currentTeam) ?? null;
  });
  readonly isHost = computed(() => this.room()?.hostId === this.multiplayer.connectionId);
  readonly isCurrentLeader = computed(
    () => this.currentTeam()?.leader === this.multiplayer.connectionId,
  );

  async ngOnInit(): Promise<void> {
    try {
      const profile = await this.authService.loadProfile();
      this.profileName.set(profile?.displayName || profile?.username || 'Spieler');
    } catch {
      /* The WebSocket still receives the login name when available. */
    }

    const id = this.route.snapshot.paramMap.get('id');
    if (id) {
      const localGame = DEMO_SMART10_GAMES.find((game) => game.id === id);
      try {
        this.game.set(localGame ?? (await this.gameRestService.getGame(id)));
      } catch {
        this.game.set(localGame ?? null);
        this.error.set('Dieses Spiel konnte nicht geladen werden.');
      }
      this.loading.set(false);
    } else if (this.room()) {
      this.loading.set(false);
    } else {
      this.loading.set(false);
    }

    this.timer = setInterval(() => this.updateTurnTimer(), 250);
  }

  ngOnDestroy(): void {
    if (this.timer) clearInterval(this.timer);
    if (this.room()) void this.multiplayer.leave().catch(() => {});
  }

  get answerCount(): number {
    return (
      this.game()?.fragen.reduce(
        (sum, question) => sum + question.antwortmoeglichkeiten.length,
        0,
      ) ?? 0
    );
  }

  async createLobby(): Promise<void> {
    const game = this.game();
    if (!game || this.busy() || this.multiplayer.reconnecting()) return;
    if (game.spielbar === false) {
      this.error.set(game.startHinweis || 'Dieses Spiel ist noch nicht spielbereit.');
      return;
    }
    await this.run(() =>
      this.multiplayer.createRoom(
        game,
        this.profileName(),
        this.teamCount(),
        this.assignmentMode(),
        this.configuredSeconds(),
        this.hostPlays(),
      ),
    );
  }

  async startGame(): Promise<void> {
    const room = this.room();
    if (!room || !this.isHost()) return;
    await this.run(() => this.multiplayer.startRoom(room.code, this.allowUneven()));
  }

  async selectCard(cardId: string): Promise<void> {
    const room = this.room();
    if (!room || !this.isCurrentLeader() || room.phase !== 'PLAYING') return;
    await this.run(() => this.multiplayer.selectCard(room.code, cardId));
  }

  async answerTrueFalse(answer: boolean): Promise<void> {
    await this.answer(answer);
  }
  async answerText(): Promise<void> {
    await this.answer(this.answerDraft());
  }
  async answerOrdering(): Promise<void> {
    const value = Number(this.answerDraft());
    if (Number.isInteger(value)) await this.answer(value);
  }

  async passTurn(): Promise<void> {
    const room = this.room();
    if (room) await this.run(() => this.multiplayer.pass(room.code));
  }

  playersForTeam(team: MultiplayerTeam): string[] {
    const room = this.room();
    return team.members.map(
      (id) => room?.players.find((player) => player.id === id)?.name ?? 'Spieler',
    );
  }

  isOpen(card: { state: string }): boolean {
    return card.state === 'open';
  }

  answerLabel(value: string | boolean | number | null): string {
    if (value === true) return 'Wahr';
    if (value === false) return 'Falsch';
    return value === null ? '–' : String(value);
  }

  playerName(id: string | null | undefined): string {
    return (
      this.room()?.players.find((player) => player.id === id)?.name ??
      (this.room()?.phase === 'LOBBY' ? 'wird zum Start ausgelost' : '–')
    );
  }
  playerEffect(id: string | null | undefined) {
    return this.room()?.players.find((player) => player.id === id)?.nameEffect;
  }

  async chooseTeam(team: number, playerId?: string): Promise<void> {
    const room = this.room();
    if (room) await this.run(() => this.multiplayer.chooseTeam(room.code, team, playerId));
  }
  async retrySave(): Promise<void> {
    const room = this.room();
    if (room) await this.run(() => this.multiplayer.retrySave(room.code));
  }

  submitClues(): void {
    const first = this.clueDraft().trim();
    const second = this.secondClueDraft().trim();
    if (first) void this.justOne('clue', { words: second ? [first, second] : [first] });
  }

  readonly activeClueTeam = computed(() => {
    const room = this.room();
    if (room?.phase !== 'PLAYING' || !room.justOne) return null;
    const turn = room.justOne;
    switch (turn.phase) {
      case 'DECISION':
        return turn.reviewTeam ?? null;
      case 'CLUES':
      case 'GUESS':
        return this.currentPlayer()?.team === turn.team ? turn.team : null;
      default:
        return null;
    }
  });

  readonly clueWinners = computed(() => {
    const room = this.room();
    if (!room?.justOne || room.phase !== 'FINISHED' || !room.teams.length) return [];
    const topScore = Math.max(...room.teams.map((team) => team.points));
    return room.teams.filter((team) => team.points === topScore);
  });

  readonly clueAccent = computed(() => {
    const team = this.activeClueTeam();
    if (team !== null) return this.teamColor(team);
    const winners = this.clueWinners();
    return winners.length === 1 ? this.teamColor(winners[0].number) : null;
  });

  async returnHome(): Promise<void> {
    await this.multiplayer.leave().catch(() => {});
    await this.router.navigate(['/home']);
  }

  async justOne(action: string, data: Record<string, unknown> = {}): Promise<void> {
    const room = this.room();
    if (!room?.justOne || this.busy()) return;
    const round = room.justOne.round;
    await this.run(() => this.multiplayer.justOne(room.code, action, { round, ...data }));
    if (!this.error()) {
      this.clueDraft.set('');
      this.secondClueDraft.set('');
      this.guessDraft.set('');
    }
  }
  async leave(): Promise<void> {
    await this.multiplayer.leave().catch(() => {});
    await this.router.navigate(['/games']);
  }

  private async answer(answer: string | boolean | number): Promise<void> {
    const room = this.room();
    if (!room || !this.isCurrentLeader() || room.selectedCard === null) return;
    await this.run(() => this.multiplayer.answer(room.code, answer));
    this.answerDraft.set('');
  }

  private async run(action: () => Promise<MultiplayerRoomState>): Promise<void> {
    if (this.busy() || this.multiplayer.reconnecting()) return;
    this.busy.set(true);
    this.error.set('');
    try {
      await action();
    } catch (error) {
      if (!this.multiplayer.reconnecting()) {
        this.error.set(
          error instanceof Error ? error.message : 'Der Multiplayer-Befehl ist fehlgeschlagen.',
        );
      }
    } finally {
      this.busy.set(false);
    }
  }

  private updateTurnTimer(): void {
    const deadline = this.room()?.turnDeadline;
    const seconds = deadline ? Math.max(0, Math.ceil((deadline - Date.now()) / 1000)) : 0;
    this.turnSeconds.set(seconds);
  }
}
