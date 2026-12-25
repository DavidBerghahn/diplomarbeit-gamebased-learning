import { DestroyRef, Injectable, inject, signal } from '@angular/core';
import type { NameEffect } from './player-name';
import { ApiService } from './api.service';
import { Game } from './model/game.model';

export interface MultiplayerCard {
  id: string;
  text: string;
  state: 'open' | 'resolved';
  solution?: string | boolean | number;
}
export interface MultiplayerQuestion {
  prompt: string;
  mode: 'TRUE_FALSE' | 'FREE_TEXT' | 'ORDERING';
  cards: MultiplayerCard[];
}
export interface MultiplayerPlayer {
  id: string;
  name: string;
  nameEffect?: NameEffect;
  host: boolean;
  team: number;
}
export interface MultiplayerTeam {
  number: number;
  members: string[];
  leader: string | null;
  points: number;
  securedPoints?: number;
  blockPoints?: number;
  eliminated: boolean;
  passed: boolean;
}
export interface MultiplayerAnswerFeedback {
  correct: boolean;
  team: number;
  cardId: string;
  solution: string | boolean | number | null;
  answeredBy: string;
}
export interface MultiplayerRoomState {
  selfId?: string;
  code: string;
  gameId: string;
  gameName: string;
  phase: 'LOBBY' | 'PLAYING' | 'FINISHED';
  hostId: string;
  hostName: string;
  hostNameEffect?: NameEffect;
  players: MultiplayerPlayer[];
  teams: MultiplayerTeam[];
  currentQuestion: MultiplayerQuestion;
  questionIndex: number;
  questionsTotal: number;
  currentTeam: number;
  selectedCard: string | null;
  turnDeadline: number | null;
  lastAnswer: MultiplayerAnswerFeedback | null;
  gameType: string;
  assignmentMode: 'self' | 'random';
  demo: boolean;
  expiresAt: number;
  turnSeconds: number;
  sessionId: string | null;
  saveError: string | null;
  clueRevision?: number;
  roomRevision?: number;
  justOne?: {
    phase: 'CLUES' | 'GUESS' | 'WAITING' | 'DECISION' | 'RESULT';
    guesser: string | null;
    round: number;
    reviewTeam?: number | null;
    clueGivers?: number;
    team: number | null;
    submittedTeams: number;
    roundTeams?: number;
    reviewId: string | null;
    number: number | null;
    word?: string;
    guess: string | null;
    clues: { player: string; text: string; duplicate: boolean }[];
    submitted: string[];
    attempts: { id: string; team: number; awarded: boolean; invalidated: boolean }[];
  };
}

@Injectable({ providedIn: 'root' })
export class MultiplayerWebSocketService {
  private readonly api = inject(ApiService);
  private readonly destroyRef = inject(DestroyRef);
  readonly room = signal<MultiplayerRoomState | null>(null);
  readonly error = signal('');
  readonly waitingSeconds = signal<number | null>(null);
  readonly reconnecting = signal(false);
  private readonly timeoutMs = 60_000;
  private readonly waitDeadlines = new Set<{ deadline: number }>();
  private readonly closedRooms = new Set<string>();
  private waitTimer?: ReturnType<typeof setInterval>;
  private heartbeat?: ReturnType<typeof setInterval>;
  private recovering?: Promise<void>;
  private endRecoveryWait?: () => void;
  private generation = 0;
  private leaving = false;
  private ready = false;
  private socket?: WebSocket;
  private connectPromise?: Promise<WebSocket>;
  private readonly pending = new Map<
    string,
    { socket: WebSocket; resolve: (value: unknown) => void; reject: (reason?: unknown) => void }
  >();

  constructor() {
    this.destroyRef.onDestroy(() => {
      this.generation++;
      this.leaving = true;
      this.room.set(null);
      this.stopHeartbeat();
      clearInterval(this.waitTimer);
      this.socket?.close();
      this.pending.forEach((request) => request.reject(new Error('Spielverbindung beendet.')));
    });
  }

  get connectionId(): string | null {
    return this.room()?.selfId ?? null;
  }

  async createRoom(
    game: Game,
    displayName: string,
    teamCount: number,
    assignmentMode: 'self' | 'random',
    turnSeconds = 20,
    hostPlays = false,
  ): Promise<MultiplayerRoomState> {
    return this.send<MultiplayerRoomState>({
      type: 'mp_create',
      gameId: game.id,
      ...(game.id.startsWith('demo-') ? { game } : {}),
      displayName,
      teamCount,
      assignmentMode,
      turnSeconds,
      hostPlays,
    });
  }

  async joinRoom(code: string, displayName: string): Promise<MultiplayerRoomState> {
    return this.send<MultiplayerRoomState>({ type: 'mp_join', code, displayName });
  }

  startRoom(code: string, allowUneven = false): Promise<MultiplayerRoomState> {
    return this.send({ type: 'mp_start', code, allowUneven });
  }
  selectCard(code: string, cardId: string): Promise<MultiplayerRoomState> {
    return this.send({ type: 'mp_select_card', code, cardId });
  }
  answer(code: string, answer: string | boolean | number): Promise<MultiplayerRoomState> {
    return this.send({ type: 'mp_answer', code, answer });
  }
  pass(code: string): Promise<MultiplayerRoomState> {
    return this.send({ type: 'mp_pass', code });
  }
  chooseTeam(code: string, team: number, playerId?: string): Promise<MultiplayerRoomState> {
    return this.send({ type: 'mp_team', code, team, ...(playerId ? { playerId } : {}) });
  }
  retrySave(code: string): Promise<MultiplayerRoomState> {
    return this.send({ type: 'mp_retry_save', code });
  }
  justOne(
    code: string,
    action: string,
    data: Record<string, unknown> = {},
  ): Promise<MultiplayerRoomState> {
    return this.send({ type: 'mp_just_one', code, action, ...data });
  }
  async leave(): Promise<void> {
    if (this.leaving) return;
    const code = this.room()?.code;
    const wasRecovering = this.reconnecting();
    this.leaving = true;
    this.generation++;
    this.endRecoveryWait?.();
    this.endRecoveryWait = undefined;
    this.recovering = undefined;
    this.connectPromise = undefined;
    this.stopHeartbeat();
    try {
      if (code && (wasRecovering || (this.ready && this.socket?.readyState === WebSocket.OPEN))) {
        const deadline = Date.now() + this.timeoutMs;
        const endWait = this.trackWait(deadline);
        try {
          if (!this.ready) {
            const previous = this.socket;
            this.socket = undefined;
            previous?.close();
          }
          // A fresh authenticated socket can explicitly leave a detached membership.
          await this.leaveMembership(code, deadline, wasRecovering);
        } finally {
          endWait();
        }
      }
    } finally {
      this.room.set(null);
      this.reconnecting.set(false);
      const socket = this.socket;
      this.socket = undefined;
      this.ready = false;
      socket?.close();
      this.leaving = false;
    }
  }

  private async leaveMembership(
    code: string,
    deadline: number,
    wasRecovering: boolean,
  ): Promise<void> {
    const generation = this.generation;
    while (generation === this.generation && Date.now() < deadline) {
      const socket = await this.connect(deadline);
      try {
        await this.sendOn(socket, { type: 'mp_leave', code }, deadline);
        return;
      } catch (error) {
        // The replacement socket can arrive before the server observes the previous socket closing.
        if (
          !wasRecovering ||
          !(error instanceof Error) ||
          !error.message.includes('Keine getrennte Raumteilnahme für dieses Konto verfügbar.')
        )
          throw error;
        await new Promise<void>((resolve) =>
          setTimeout(resolve, Math.min(1_000, Math.max(0, deadline - Date.now()))),
        );
      }
    }
    throw this.timeoutError();
  }

  private async send<T>(payload: Record<string, unknown>): Promise<T> {
    if (this.reconnecting() || this.leaving) {
      throw new Error('Die Spielverbindung wird gerade wiederhergestellt.');
    }
    const generation = this.generation;
    const deadline = Date.now() + this.timeoutMs;
    const endWait = this.trackWait(deadline);
    if (payload['type'] === 'mp_create') this.closedRooms.clear();
    if (payload['type'] === 'mp_join') this.closedRooms.delete(String(payload['code']));
    this.error.set('');
    try {
      const socket = await this.connect(deadline);
      if (generation !== this.generation) throw new Error('Spielverbindung beendet.');
      return await this.sendOn<T>(socket, payload, deadline);
    } finally {
      endWait();
    }
  }

  private timeoutError(): Error {
    return new Error('Der Spielserver hat innerhalb einer Minute nicht geantwortet.');
  }

  private trackWait(deadline: number): () => void {
    const entry = { deadline };
    this.waitDeadlines.add(entry);
    this.updateWait();
    this.waitTimer ??= setInterval(() => this.updateWait(), 200);
    return () => {
      this.waitDeadlines.delete(entry);
      if (!this.waitDeadlines.size) {
        clearInterval(this.waitTimer);
        this.waitTimer = undefined;
      }
      this.updateWait();
    };
  }

  private updateWait(): void {
    const deadlines = [...this.waitDeadlines].map((entry) => entry.deadline);
    this.waitingSeconds.set(
      deadlines.length
        ? Math.max(0, Math.ceil((Math.min(...deadlines) - Date.now()) / 1000))
        : null,
    );
  }

  private withinDeadline<T>(promise: Promise<T>, deadline: number): Promise<T> {
    return new Promise<T>((resolve, reject) => {
      const timeout = setTimeout(
        () => reject(this.timeoutError()),
        Math.max(0, deadline - Date.now()),
      );
      promise.then(resolve, reject).finally(() => clearTimeout(timeout));
    });
  }

  private sendOn<T>(
    socket: WebSocket,
    payload: Record<string, unknown>,
    deadline: number,
  ): Promise<T> {
    const requestId = crypto.randomUUID();
    return new Promise<T>((resolve, reject) => {
      const timeout = setTimeout(
        () => {
          this.pending.delete(requestId);
          reject(this.timeoutError());
          // A missing response may mean the connection is stuck. Do not replay a game action.
          socket.close();
        },
        Math.max(0, deadline - Date.now()),
      );
      const complete = () => {
        clearTimeout(timeout);
        this.pending.delete(requestId);
      };
      this.pending.set(requestId, {
        socket,
        resolve: (value) => {
          complete();
          resolve(value as T);
        },
        reject: (reason) => {
          complete();
          reject(reason);
        },
      });
      try {
        if (socket.readyState !== WebSocket.OPEN || deadline <= Date.now())
          throw this.timeoutError();
        socket.send(JSON.stringify({ requestId, ...payload }));
      } catch (error) {
        complete();
        reject(error);
      }
    });
  }

  private connect(deadline: number): Promise<WebSocket> {
    if (this.ready && this.socket?.readyState === WebSocket.OPEN)
      return Promise.resolve(this.socket);
    if (this.connectPromise) return this.connectPromise;

    const generation = this.generation;
    const opening = this.openSocket(deadline, generation);
    this.connectPromise = opening;
    const clear = () => {
      if (this.connectPromise === opening) this.connectPromise = undefined;
    };
    void opening.then(clear, clear);
    return opening;
  }

  private async openSocket(deadline: number, generation: number): Promise<WebSocket> {
    const { ticket } = await this.withinDeadline(
      this.api.request<{ ticket: string }>('/api/smart10/ws-ticket', {}),
      deadline,
    );
    if (generation !== this.generation) throw new Error('Spielverbindung beendet.');
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const backendHost =
      window.location.port === '4200' ? `${window.location.hostname}:8080` : window.location.host;
    const socket = new WebSocket(`${protocol}//${backendHost}/user-socket`);
    this.socket = socket;
    this.ready = false;
    try {
      await this.withinDeadline(
        new Promise<void>((resolve, reject) => {
          socket.onopen = () => {
            if (this.socket !== socket || generation !== this.generation) {
              socket.close();
              reject(new Error('Spielverbindung beendet.'));
              return;
            }
            void this.sendOn(socket, { type: 'bind_ticket', ticket }, deadline).then(() => {
              if (this.socket !== socket || generation !== this.generation) {
                reject(new Error('Spielverbindung beendet.'));
                return;
              }
              this.ready = true;
              resolve();
            }, reject);
          };
          socket.onmessage = (event) => {
            if (this.socket === socket) this.handleMessage(event);
          };
          socket.onerror = () => {
            reject(new Error('WebSocket-Verbindung zum Spielserver fehlgeschlagen.'));
            socket.close();
          };
          socket.onclose = () => {
            const failure = new Error('Die Spielverbindung wurde unterbrochen.');
            this.pending.forEach((request) => {
              if (request.socket === socket) request.reject(failure);
            });
            if (this.socket === socket) {
              this.socket = undefined;
              this.ready = false;
              this.stopHeartbeat();
              if (this.room() && !this.leaving) this.startRecovery();
            }
            reject(failure);
          };
        }),
        deadline,
      );
      return socket;
    } catch (error) {
      socket.close();
      throw error;
    }
  }

  private startRecovery(): void {
    if (this.recovering || this.leaving || !this.room()) return;
    const code = this.room()!.code;
    const generation = this.generation;
    const deadline = Date.now() + this.timeoutMs;
    this.reconnecting.set(true);
    this.error.set('');
    const endWait = this.trackWait(deadline);
    this.endRecoveryWait = endWait;
    // Let the promise of the old connection settle before attempting a new ticket.
    const recovery = Promise.resolve().then(async () => {
      while (
        generation === this.generation &&
        this.room()?.code === code &&
        Date.now() < deadline
      ) {
        try {
          const attemptDeadline = Math.min(deadline, Date.now() + 8_000);
          const socket = await this.connect(attemptDeadline);
          await this.sendOn<MultiplayerRoomState>(
            socket,
            { type: 'mp_resume', code },
            attemptDeadline,
          );
          if (generation !== this.generation || this.socket !== socket || !this.ready) continue;
          this.error.set('');
          this.startHeartbeat();
          return;
        } catch {
          if (generation !== this.generation || this.room()?.code !== code) break;
          this.socket?.close();
          await new Promise<void>((resolve) =>
            setTimeout(resolve, Math.min(1_000, Math.max(0, deadline - Date.now()))),
          );
        }
      }
      if (generation === this.generation && this.room()?.code === code) {
        this.room.set(null);
        this.error.set(
          'Die Spielverbindung konnte innerhalb einer Minute nicht wiederhergestellt werden.',
        );
      }
    });
    this.recovering = recovery;
    void recovery.finally(() => {
      endWait();
      if (this.recovering === recovery) {
        this.recovering = undefined;
        this.endRecoveryWait = undefined;
        this.reconnecting.set(false);
      }
    });
  }

  private startHeartbeat(): void {
    if (this.heartbeat) return;
    this.heartbeat = setInterval(() => {
      const socket = this.socket;
      if (!this.room() || !this.ready || !socket || this.reconnecting() || this.pending.size)
        return;
      void this.sendOn(socket, { type: 'mp_ping' }, Date.now() + this.timeoutMs).catch(() => {
        if (this.socket === socket) socket.close();
      });
    }, 15_000);
  }

  private stopHeartbeat(): void {
    clearInterval(this.heartbeat);
    this.heartbeat = undefined;
  }

  private handleMessage(event: MessageEvent<string>): void {
    const response = JSON.parse(event.data) as {
      requestId?: string;
      type: string;
      data?: MultiplayerRoomState;
      message?: string;
      code?: string;
    };
    if (response.type === 'room_closed') {
      const closedCode = response.code ?? this.room()?.code;
      if (closedCode) this.closedRooms.add(closedCode);
      if (!response.code || response.code === this.room()?.code) {
        this.room.set(null);
        this.stopHeartbeat();
        this.error.set(response.message ?? 'Raum geschlossen.');
      }
    }
    if (response.type === 'room_state' && response.data) {
      const incoming = response.data;
      const current = this.room();
      // A direct reply can arrive after a newer broadcast from a different team's action.
      const olderClueState =
        incoming.code === current?.code &&
        incoming.clueRevision !== undefined &&
        current.clueRevision !== undefined &&
        incoming.clueRevision < current.clueRevision;
      const olderRoomState =
        incoming.code === current?.code &&
        incoming.roomRevision !== undefined &&
        current.roomRevision !== undefined &&
        incoming.roomRevision < current.roomRevision;
      if (
        !this.leaving &&
        !this.closedRooms.has(incoming.code) &&
        !olderClueState &&
        !olderRoomState
      ) {
        const selfId = incoming.selfId ?? current?.selfId;
        this.room.set(selfId ? { ...incoming, selfId } : incoming);
        this.startHeartbeat();
      }
    }
    if (!response.requestId) return;
    const request = this.pending.get(response.requestId);
    if (!request) return;
    this.pending.delete(response.requestId);
    if (
      response.type === 'room_state' &&
      response.data &&
      this.closedRooms.has(response.data.code)
    ) {
      request.reject(new Error('Der Spielraum wurde geschlossen.'));
    } else if (response.type === 'error') {
      const message = response.message ?? 'Unbekannter Multiplayer-Fehler.';
      if (!this.reconnecting()) this.error.set(message);
      request.reject(new Error(message));
    } else request.resolve(response.data);
  }
}
