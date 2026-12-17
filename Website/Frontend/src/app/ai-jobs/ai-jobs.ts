import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AiJob, AiJobsService, isActiveJob } from '../ai-jobs.service';

@Component({
  selector: 'app-ai-jobs',
  imports: [RouterLink],
  templateUrl: './ai-jobs.html',
  styleUrl: './ai-jobs.css',
})
export class AiJobs {
  readonly queue = inject(AiJobsService);
  readonly busy = signal<string | null>(null);
  readonly actionError = signal('');
  readonly isActiveJob = isActiveJob;

  status(job: AiJob): string {
    switch (job.status) {
      case 'QUEUED':
        return job.queuePosition ? 'Wartet · Platz ' + job.queuePosition : 'Wartet';
      case 'RUNNING':
        return 'Wird erstellt';
      case 'COMPLETED':
        return 'Vorschlag fertig';
      case 'FAILED':
        return 'Fehlgeschlagen';
      case 'CANCELLED':
        return 'Abgebrochen';
    }
  }

  async remove(job: AiJob): Promise<void> {
    if (this.busy()) return;
    this.busy.set(job.id);
    this.actionError.set('');
    try {
      await this.queue.remove(job.id);
    } catch (error) {
      this.actionError.set(
        error instanceof Error ? error.message : 'Der Auftrag konnte nicht geändert werden.',
      );
    } finally {
      this.busy.set(null);
    }
  }
}
