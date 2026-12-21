import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AiJob, AiJobsService } from '../ai-jobs.service';
import { ApiService } from '../api.service';
import { AiJobs } from './ai-jobs';

describe('KI-Generierung', () => {
  const request = vi.fn();
  const base = {
    gameTitle: 'Netzwerke',
    draftId: 'draft-1',
    kind: 'BRAIN_12',
    filename: 'netzwerke.pdf',
  } as const;

  beforeEach(async () => {
    request.mockReset().mockResolvedValue([]);
    await TestBed.configureTestingModule({
      imports: [AiJobs],
      providers: [provideRouter([]), { provide: ApiService, useValue: { request } }],
    }).compileComponents();
  });

  it('counts waiting and running jobs and offers review when a result is complete', async () => {
    const queue = TestBed.inject(AiJobsService);
    const jobs: AiJob[] = [
      { ...base, id: 'waiting', status: 'QUEUED', queuePosition: 2 },
      {
        ...base,
        id: 'running',
        status: 'RUNNING',
        progress: { stage: 'GENERATING', cards: 4, batch: 1, batches: 3 },
      },
      { ...base, id: 'saved', gameId: 'saved-game', status: 'COMPLETED' },
      { ...base, id: 'ready', status: 'COMPLETED' },
      { ...base, id: 'cancelled', status: 'CANCELLED', filename: 'abgebrochen.pdf' },
    ];
    request.mockResolvedValueOnce(jobs);
    await queue.refresh();

    const fixture = TestBed.createComponent(AiJobs);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    expect(page.textContent).toContain('2 von 5 PDFs in Bearbeitung');
    expect(page.textContent).not.toContain('abgebrochen.pdf');
    expect(page.textContent).toContain('Wartet auf KI · Platz 2');
    expect(page.querySelector('progress')?.getAttribute('value')).toBe('4');
    expect(page.querySelector('a[href="/createGame?aiJob=waiting"]')?.textContent).toContain(
      'Spiel weiterbearbeiten',
    );
    expect(page.textContent?.replace(/\s+/g, ' ')).toContain('Abschnitt 1 von 3 · 4 von 12');
    expect(page.querySelector('a[href="/createGame?aiJob=ready"]')?.textContent).toContain(
      'Erstellt – prüfen',
    );

    const gameLink = Array.from(page.querySelectorAll('a')).find((link) =>
      link.getAttribute('href')?.includes('aiJob=saved'),
    );
    expect(gameLink?.getAttribute('href')).toContain('editGame=saved-game');
    expect(gameLink?.textContent).toContain('Spiel bearbeiten');

    const cancel = Array.from(page.querySelectorAll('button')).find((button) =>
      button.textContent?.includes('Abbrechen'),
    );
    cancel?.click();
    await fixture.whenStable();
    expect(request).toHaveBeenCalledWith('/api/ai/smart10/jobs/waiting', undefined, 'DELETE');
  });
});
