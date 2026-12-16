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
        phase: 'NUMBER',
        guesser: 'guesser',
        number: null,
        clues: [],
        submitted: [],
        guess: null,
        attempts: [],
        round: 0,
        potSize: 6,
        takenNumbers: [2],
        drawTeam: 0,
        team: 0,
        submittedTeams: 0,
        reviewId: null,
        ...view,
      },
    });
    fixture.detectChanges();
  }

  it('shows six positions and prevents selecting a taken card', () => {
    showClueJam({});
    const cards: NodeListOf<HTMLButtonElement> =
      fixture.nativeElement.querySelectorAll('.clue-cards button');
    expect(cards).toHaveLength(6);
    expect(cards[1].disabled).toBe(true);
    expect(cards[5].disabled).toBe(false);
  });

  it('waits after a tip and sends the current review ID with the host verdict', async () => {
    showClueJam({ phase: 'WAITING', submittedTeams: 1 });
    expect(fixture.nativeElement.textContent).toContain('1 von 2 Teams haben getippt.');
    expect(fixture.nativeElement.querySelector('.clue-actions')).toBeNull();

    const send = vi.spyOn(component.multiplayer, 'justOne').mockResolvedValue(component.room()!);
    showClueJam(
      {
        phase: 'DECISION',
        drawTeam: null,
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
