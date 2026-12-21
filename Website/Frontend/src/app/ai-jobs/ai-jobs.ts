import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AiJob, AiJobsService, isActiveJob } from '../ai-jobs.service';
import { AiJobProgress } from './ai-job-progress';

@Component({
  selector: 'app-ai-jobs',
  imports: [RouterLink, AiJobProgress],
  templateUrl: './ai-jobs.html',
  styleUrl: './ai-jobs.css',
})
export class AiJobs {
  readonly queue = inject(AiJobsService);
  readonly busy = signal<string | null>(null);
  readonly actionError = signal('');
  readonly isActiveJob = isActiveJob;

  savedGameId(job: AiJob): string | undefined {
    return job.gameId ?? this.queue.getDraft(job.draftId)?.fields.editingGame?.id;
  }

  async remove(job: AiJob): Promise<void> {
    if (this.busy()) return;
    this.busy.set(job.id);
    this.actionError.set('');
    try {
      await this.queue.remove(job.id);
    } catch (error) {
      this.actionError.set(
        error instanceof Error ? error.message : 'Die KI-Erstellung konnte nicht entfernt oder abgebrochen werden.',
      );
    } finally {
      this.busy.set(null);
    }
  }
}
