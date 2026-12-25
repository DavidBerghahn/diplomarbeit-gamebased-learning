import { Component, computed, effect, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AppIcon } from './app-icon';
import { AdminViewService } from './admin-view.service';
import { AuthService, UserProfile } from './auth.service';
import { AiJobsService } from './ai-jobs.service';
import { MultiplayerWebSocketService } from './multiplayer-websocket.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, AppIcon],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  private readonly router = inject(Router, { optional: true });
  private readonly auth = inject(AuthService);
  protected readonly aiJobs = inject(AiJobsService);
  protected readonly multiplayer = inject(MultiplayerWebSocketService);
  private readonly adminView = inject(AdminViewService);
  private readonly profile = signal<UserProfile | null>(null);

  protected readonly hasSidebar = computed(() => {
    const path =
      this.router?.lastSuccessfulNavigation()?.finalUrl?.root.children['primary']?.segments[0]
        ?.path;
    return (
      !!path &&
      /^(home|games|lobby|solo|brain-12|statistics|hosted|myGames|createGame|aiJobs|profile)$/.test(
        path,
      )
    );
  });
  protected readonly showSidebar = computed(() => {
    const path =
      this.router?.lastSuccessfulNavigation()?.finalUrl?.root.children['primary']?.segments[0]
        ?.path;
    const room = this.multiplayer.room();
    const brainMatch = path === 'lobby' && room?.phase === 'PLAYING' && room.gameType === 'Smart10';
    return this.hasSidebar() && !brainMatch;
  });
  protected readonly canManageGames = computed(() => {
    const profile = this.profile();
    return (
      !!profile?.active &&
      (profile.role === 'TEACHER' ||
        (profile.role === 'ADMIN' && this.adminView.view() === 'TEACHER'))
    );
  });

  constructor() {
    effect(() => this.aiJobs.connect(this.canManageGames() ? this.profile()!.id : null));
    effect((onCleanup) => {
      if (!this.hasSidebar()) {
        this.profile.set(null);
        return;
      }
      let current = true;
      onCleanup(() => {
        current = false;
      });
      void this.auth.loadProfile().then(
        (profile) => {
          if (current) this.profile.set(profile);
        },
        () => {
          if (current) this.profile.set(null);
        },
      );
    });
  }
}
