import { ComponentFixture, TestBed } from '@angular/core/testing';

import { MyGames } from './my-games';
import { provideRouter } from '@angular/router';
import { GameRestService } from '../game-rest.service';
import { Game } from '../model/game.model';

describe('MyGames', () => {
  let component: MyGames;
  let fixture: ComponentFixture<MyGames>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MyGames],
      providers: [
        provideRouter([]),
        { provide: GameRestService, useValue: {
          getMyGames: vi.fn().mockResolvedValue([]),
          deleteGame: vi.fn().mockResolvedValue(undefined),
        } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(MyGames);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('keeps card actions in the menu and removes a game only after successful confirmation', async () => {
    const game: Game = {
      id: 'my-game', name: 'Datenbankquiz', spiel_typ: 'JustOne', lehrer: 'Lehrkraft',
      status: 'PUBLIC', zweige: [], fragen: [], gespielte_runden: 3,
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
