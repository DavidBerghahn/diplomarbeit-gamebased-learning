import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { GameRestService } from '../game-rest.service';
import { Game } from '../model/game.model';
import { FormsModule } from '@angular/forms';
import { AuthService, UserProfile } from '../auth.service';
import { AdminViewService } from '../admin-view.service';
import { DEMO_SMART10_GAMES } from '../model/demo-games';
import { gameTitleLabel, gameTypeLabel } from '../model/game-branding';
import { AppIcon } from '../app-icon';

@Component({
  selector: 'app-games',
  imports: [DatePipe, FormsModule, RouterLink, AppIcon],
  templateUrl: './games.html',
  styleUrl: './games.css',
})
export class Games implements OnInit {
  private readonly gameRestService = inject(GameRestService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly authService = inject(AuthService);
  private readonly adminViewService = inject(AdminViewService);

  games = signal<Game[]>([]);
  private readonly copyableGameIds = signal(new Set<string>());
  profile = signal<UserProfile | null>(null);
  canHost = computed(
    () =>
      this.profile()?.role === 'TEACHER' ||
      (this.profile()?.role === 'ADMIN' && this.adminViewService.view() === 'TEACHER'),
  );
  quizbattleGames = computed(() =>
    this.games().filter((game) =>
      ['Quizbattle', 'Smart10', 'Smart10 / Quizbattle'].includes(game.spiel_typ),
    ),
  );

  selectedGameType: 'Quizbattle' | 'DuellUmDieWelt' | '' = '';
  justOneGames = computed(() => this.games().filter((game) => game.spiel_typ === 'JustOne'));
  selectedGameForHosting: Game | null = null;
  copyMessage = '';

  search = '';
  readonly gameTypeLabel = gameTypeLabel;
  readonly gameTitleLabel = gameTitleLabel;

  selectedGames(): Game[] {
    const games =
      this.selectedGameType === 'Quizbattle'
        ? this.quizbattleGames()
        : this.selectedGameType === 'DuellUmDieWelt'
          ? this.justOneGames()
          : this.games();
    const query = this.search.trim().toLocaleLowerCase('de');
    return games.filter((game) =>
      [gameTitleLabel(game.name), game.beschreibung, game.fach, gameTypeLabel(game.spiel_typ)]
        .join(' ')
        .toLocaleLowerCase('de')
        .includes(query),
    );
  }

  setSelectedGameType(gameType: 'Quizbattle' | 'DuellUmDieWelt') {
    this.selectedGameType = gameType;
  }

  openHostDialog(event: Event, game: Game): void {
    event.stopPropagation();
    this.copyMessage = '';
    this.selectedGameForHosting = game;
  }

  async playSolo(): Promise<void> {
    const game = this.selectedGameForHosting;
    if (!game) return;
    if (game.spielbar === false) {
      this.copyMessage = game.startHinweis || 'Dieses Spiel ist noch nicht spielbereit.';
      return;
    }
    await this.router.navigate(['/solo', game.id]);
  }

  closeHostDialog(): void {
    this.selectedGameForHosting = null;
  }

  async hostSelectedGame(): Promise<void> {
    const game = this.selectedGameForHosting;
    if (!game) {
      return;
    }

    if (game.spielbar === false) {
      this.copyMessage = game.startHinweis || 'Dieses Spiel ist noch nicht spielbereit.';
      return;
    }
    await this.router.navigate(['/lobby', game.id]);
  }

  canCopy(game: Game): boolean {
    return this.canHost() && this.copyableGameIds().has(game.id);
  }

  ngOnInit(): void {
    const type = this.route.snapshot.queryParamMap.get('type');
    if (type === 'brain-12') this.setSelectedGameType('Quizbattle');
    if (type === 'clue-jam') this.setSelectedGameType('DuellUmDieWelt');
    void this.loadGames();
    void this.loadProfile();
  }

  async loadGames(): Promise<void> {
    try {
      const remoteGames = await this.gameRestService.getPublicGames();
      this.copyableGameIds.set(
        new Set(
          remoteGames
            .filter((game) => game.spiel_typ === 'Smart10' || game.spiel_typ === 'JustOne')
            .map((game) => game.id),
        ),
      );
      this.games.set(this.withDemoGames(remoteGames));
    } catch {
      this.copyableGameIds.set(new Set());
      this.games.set(DEMO_SMART10_GAMES);
    }
  }

  private withDemoGames(games: Game[]): Game[] {
    const existingIds = new Set(games.map((game) => game.id));
    return [...games, ...DEMO_SMART10_GAMES.filter((game) => !existingIds.has(game.id))];
  }

  async loadProfile(): Promise<void> {
    this.profile.set(await this.authService.loadProfile());
  }
}
