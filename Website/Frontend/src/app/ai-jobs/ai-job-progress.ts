import { Component, computed, input } from '@angular/core';
import type { AiJob } from '../ai-jobs.service';

@Component({
  selector: 'app-ai-job-progress',
  template: `
    @if (job(); as entry) {
      <strong>{{ status() }}</strong>
      @if (entry.status === 'RUNNING') {
        <progress
          [max]="total()"
          [attr.value]="cards()"
          [attr.aria-label]="'Erstellung aus ' + entry.filename"
        ></progress>
        @if (cards() !== null) {
          <p>
            @if (entry.progress?.batch && entry.progress?.batches) {
              Abschnitt {{ entry.progress?.batch }} von {{ entry.progress?.batches }} ·
            }
            {{ cards() }} von {{ total() }} {{ entry.kind === 'CLUE_JAM' ? 'Begriffen' : 'Karten' }}
          </p>
        }
      }
      @if (entry.message) {
        <p>{{ entry.message }}</p>
      }
    }
  `,
  styles: `
    :host {
      display: block;
      min-width: 0;
      overflow-wrap: anywhere;
    }
    progress {
      display: block;
      accent-color: var(--app-blue);
      width: 100%;
      height: 0.9rem;
      margin-top: 0.35rem;
    }
    p {
      margin: 0.3rem 0 0;
    }
  `,
})
export class AiJobProgress {
  readonly job = input.required<AiJob>();
  readonly imported = input(false);
  readonly total = computed(() => (this.job().kind === 'CLUE_JAM' ? 6 : 12));
  readonly cards = computed(() => {
    const progress = this.job().progress;
    if (!progress || !['GENERATING', 'VALIDATING', 'COMPLETED'].includes(progress.stage))
      return null;
    return Math.max(0, Math.min(this.total(), progress.cards));
  });
  readonly status = computed(() => {
    const job = this.job();
    switch (job.status) {
      case 'QUEUED':
        return job.queuePosition ? 'Wartet auf KI · Platz ' + job.queuePosition : 'Wartet auf KI';
      case 'RUNNING':
        return 'Wird erstellt';
      case 'COMPLETED':
        return this.imported() ? 'Zum Spiel hinzugefügt' : 'Bereit zur Prüfung';
      case 'FAILED':
        return 'Erstellung fehlgeschlagen';
      case 'CANCELLED':
        return 'Abgebrochen';
    }
  });
}
