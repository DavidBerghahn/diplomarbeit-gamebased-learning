import { TestBed } from '@angular/core/testing';
import { ApiService } from './api.service';
import { MultiplayerWebSocketService } from './multiplayer-websocket.service';
import { DEMO_SMART10_GAMES } from './model/demo-games';

class FakeSocket {
  static OPEN = 1;
  static last: FakeSocket;
  static ignoreType: string | null = null;
  static revision = 1;
  static rejectedLeaves = 0;
  readyState = 1;
  messages: Record<string, unknown>[] = [];
  onopen?: () => void;
  onmessage?: (event: MessageEvent<string>) => void;
  onerror?: () => void;
  onclose?: () => void;
  constructor(readonly url: string) {
    FakeSocket.last = this;
    queueMicrotask(() => this.onopen?.());
  }
  send(text: string): void {
    const request = JSON.parse(text);
    this.messages.push(request);
    if (request.type === FakeSocket.ignoreType) return;
    if (request.type === 'mp_leave' && FakeSocket.rejectedLeaves > 0) {
      FakeSocket.rejectedLeaves--;
      queueMicrotask(() =>
        this.onmessage?.({
          data: JSON.stringify({
            requestId: request.requestId,
            type: 'error',
            message:
              'WebSocket-Nachricht konnte nicht verarbeitet werden: Keine getrennte Raumteilnahme für dieses Konto verfügbar.',
          }),
        } as MessageEvent<string>),
      );
      return;
    }
    queueMicrotask(() =>
      this.onmessage?.({
        data: JSON.stringify(
          request.type === 'bind_ticket'
            ? { requestId: request.requestId, type: 'ticket_bound', data: { displayName: 'Test' } }
            : {
                requestId: request.requestId,
                type: 'room_state',
                data: {
                  code: '1234',
                  selfId: 'me',
                  players: [],
                  teams: [],
                  roomRevision: FakeSocket.revision,
                },
              },
        ),
      } as MessageEvent<string>),
    );
  }
  close(): void {
    this.readyState = 3;
    this.onclose?.();
  }
}
describe('Authenticated multiplayer transport', () => {
  afterEach(() => {
    TestBed.resetTestingModule();
    vi.useRealTimers();
    vi.unstubAllGlobals();
    FakeSocket.ignoreType = null;
    FakeSocket.revision = 1;
    FakeSocket.rejectedLeaves = 0;
  });

  function setup() {
    vi.stubGlobal('WebSocket', FakeSocket);
    const api = { request: vi.fn().mockResolvedValue({ ticket: 'opaque-test-ticket' }) };
    TestBed.configureTestingModule({ providers: [{ provide: ApiService, useValue: api }] });
    return { api, service: TestBed.inject(MultiplayerWebSocketService) };
  }

  it('counts down from 60 seconds and only times out after one minute', async () => {
    vi.useFakeTimers();
    const { service } = setup();
    FakeSocket.ignoreType = 'mp_join';
    const result = service.joinRoom('1234', 'Test').catch((error: Error) => error.message);
    expect(service.waitingSeconds()).toBe(60);
    await vi.advanceTimersByTimeAsync(15_000);
    expect(service.waitingSeconds()).toBe(45);
    await vi.advanceTimersByTimeAsync(44_000);
    expect(service.waitingSeconds()).toBe(1);
    await vi.advanceTimersByTimeAsync(1_000);
    expect(await result).toContain('innerhalb einer Minute');
    expect(service.waitingSeconds()).toBeNull();
  });

  it('retains the room on disconnect and resumes with a new ticket without replaying actions', async () => {
    const { service, api } = setup();
    await service.joinRoom('1234', 'Test');
    const previous = FakeSocket.last;
    FakeSocket.ignoreType = 'mp_answer';
    const interrupted = service.answer('1234', true).catch((error: Error) => error.message);
    await Promise.resolve();
    const originalRoom = service.room();
    previous.close();
    expect(service.reconnecting()).toBe(true);
    expect(service.room()).toEqual(originalRoom);
    expect(service.waitingSeconds()).toBe(60);
    expect(await interrupted).toContain('unterbrochen');
    FakeSocket.revision = 3;
    await vi.waitFor(() => expect(service.reconnecting()).toBe(false));
    expect(api.request).toHaveBeenCalledTimes(2);
    expect(FakeSocket.last.messages.map((m) => m['type'])).toEqual(['bind_ticket', 'mp_resume']);
    expect(service.room()?.roomRevision).toBe(3);
    expect(service.waitingSeconds()).toBeNull();
    FakeSocket.last.onmessage?.({
      data: JSON.stringify({ type: 'room_state', data: { ...service.room(), roomRevision: 2 } }),
    } as MessageEvent<string>);
    expect(service.room()?.roomRevision).toBe(3);
  });

  it('does not reopen a closed room when a delayed state arrives', async () => {
    const { service } = setup();
    const room = await service.joinRoom('1234', 'Test');
    const socket = FakeSocket.last;
    socket.onmessage?.({
      data: JSON.stringify({ type: 'room_closed', code: '1234', message: 'Raum geschlossen' }),
    } as MessageEvent<string>);
    expect(service.room()).toBeNull();
    socket.onmessage?.({
      data: JSON.stringify({ type: 'room_state', data: { ...room, roomRevision: 4 } }),
    } as MessageEvent<string>);
    expect(service.room()).toBeNull();
  });

  it('gives up after one minute when reconnecting is impossible', async () => {
    vi.useFakeTimers();
    const { service, api } = setup();
    await service.joinRoom('1234', 'Test');
    api.request.mockRejectedValue(new Error('offline'));
    FakeSocket.last.close();
    await vi.advanceTimersByTimeAsync(59_000);
    expect(service.reconnecting()).toBe(true);
    expect(service.room()?.code).toBe('1234');
    expect(service.waitingSeconds()).toBe(1);
    await vi.advanceTimersByTimeAsync(1_000);
    expect(service.reconnecting()).toBe(false);
    expect(service.room()).toBeNull();
    expect(service.waitingSeconds()).toBeNull();
    expect(service.error()).toContain('innerhalb einer Minute');
  });

  it('abandons the detached membership with a fresh ticket when the user explicitly leaves', async () => {
    const { service, api } = setup();
    await service.joinRoom('1234', 'Test');
    FakeSocket.last.close();
    await service.leave();
    expect(service.room()).toBeNull();
    expect(service.reconnecting()).toBe(false);
    expect(service.waitingSeconds()).toBeNull();
    await Promise.resolve();
    expect(api.request).toHaveBeenCalledTimes(2);
    expect(FakeSocket.last.messages.map((m) => m['type'])).toEqual(['bind_ticket', 'mp_leave']);
  });
  it('retries an explicit leave when the old socket has not yet been marked disconnected', async () => {
    vi.useFakeTimers();
    const { service, api } = setup();
    await service.joinRoom('1234', 'Test');
    FakeSocket.last.close();
    FakeSocket.rejectedLeaves = 1;
    const leaving = service.leave();
    await vi.advanceTimersByTimeAsync(0);
    expect(FakeSocket.last.messages.map((m) => m['type'])).toEqual(['bind_ticket', 'mp_leave']);
    await vi.advanceTimersByTimeAsync(1_000);
    await leaving;
    expect(FakeSocket.last.messages.map((m) => m['type'])).toEqual([
      'bind_ticket',
      'mp_leave',
      'mp_leave',
    ]);
    expect(api.request).toHaveBeenCalledTimes(2);
    expect(service.room()).toBeNull();
    expect(service.waitingSeconds()).toBeNull();
  });
  it('binds an HTTP ticket before creating a stored room and never sends client solutions', async () => {
    vi.stubGlobal('WebSocket', FakeSocket);
    const api = { request: vi.fn().mockResolvedValue({ ticket: 'opaque-test-ticket' }) };
    TestBed.configureTestingModule({ providers: [{ provide: ApiService, useValue: api }] });
    const service = TestBed.inject(MultiplayerWebSocketService);
    await service.createRoom(
      { ...DEMO_SMART10_GAMES[0], id: 'stored-id' },
      'Test',
      2,
      'random',
      30,
      true,
    );
    expect(api.request).toHaveBeenCalledWith('/api/smart10/ws-ticket', {});
    expect(FakeSocket.last.messages.map((m) => m['type'])).toEqual(['bind_ticket', 'mp_create']);
    expect(FakeSocket.last.messages[1]['game']).toBeUndefined();
    expect(FakeSocket.last.messages[1]['turnSeconds']).toBe(30);
    expect(FakeSocket.last.url).not.toContain('ticket');
    expect(FakeSocket.last.url).not.toContain('Bearer');
  });
  it('does not open a socket when the ticket request fails', async () => {
    const socket = vi.fn();
    vi.stubGlobal('WebSocket', socket);
    TestBed.configureTestingModule({
      providers: [
        {
          provide: ApiService,
          useValue: { request: vi.fn().mockRejectedValue(new Error('Login erforderlich')) },
        },
      ],
    });
    await expect(
      TestBed.inject(MultiplayerWebSocketService).joinRoom('1234', 'Test'),
    ).rejects.toThrow('Login erforderlich');
    expect(socket).not.toHaveBeenCalled();
  });
});
