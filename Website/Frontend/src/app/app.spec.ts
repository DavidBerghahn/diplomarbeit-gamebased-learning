import { TestBed } from '@angular/core/testing';
import { App } from './app';
import { Component } from '@angular/core';
import { Router, provideRouter } from '@angular/router';
import { AdminViewService } from './admin-view.service';
import { AuthService, UserProfile } from './auth.service';
import { ApiService } from './api.service';
import { MultiplayerRoomState, MultiplayerWebSocketService } from './multiplayer-websocket.service';

@Component({ template: '' })
class Page {}

describe('App', () => {
  const loadProfile = vi.fn<() => Promise<UserProfile | null>>();

  beforeEach(async () => {
    loadProfile.mockReset().mockResolvedValue(null);
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([
          { path: 'home', component: Page },
          { path: 'lobby', component: Page },
        ]),
        { provide: AuthService, useValue: { loadProfile } },
        { provide: ApiService, useValue: { request: vi.fn().mockResolvedValue([]) } },
      ],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should provide the application router outlet', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('router-outlet')).not.toBeNull();
  });

  it('shows and removes the server countdown on the page', () => {
    const fixture = TestBed.createComponent(App);
    const service = TestBed.inject(MultiplayerWebSocketService);
    service.waitingSeconds.set(42);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="timer"]').textContent).toContain('42 s');
    service.reconnecting.set(true);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.connection-status').textContent).toContain(
      'wiederhergestellt',
    );
    service.waitingSeconds.set(null);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.connection-status')).toBeNull();
  });

  it('uses the entire viewport for an active Brain 12 match and restores navigation afterwards', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const service = TestBed.inject(MultiplayerWebSocketService);
    await TestBed.inject(Router).navigateByUrl('/lobby');
    service.room.set({ phase: 'PLAYING', gameType: 'Smart10' } as MultiplayerRoomState);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.app-sidebar')).toBeNull();
    service.room.set({ phase: 'FINISHED', gameType: 'Smart10' } as MultiplayerRoomState);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.app-sidebar')).not.toBeNull();
  });

  it('shows the shared class statistics link on application pages', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await TestBed.inject(Router).navigateByUrl('/home');
    fixture.detectChanges();
    const navigation = fixture.nativeElement.querySelector('nav[aria-label="Hauptnavigation"]');
    expect(navigation.querySelector('a[href="/statistics"]').textContent).toContain(
      'Klassenstatistik',
    );
  });

  it.each(['STUDENT', 'TEACHER', 'ADMIN'] as const)(
    'shows the nested personal games link for the allowed %s view',
    async (role) => {
      loadProfile.mockResolvedValue({
        id: 'preview',
        externalSubject: 'preview',
        username: 'preview',
        displayName: 'Test',
        role,
        active: true,
      });
      const fixture = TestBed.createComponent(App);
      fixture.detectChanges();
      await TestBed.inject(Router).navigateByUrl('/home');
      await fixture.whenStable();
      fixture.detectChanges();
      const navigation = fixture.nativeElement.querySelector('nav[aria-label="Hauptnavigation"]');
      const games = navigation.querySelector('a[href="/games"]');
      const jobs = navigation.querySelector('a[href="/aiJobs"]');
      const myGames = navigation.querySelector('a[href="/myGames"]');
      expect(navigation.querySelector('a[href="/lobby"]')).toBeNull();
      if (role === 'STUDENT') {
        expect(myGames).toBeNull();
        expect(jobs).toBeNull();
      } else {
        expect(games.nextElementSibling).toBe(myGames);
        expect(myGames.classList.contains('subnav-link')).toBe(true);
        expect(jobs.textContent).toContain('KI-Generierung');
      }
      if (role === 'ADMIN') {
        TestBed.inject(AdminViewService).select('STUDENT');
        fixture.detectChanges();
        expect(navigation.querySelector('a[href="/myGames"]')).toBeNull();
      }
    },
  );
});
