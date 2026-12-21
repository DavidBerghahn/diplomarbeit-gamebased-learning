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
  uploadId?: string;
  blockNumber?: number;
  blockCount?: number;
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

export interface AiPdfSelection {
  file: File;
  questionCount: number;
  pageScope: 'all' | 'range';
  pages: string;
}

export type AiBatchRequest = Pick<AiJobRequest, 'kind' | 'gameTitle' | 'draftId' | 'gameId'> & {
  exclude?: AiJobRequest['input']['exclude'];
};

export async function readPdfBase64(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result).split(',')[1]);
    reader.onerror = () => reject(new Error('PDF konnte nicht gelesen werden.'));
    reader.readAsDataURL(file);
  });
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
  private readonly pendingUploads = signal(0);
  readonly preparingCount = this.pendingUploads.asReadonly();
  readonly batchError = signal('');
  private readonly preparingDrafts = signal<ReadonlySet<string>>(new Set());

  isPreparingDraft(draftId: string | null): boolean {
    return !!draftId && this.preparingDrafts().has(draftId);
  }
  readonly activeCount = computed(() =>
    new Set(this.jobs().filter(isActiveJob).map(job => job.uploadId ?? job.id)).size
    + this.pendingUploads(),
  );

  readonly uploadGroups = computed(() => this.groupJobs(this.jobs()));

  groupJobs(jobs: AiJob[]): { id: string; jobs: AiJob[]; reuseJobId?: string }[] {
    const groups = new Map<string, AiJob[]>();
    for (const job of jobs) {
      const id = job.uploadId ?? job.id;
      const group = groups.get(id) ?? [];
      group.push(job);
      groups.set(id, group);
    }
    return Array.from(groups, ([id, group]) => ({
      id, jobs: group.sort((a, b) => (a.blockNumber ?? 1) - (b.blockNumber ?? 1)),
      reuseJobId: group.find(job => job.canReuseSource)?.id,
    }));
  }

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
    this.pendingUploads.set(0);
    this.preparingDrafts.set(new Set());
    this.batchError.set('');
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
          error instanceof Error ? error.message : 'Die KI-Erstellungen konnten nicht geladen werden.',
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

  async submitBatch(request: AiBatchRequest, selections: AiPdfSelection[]): Promise<AiJob[]> {
    if (this.isPreparingDraft(request.draftId)) throw new Error('Die PDFs für dieses Spiel werden bereits eingelesen.');
    if (this.activeCount() + selections.length > 5)
      throw new Error('Du kannst die KI für höchstens fünf PDFs gleichzeitig verwenden.');
    const owner = this.owner;
    const sourceIds: string[] = [];
    const sources: { sourceId: string; questionCount: number }[] = [];
    this.pendingUploads.update(count => count + selections.length);
    this.preparingDrafts.update(drafts => new Set([...drafts, request.draftId]));
    this.batchError.set('');
    let accepted = false;
    try {
      let pageCount = 0;
      for (const selection of selections) {
        if (owner !== this.owner) throw new Error('Die Anmeldung hat sich geändert.');
        const pdfBase64 = await readPdfBase64(selection.file);
        if (owner !== this.owner) throw new Error('Die Anmeldung hat sich geändert.');
        const source = await this.api.request<{ sourceId: string; pageCount: number }>(
          this.endpoint + '/sources', {
            filename: selection.file.name, pdfBase64,
            ...(selection.pageScope === 'range' ? { pages: selection.pages.trim() } : {}),
          },
        );
        sourceIds.push(source.sourceId);
        pageCount += source.pageCount;
        if (pageCount > 200) throw new Error('Die ausgewählten PDFs dürfen zusammen höchstens 200 Seiten enthalten.');
        sources.push({ sourceId: source.sourceId, questionCount: selection.questionCount });
      }
      if (owner !== this.owner) throw new Error('Die Anmeldung hat sich geändert.');
      const jobs = await this.api.request<AiJob[]>(this.endpoint + '/batch', { ...request, sources });
      accepted = true;
      if (owner === this.owner) {
        this.revision++;
        const ids = new Set(jobs.map(job => job.id));
        this.jobs.update(previous => [...jobs, ...previous.filter(job => !ids.has(job.id))]);
      }
      return jobs;
    } catch (error) {
      if (owner === this.owner)
        this.batchError.set(error instanceof Error ? error.message : 'Die KI-Erstellung aus den PDFs konnte nicht gestartet werden.');
      throw error;
    } finally {
      if (owner === this.owner) {
        this.pendingUploads.update(count => Math.max(0, count - selections.length));
        this.preparingDrafts.update(drafts => {
          const remaining = new Set(drafts);
          remaining.delete(request.draftId);
          return remaining;
        });
        if (!accepted) {
          await Promise.allSettled(sourceIds.map(id =>
            this.api.request<void>(this.endpoint + '/sources/' + encodeURIComponent(id), undefined, 'DELETE'),
          ));
        }
      }
    }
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
