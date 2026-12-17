import { Component, OnInit, inject, signal } from '@angular/core';
import { ApiService } from '../api.service';
import { AuthService } from '../auth.service';
import { AppIcon } from '../app-icon';
import { NameEffect, PlayerName } from '../player-name';

interface Milestone {
  title: string;
  requirement: string;
  completed: number;
  goal: number;
  unit: string;
  progressDetail?: string | null;
  effect: Exclude<NameEffect, 'NONE'>;
  effectLabel: string;
}

interface MilestoneProgress {
  milestones: Milestone[];
  nameEffect: NameEffect;
}

const endpoint = '/api/users/me/milestones';

@Component({
  selector: 'app-milestones',
  imports: [AppIcon, PlayerName],
  templateUrl: './milestones.html',
  styleUrl: './milestones.css',
})
export class Milestones implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  readonly displayName = signal('');
  readonly progress = signal<MilestoneProgress | null>(null);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly error = signal('');
  readonly notice = signal('');

  ngOnInit(): void {
    void this.load();
  }

  async load(): Promise<void> {
    this.loading.set(true);
    this.error.set('');
    try {
      const [profile, progress] = await Promise.all([
        this.auth.loadProfile(),
        this.api.request<MilestoneProgress>(endpoint),
      ]);
      this.displayName.set(profile?.displayName || profile?.username || 'Dein Name');
      this.progress.set(progress);
    } catch {
      this.error.set('Deine Meilensteine konnten nicht geladen werden.');
    } finally {
      this.loading.set(false);
    }
  }

  async setEffect(effect: NameEffect): Promise<void> {
    if (this.saving()) return;
    this.saving.set(true);
    this.error.set('');
    this.notice.set('');
    try {
      const progress = await this.api.request<MilestoneProgress>(
        endpoint + '/name-effect',
        { effect },
        'PUT',
      );
      this.progress.set(progress);
      this.notice.set(
        progress.nameEffect !== 'NONE' ? 'Namenseffekt ausgerüstet.' : 'Namenseffekt abgelegt.',
      );
    } catch (error) {
      this.error.set(
        error instanceof Error ? error.message : 'Änderung konnte nicht gespeichert werden.',
      );
    } finally {
      this.saving.set(false);
    }
  }
}
