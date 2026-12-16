import { gameTitleLabel, gameTypeLabel } from '../model/game-branding';
import { AppIcon } from '../app-icon';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { GameRestService } from '../game-rest.service';
import { Game, GameStatus } from '../model/game.model';

@Component({
  selector: 'app-my-games',
  imports: [DatePipe, RouterLink, AppIcon],
  templateUrl: './my-games.html',
  styleUrl: './my-games.css',
})
export class MyGames implements OnInit {
  readonly gameTitleLabel = gameTitleLabel;
  readonly gameTypeLabel = gameTypeLabel;
  private readonly gameRestService = inject(GameRestService);
  readonly showCreatedNotice = signal(
    (inject(Router).currentNavigation()?.extras.info as { gameCreated?: boolean } | undefined)
      ?.gameCreated === true,
  );

  readonly games = signal<Game[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly sections = computed(() => {
    const games = this.games();
    return [
      {
        title: 'Entwürfe',
        status: 'DRAFT',
        label: 'Entwurf',
        games: games.filter((game) => game.status === 'DRAFT'),
      },
      {
        title: 'Private Spiele',
        status: 'PRIVATE',
        label: 'Privat',
        games: games.filter((game) => game.status === 'PRIVATE'),
      },
      {
        title: 'Veröffentlichte Spiele',
        status: 'PUBLIC',
        label: 'Öffentlich',
        games: games.filter((game) => !game.status || game.status === 'PUBLIC'),
      },
    ] as const;
  });

  ngOnInit(): void {
    void this.loadGames();
  }

  async loadGames(): Promise<void> {
    this.loading.set(true);
    this.error.set('');
    try {
      this.games.set(await this.gameRestService.getMyGames());
    } catch (error) {
      this.error.set(
        error instanceof Error ? error.message : 'Meine Spiele konnten nicht geladen werden.',
      );
    } finally {
      this.loading.set(false);
    }
  }

  async changeStatus(game: Game, status: GameStatus): Promise<void> {
    try {
      const updated = await this.gameRestService.updateStatus(game.id, status);
      this.games.update((games) =>
        games.map((entry) => (entry.id === updated.id ? updated : entry)),
      );
    } catch (error) {
      this.error.set(
        error instanceof Error ? error.message : 'Der Spielstatus konnte nicht geändert werden.',
      );
    }
  }
}
