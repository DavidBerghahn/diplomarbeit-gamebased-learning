import { gameTitleLabel, gameTypeLabel } from '../model/game-branding';
import { AppIcon } from '../app-icon';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { GameRestService } from '../game-rest.service';
import { AuthService } from '../auth.service';
import { Game, GameStatus } from '../model/game.model';

@Component({
  selector: 'app-my-games',
  imports: [DatePipe, RouterLink, AppIcon],
  templateUrl: './my-games.html',
  styleUrl: './my-games.css',
  host: {
    '(document:click)': 'closeMenuOutside($event)',
    '(document:keydown.escape)': 'closeMenuOnEscape()',
  },
})
export class MyGames implements OnInit {
  readonly gameTitleLabel = gameTitleLabel;
  readonly gameTypeLabel = gameTypeLabel;
  private readonly gameRestService = inject(GameRestService);
  private readonly auth = inject(AuthService);
  readonly admin = signal(false);
  readonly showAll = signal(false);
  readonly showCreatedNotice = signal(
    (inject(Router).currentNavigation()?.extras.info as { gameCreated?: boolean } | undefined)
      ?.gameCreated === true,
  );

  readonly games = signal<Game[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly actionError = signal('');
  readonly openMenuId = signal<string | null>(null);
  readonly deleteTarget = signal<Game | null>(null);
  readonly deleteError = signal('');
  readonly busyGameId = signal<string | null>(null);
  private menuTrigger: HTMLButtonElement | null = null;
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
    void this.auth
      .loadProfile()
      .then((profile) => {
        this.admin.set(profile?.active === true && profile.role === 'ADMIN');
      })
      .catch(() => this.admin.set(false));
  }

  async selectScope(showAll: boolean): Promise<void> {
    if (!this.admin() || this.loading() || this.busyGameId() || this.showAll() === showAll) return;
    this.showAll.set(showAll);
    this.openMenuId.set(null);
    this.actionError.set('');
    await this.loadGames();
  }

  async loadGames(): Promise<void> {
    this.loading.set(true);
    this.error.set('');
    try {
      const games = this.showAll()
        ? await this.gameRestService.getManageableGames()
        : await this.gameRestService.getMyGames();
      this.games.set(games);
    } catch (error) {
      this.error.set(
        error instanceof Error ? error.message : 'Die Spiele konnten nicht geladen werden.',
      );
    } finally {
      this.loading.set(false);
    }
  }

  toggleMenu(game: Game, event: MouseEvent): void {
    this.menuTrigger = event.currentTarget as HTMLButtonElement;
    this.openMenuId.update(id => id === game.id ? null : game.id);
  }

  closeMenuOutside(event: MouseEvent): void {
    if (!(event.target instanceof Element) || !event.target.closest('.card-actions')) {
      this.openMenuId.set(null);
    }
  }

  closeMenuOnEscape(): void {
    if (this.openMenuId()) {
      this.openMenuId.set(null);
      this.menuTrigger?.focus();
    }
  }

  requestDelete(game: Game, dialog: HTMLDialogElement): void {
    this.openMenuId.set(null);
    this.deleteTarget.set(game);
    this.deleteError.set('');
    dialog.showModal();
  }

  cancelDelete(dialog: HTMLDialogElement): void {
    if (!this.busyGameId()) dialog.close();
  }

  async confirmDelete(dialog: HTMLDialogElement): Promise<void> {
    const game = this.deleteTarget();
    if (!game || this.busyGameId()) return;
    this.busyGameId.set(game.id);
    this.deleteError.set('');
    try {
      await this.gameRestService.deleteGame(game.id);
      this.games.update(games => games.filter(entry => entry.id !== game.id));
      dialog.close();
      this.deleteTarget.set(null);
    } catch (error) {
      this.deleteError.set(error instanceof Error ? error.message : 'Das Spiel konnte nicht gelöscht werden.');
    } finally {
      this.busyGameId.set(null);
    }
  }

  async changeStatus(game: Game, status: GameStatus): Promise<void> {
    if (this.busyGameId()) return;
    this.openMenuId.set(null);
    this.actionError.set('');
    this.busyGameId.set(game.id);
    try {
      const updated = await this.gameRestService.updateStatus(game.id, status);
      this.games.update((games) =>
        games.map((entry) => (entry.id === updated.id ? updated : entry)),
      );
    } catch (error) {
      this.actionError.set(
        error instanceof Error ? error.message : 'Der Spielstatus konnte nicht geändert werden.',
      );
    } finally {
      this.busyGameId.set(null);
    }
  }
}
