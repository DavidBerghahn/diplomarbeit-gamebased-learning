import { computed, DestroyRef, inject, Injectable, signal } from '@angular/core';
import { ApiService } from './api.service';
import type { AiClueProposal, AiProgress, AiProposal, JobDraft } from './create-game/create-game';

export type AiJobKind = 'BRAIN_12' | 'CLUE_JAM';
export type AiJobStatus = 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

export interface AiJob {
  id: string;
  kind: AiJobKind;
  gameTitle: string;
  draftId: string;
  gameId?: string;
  applied?: boolean;
  filename: string;
  pages?: string;
  status: AiJobStatus;
  queuePosition?: number;
  canReuseSource?: boolean;
  progress?: AiProgress;
  result?: AiProposal | AiClueProposal;
  message?: string;
}

export interface AiJobRequest {
  kind: AiJobKind;
  gameTitle: string;
  draftId: string;
  gameId?: string;
  sourceJobId?: string;
  input: {
    filename?: string;
    pdfBase64?: string;
    pages?: string;
    sourceId?: string;
    exclude?: { questions: string[]; statements: string[] };
  };
}

export function isActiveJob(job: AiJob): boolean {
  return job.status === 'QUEUED' || job.status === 'RUNNING';
}

@Injectable({ providedIn: 'root' })
export class AiJobsService {
  private readonly api = inject(ApiService);
  private readonly endpoint = '/api/ai/smart10/jobs';
  private readonly drafts = new Map<string, JobDraft>();
  private owner: string | null = null;
  private revision = 0;
  private polling?: ReturnType<typeof setInterval>;
  private refreshing = false;
  readonly jobs = signal<AiJob[]>([]);
  readonly loaded = signal(false);
  readonly error = signal('');
  readonly activeCount = computed(() => this.jobs().filter(isActiveJob).length);

  constructor() {
    inject(DestroyRef).onDestroy(() => clearInterval(this.polling));
  }

  connect(ownerId: string | null): void {
    if (ownerId === this.owner) return;
    this.owner = ownerId;
    this.revision++;
    this.refreshing = false;
    clearInterval(this.polling);
    this.jobs.set([]);
    this.loaded.set(false);
    this.error.set('');
    this.drafts.clear();
    if (ownerId) {
      void this.refresh();
      this.polling = setInterval(() => void this.refresh(), 3_000);
    }
  }

  async refresh(): Promise<void> {
    if (this.refreshing) return;
    const owner = this.owner;
    const revision = this.revision;
    this.refreshing = true;
    try {
      const jobs = await this.api.request<AiJob[]>(this.endpoint);
      if (owner === this.owner && revision === this.revision) {
        this.jobs.set(jobs.filter((job) => job.status !== 'CANCELLED'));
        this.error.set('');
      }
    } catch (error) {
      if (owner === this.owner && revision === this.revision) {
        this.error.set(
          error instanceof Error ? error.message : 'KI-Aufträge konnten nicht geladen werden.',
        );
      }
    } finally {
      if (owner === this.owner) {
        this.refreshing = false;
        this.loaded.set(true);
      }
    }
  }

  async submit(request: AiJobRequest): Promise<AiJob> {
    const owner = this.owner;
    const job = await this.api.request<AiJob>(this.endpoint, request);
    if (owner === this.owner) {
      this.revision++;
      this.jobs.update((jobs) => [job, ...jobs.filter((other) => other.id !== job.id)]);
    }
    return job;
  }

  detail(id: string): Promise<AiJob> {
    return this.api.request<AiJob>(this.endpoint + '/' + encodeURIComponent(id));
  }

  rememberJob(job: AiJob): void {
    if (job.status === 'CANCELLED') {
      this.jobs.update((jobs) => jobs.filter((entry) => entry.id !== job.id));
      return;
    }
    const listing = { ...job, result: undefined };
    this.jobs.update((jobs) =>
      jobs.some((entry) => entry.id === job.id)
        ? jobs.map((entry) => (entry.id === job.id ? listing : entry))
        : [...jobs, listing],
    );
  }

  isImported(job: AiJob): boolean {
    return job.applied === true || (this.drafts.get(job.draftId)?.importedJobs.has(job.id) ?? false);
  }

  async remove(id: string): Promise<void> {
    const owner = this.owner;
    await this.api.request<void>(this.endpoint + '/' + encodeURIComponent(id), undefined, 'DELETE');
    if (owner === this.owner) {
      this.revision++;
      this.jobs.update((jobs) => jobs.filter((job) => job.id !== id));
      void this.refresh();
    }
  }

  rememberDraft(id: string, draft: JobDraft): void {
    this.drafts.delete(id);
    this.drafts.set(id, draft);
    if (this.drafts.size > 64) {
      const oldest = this.drafts.keys().next().value;
      if (oldest) this.drafts.delete(oldest);
    }
  }

  getDraft(id: string): JobDraft | undefined {
    return this.drafts.get(id);
  }
}
