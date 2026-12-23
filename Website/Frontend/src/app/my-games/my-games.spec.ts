import { ComponentFixture, TestBed } from '@angular/core/testing';

import { MyGames } from './my-games';
import { provideRouter } from '@angular/router';
import { GameRestService } from '../game-rest.service';
import { Game } from '../model/game.model';
import { AuthService } from '../auth.service';

describe('MyGames', () => {
  let component: MyGames;
  let fixture: ComponentFixture<MyGames>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MyGames],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { loadProfile: vi.fn().mockResolvedValue(null) } },
        {
          provide: GameRestService,
          useValue: {
            getMyGames: vi.fn().mockResolvedValue([]),
            getManageableGames: vi.fn().mockResolvedValue([]),
            deleteGame: vi.fn().mockResolvedValue(undefined),
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(MyGames);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('defaults to the personal list and lets only an active administrator select all games', async () => {
    const auth = TestBed.inject(AuthService);
    const service = TestBed.inject(GameRestService);
    expect(fixture.nativeElement.querySelector('.game-scope')).toBeNull();
    await component.selectScope(true);
    expect(service.getManageableGames).not.toHaveBeenCalled();

    const own: Game = {
      id: 'own',
      name: 'Eigenes Spiel',
      lehrer: 'Admin A',
      besitzerId: 'admin-a',
      spiel_typ: 'Smart10',
      status: 'PRIVATE',
      zweige: [],
      fragen: [],
      gespielte_runden: 0,
    };
    const other: Game = { ...own, id: 'other', name: 'Fremdes Spiel', lehrer: 'Admin B', besitzerId: 'admin-b' };
    vi.mocked(auth.loadProfile).mockResolvedValue({
      id: 'admin-a',
      externalSubject: 'admin-a',
      username: 'admin-a',
      displayName: 'Admin A',
      role: 'ADMIN',
      active: true,
    });
    vi.mocked(service.getMyGames).mockResolvedValue([own]);
    vi.mocked(service.getManageableGames).mockResolvedValue([own, other]);
    fixture.destroy();
    fixture = TestBed.createComponent(MyGames);
    component = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(component.games()).toEqual([own]);
    expect(component.showAll()).toBe(false);
    expect(service.getManageableGames).not.toHaveBeenCalled();
    const buttons = fixture.nativeElement.querySelectorAll(
      '.game-scope button',
    ) as NodeListOf<HTMLButtonElement>;
    expect(buttons.length).toBe(2);
    buttons[1].click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(component.games()).toEqual([own, other]);
    expect(fixture.nativeElement.textContent).toContain('Admin B');
    buttons[0].click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(component.games()).toEqual([own]);
  });

  it('keeps card actions in the menu and removes a game only after successful confirmation', async () => {
    const game: Game = {
      id: 'my-game',
      name: 'Datenbankquiz',
      spiel_typ: 'JustOne',
      lehrer: 'Lehrkraft',
      status: 'PUBLIC',
      zweige: [],
      fragen: [],
      gespielte_runden: 3,
    };
    component.games.set([game]);
    fixture.detectChanges();
    const card = fixture.nativeElement.querySelector('.design-tile') as HTMLElement;
    const trigger = card.querySelector('.card-menu-trigger') as HTMLButtonElement;
    expect(card.querySelector('.card-menu')).toBeNull();
    trigger.click();
    fixture.detectChanges();
    expect(card.querySelector('.card-menu')?.textContent).toContain('Bearbeiten');
    expect(card.querySelector('.card-menu')?.textContent).toContain('Kopieren');
    expect(card.querySelector('.card-menu')?.textContent).toContain('Privat stellen');

    const dialog = fixture.nativeElement.querySelector('dialog') as HTMLDialogElement;
    const show = vi.fn();
    const close = vi.fn();
    Object.defineProperties(dialog, {
      showModal: { value: show },
      close: { value: close },
    });
    const service = TestBed.inject(GameRestService);
    (card.querySelector('.delete-action') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(show).toHaveBeenCalledOnce();
    expect(dialog.textContent).toContain('Bisherige Spielergebnisse und Punkte bleiben erhalten');
    expect(service.deleteGame).not.toHaveBeenCalled();
    component.cancelDelete(dialog);
    expect(close).toHaveBeenCalledOnce();
    expect(component.games()).toEqual([game]);

    component.requestDelete(game, dialog);
    vi.mocked(service.deleteGame).mockRejectedValueOnce(new Error('Kein Zugriff'));
    await component.confirmDelete(dialog);
    expect(component.deleteError()).toBe('Kein Zugriff');
    expect(component.games()).toEqual([game]);
    await component.confirmDelete(dialog);
    expect(service.deleteGame).toHaveBeenLastCalledWith(game.id);
    expect(component.games()).toEqual([]);
  });
});
