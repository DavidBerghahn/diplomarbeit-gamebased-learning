import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';

import { GameRestService } from '../game-rest.service';
import { AuthService } from '../auth.service';
import { MultiplayerRoomState } from '../multiplayer-websocket.service';
import { Lobby } from './lobby';

describe('Lobby', () => {
  let component: Lobby;
  let fixture: ComponentFixture<Lobby>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Lobby],
      providers: [
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({}) } },
        },
        { provide: GameRestService, useValue: { getGame: vi.fn() } },
        { provide: AuthService, useValue: { loadProfile: vi.fn().mockResolvedValue(null) } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(Lobby);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  function showClueJam(
    view: Partial<NonNullable<MultiplayerRoomState['justOne']>>,
    selfId = 'guesser',
  ) {
    component.room.set({
      code: '4321',
      gameId: 'clue',
      gameName: 'Beispiel',
      phase: 'PLAYING',
      gameType: 'JustOne',
      hostId: 'host',
      hostName: 'Host',
      selfId,
      teams: [0, 1].map((number) => ({
        number,
        members: [],
        leader: null,
        points: 0,
        eliminated: false,
        passed: false,
      })),
      players: [{ id: 'guesser', name: 'Lea', host: false, team: 0 }],
      currentTeam: 0,
      currentQuestion: { prompt: '', mode: 'FREE_TEXT', cards: [] },
      questionIndex: 0,
      questionsTotal: 2,
      selectedCard: null,
      turnDeadline: null,
      lastAnswer: null,
      assignmentMode: 'self',
      demo: false,
      expiresAt: 0,
      turnSeconds: 20,
      sessionId: null,
      saveError: null,
      justOne: {
        phase: 'CLUES',
        guesser: 'guesser',
        number: null,
        clues: [],
        submitted: [],
        guess: null,
        attempts: [],
        round: 0,
        team: 0,
        submittedTeams: 0,
        reviewId: null,
        ...view,
      },
    });
    fixture.detectChanges();
  }

  it('shows Brain 12 turn, leader, nearby clock, and banked points in the compact play view', () => {
    component.room.set({
      code: '4321',
      gameId: 'brain',
      gameName: 'Beispiel',
      phase: 'PLAYING',
      gameType: 'Smart10',
      hostId: 'host',
      hostName: 'Host',
      selfId: 'leader',
      teams: [
        {
          number: 0,
          members: ['leader', 'member'],
          leader: 'leader',
          points: 7,
          securedPoints: 5,
          blockPoints: 2,
          eliminated: false,
          passed: false,
        },
        {
          number: 1,
          members: ['other'],
          leader: 'other',
          points: 3,
          securedPoints: 3,
          blockPoints: 0,
          eliminated: false,
          passed: false,
        },
      ],
      players: [
        { id: 'leader', name: 'Lea', host: false, team: 0 },
        { id: 'member', name: 'Max', host: false, team: 0 },
        { id: 'other', name: 'Kim', host: false, team: 1 },
      ],
      currentTeam: 0,
      currentQuestion: {
        prompt: 'Welche Aussagen stimmen?',
        mode: 'TRUE_FALSE',
        cards: Array.from({ length: 12 }, (_, i) => ({
          id: String(i),
          text: 'Aussage ' + i,
          state: 'open',
        })),
      },
      questionIndex: 1,
      questionsTotal: 3,
      selectedCard: null,
      turnDeadline: Date.now() + 14_000,
      lastAnswer: null,
      assignmentMode: 'random',
      demo: false,
      expiresAt: 0,
      turnSeconds: 20,
      sessionId: null,
      saveError: null,
    });
    component.turnSeconds.set(14);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    const board = root.querySelector('.brain-board')!;
    expect(root.querySelector('.brain-live-page')).not.toBeNull();
    expect(board.querySelector('.active-team')?.textContent).toContain('Dein Team ist am Zug');
    expect(board.querySelector('.active-team')?.textContent).toContain('Team 1');
    expect(board.querySelector('.active-leader')?.textContent).toContain('Lea');
    expect(board.querySelector('.active-leader')?.textContent).toContain('Du');
    expect(board.querySelector('[role="timer"]')?.textContent).toContain('00:14');
    expect(board.querySelectorAll('.brain-card').length).toBe(12);
    expect(board.querySelectorAll('.brain-card:disabled').length).toBe(0);
    expect(board.querySelector('.brain-inline-controls .pass-button')).not.toBeNull();
    expect(root.querySelector('.brain-team-score.current')?.textContent).toContain(
      '5 gesichert · 2 im Block',
    );
    expect(root.querySelector('.brain-team-score.current .score-points')?.textContent).toContain(
      '7',
    );
    expect(root.querySelectorAll('.brain-team-members[open]').length).toBe(0);

    component.room.update((room) => ({ ...room!, currentTeam: 1 }));
    fixture.detectChanges();
    expect(board.querySelector('.active-team')?.textContent).toContain('Team 2');
    expect(board.querySelector('.active-leader')?.textContent).toContain('Kim');
    expect(board.querySelectorAll('.brain-card:disabled').length).toBe(12);
    expect(board.querySelector('.pass-button')).toBeNull();

    component.room.update((room) => ({
      ...room!,
      phase: 'FINISHED',
      teams: room!.teams.map((team) =>
        team.number === 1 ? { ...team, members: [], leader: null } : team,
      ),
    }));
    fixture.detectChanges();
    const finalScores = root.querySelector('.score-list')!;
    expect(finalScores.querySelectorAll('.score-row').length).toBe(1);
    expect(finalScores.textContent).toContain('Team 1');
    expect(finalScores.textContent).not.toContain('Team 2');
  });

  it('starts on clues with the assigned card number and no manual card selection', () => {
    showClueJam({ number: 2 });
    const board = fixture.nativeElement.querySelector('.clue-board');
    expect(board.textContent).toContain('Hinweise sammeln');
    expect(board.querySelector('.clue-words').textContent).toContain('2');
    expect(board.querySelector('.clue-cards')).toBeNull();
  });

  it('waits after a tip and sends the current review ID with the host verdict', async () => {
    showClueJam({ phase: 'WAITING', submittedTeams: 1 });
    expect(fixture.nativeElement.textContent).toContain('1 von 2 Teams haben getippt.');
    expect(fixture.nativeElement.querySelector('.clue-actions')).toBeNull();

    const send = vi.spyOn(component.multiplayer, 'justOne').mockResolvedValue(component.room()!);
    showClueJam(
      {
        phase: 'DECISION',
        team: 1,
        guesser: 'other',
        reviewId: 'attempt',
        word: 'Baum',
        guess: 'Baum',
        clues: [{ player: 'Lea', text: 'Wald', duplicate: true }],
        submittedTeams: 2,
      },
      'host',
    );
    expect(fixture.nativeElement.querySelector('.clue-board').textContent).toContain(
      'Wald · doppelt',
    );
    const invalid: HTMLButtonElement = fixture.nativeElement.querySelector(
      '.clue-actions button:last-child',
    );
    invalid.click();
    expect(send).toHaveBeenCalledWith('4321', 'judge', {
      round: 0,
      reviewId: 'attempt',
      correct: false,
    });
    await fixture.whenStable();
  });

  it('keeps a newer Clue Jam broadcast when an older direct reply arrives', () => {
    showClueJam({ phase: 'WAITING', submittedTeams: 2 });
    const room = component.room()!;
    component.room.set({ ...room, clueRevision: 7 });
    Reflect.get(component.multiplayer, 'handleMessage').call(
      component.multiplayer,
      new MessageEvent('message', {
        data: JSON.stringify({
          type: 'room_state',
          requestId: 'earlier-guess',
          data: { ...room, clueRevision: 6, justOne: { ...room.justOne, submittedTeams: 1 } },
        }),
      }),
    );
    expect(component.room()?.justOne?.submittedTeams).toBe(2);
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
