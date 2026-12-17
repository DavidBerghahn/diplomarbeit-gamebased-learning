import { Injectable, inject } from '@angular/core';
import { AuthService } from './auth.service';
import { apiErrorMessage } from './api-error';

export class ApiHttpError extends Error {
  constructor(
    message: string,
    readonly status: number,
  ) {
    super(message);
  }
}

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly auth = inject(AuthService);
  async request<T>(
    path: string,
    body?: unknown,
    method = body === undefined ? 'GET' : 'POST',
  ): Promise<T> {
    const response = await this.send(path, body, method);
    return response.status === 204 ? (undefined as T) : response.json();
  }

  async stream<T>(
    path: string,
    body: unknown,
    onEvent: (event: T) => void,
    signal: AbortSignal,
  ): Promise<void> {
    const response = await this.send(path, body, 'POST', signal, 'text/event-stream');
    if (!response.headers.get('Content-Type')?.includes('text/event-stream') || !response.body)
      throw new Error(
        'Der Server hat keinen Fortschrittsstrom geliefert. Bitte die Seite neu laden.',
      );
    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';
    const dispatch = (frame: string): void => {
      const data = frame
        .split(/\r?\n/)
        .filter((line) => line.startsWith('data:'))
        .map((line) => line.slice(5).replace(/^ /, ''))
        .join('\n');
      if (data) onEvent(JSON.parse(data) as T);
    };
    try {
      while (true) {
        const { value, done } = await reader.read();
        buffer += decoder.decode(value, { stream: !done });
        if (buffer.length > 1_000_000) throw new Error('Die KI-Antwort ist zu groß.');
        let boundary: RegExpMatchArray | null;
        while ((boundary = buffer.match(/\r?\n\r?\n/))) {
          dispatch(buffer.slice(0, boundary.index));
          buffer = buffer.slice(boundary.index! + boundary[0].length);
        }
        if (done) {
          if (buffer.trim())
            throw new Error('Die KI-Verbindung wurde vorzeitig beendet. Bitte erneut versuchen.');
          break;
        }
      }
    } finally {
      await reader.cancel().catch(() => undefined);
      reader.releaseLock();
    }
  }

  private async send(
    path: string,
    body: unknown,
    method: string,
    signal?: AbortSignal,
    accept?: string,
  ): Promise<Response> {
    const response = await fetch(path, {
      method,
      signal,
      headers: {
        'Content-Type': 'application/json',
        ...(accept ? { Accept: accept } : {}),
        ...(await this.auth.authorizationHeaders()),
      },
      ...(body === undefined ? {} : { body: JSON.stringify(body) }),
    });
    if (response.status === 401) this.auth.invalidateSession();
    if (!response.ok)
      throw new ApiHttpError(
        apiErrorMessage(await response.text(), `Anfrage fehlgeschlagen (HTTP ${response.status}).`),
        response.status,
      );
    return response;
  }
}
