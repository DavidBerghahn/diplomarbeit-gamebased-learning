import { TestBed } from '@angular/core/testing';
import { ApiService } from './api.service';
import { AuthService } from './auth.service';

describe('ApiService streaming', () => {
  const auth = { authorizationHeaders: vi.fn(), invalidateSession: vi.fn() };
  beforeEach(() => {
    auth.authorizationHeaders.mockResolvedValue({ Authorization: 'Bearer test-only' });
    auth.invalidateSession.mockReset();
    TestBed.configureTestingModule({
      providers: [ApiService, { provide: AuthService, useValue: auth }],
    });
  });
  afterEach(() => vi.unstubAllGlobals());

  it('authenticates and delivers split SSE frames and UTF-8 before the stream ends', async () => {
    let controller!: ReadableStreamDefaultController<Uint8Array>;
    const body = new ReadableStream<Uint8Array>({
      start(c) {
        controller = c;
      },
    });
    const fetch = vi
      .fn()
      .mockResolvedValue(new Response(body, { headers: { 'Content-Type': 'text/event-stream' } }));
    vi.stubGlobal('fetch', fetch);
    const events: unknown[] = [];
    const abort = new AbortController();
    const streaming = TestBed.inject(ApiService).stream(
      '/stream',
      { pdf: 'test' },
      (event) => events.push(event),
      abort.signal,
    );
    const bytes = new TextEncoder().encode(
      ': heartbeat\r\n\r\ndata: {"message":"Prüfung"}\r\n\r\ndata: {"cards":5}\n\n',
    );
    for (const byte of bytes) controller.enqueue(new Uint8Array([byte]));
    await vi.waitFor(() => expect(events).toEqual([{ message: 'Prüfung' }, { cards: 5 }]));
    expect(fetch).toHaveBeenCalledWith(
      '/stream',
      expect.objectContaining({
        signal: abort.signal,
        headers: expect.objectContaining({
          Authorization: 'Bearer test-only',
          Accept: 'text/event-stream',
        }),
      }),
    );
    controller.close();
    await streaming;
  });

  it('invalidates an expired login and surfaces HTTP errors', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(new Response('{"message":"Anmelden"}', { status: 401 })),
    );
    await expect(
      TestBed.inject(ApiService).stream('/stream', {}, vi.fn(), new AbortController().signal),
    ).rejects.toThrow('Anmelden');
    expect(auth.invalidateSession).toHaveBeenCalledOnce();
  });

  it('rejects truncated or malformed events and releases the reader', async () => {
    for (const data of ['data: {"cards":5}', 'data: invalid\n\n']) {
      vi.stubGlobal(
        'fetch',
        vi
          .fn()
          .mockResolvedValue(
            new Response(data, { headers: { 'Content-Type': 'text/event-stream' } }),
          ),
      );
      await expect(
        TestBed.inject(ApiService).stream('/stream', {}, vi.fn(), new AbortController().signal),
      ).rejects.toThrow();
    }
  });
});
