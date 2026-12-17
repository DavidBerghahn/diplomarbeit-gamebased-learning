import { inject } from '@angular/core';
import { CanActivateFn, RedirectFunction, Router, Routes } from '@angular/router';
import { Start } from './start/start';
import { Home } from './home/home';
import { Games } from './games/games';
import { CreateGame } from './create-game/create-game';
import { MyGames } from './my-games/my-games';
import { Login } from './login/login';
import { Quizbattle } from './quizbattle/quizbattle';
import { Lobby } from './lobby/lobby';
import { Solo } from './solo/solo';
import { authenticatedGuard, teacherGuard } from './auth.guard';
import { Statistics } from './statistics/statistics';
import { HostedSessions } from './statistics/hosted';
import { MultiplayerWebSocketService } from './multiplayer-websocket.service';

const clueJamLibrary: RedirectFunction = () =>
  inject(Router).createUrlTree(['/games'], { queryParams: { type: 'clue-jam' } });

const joinedLobbyOnly: CanActivateFn = () =>
  !!inject(MultiplayerWebSocketService).room() ||
  inject(Router).createUrlTree(['/home'], { fragment: 'beitreten' });

export const routes: Routes = [
  { path: '', component: Start },
  { path: 'login', component: Login },
  { path: 'lobby/:id', component: Lobby, canActivate: [authenticatedGuard] },
  { path: 'lobby', component: Lobby, canActivate: [authenticatedGuard, joinedLobbyOnly] },
  { path: 'justOne', redirectTo: clueJamLibrary, pathMatch: 'full' },
  { path: 'kwizbattle', redirectTo: 'brain-12', pathMatch: 'full' },
  { path: 'brain-12', component: Quizbattle, canActivate: [authenticatedGuard] },
  { path: 'clue-jam', redirectTo: clueJamLibrary, pathMatch: 'full' },
  { path: 'solo/:id', component: Solo, canActivate: [authenticatedGuard] },
  { path: 'home', component: Home, canActivate: [authenticatedGuard] },
  {
    path: 'profile/milestones',
    loadComponent: () => import('./milestones/milestones').then((module) => module.Milestones),
    canActivate: [authenticatedGuard],
  },
  { path: 'statistics', component: Statistics, canActivate: [authenticatedGuard] },
  { path: 'hosted', component: HostedSessions, canActivate: [authenticatedGuard] },
  { path: 'games', component: Games, canActivate: [authenticatedGuard] },
  { path: 'myGames', component: MyGames, canActivate: [teacherGuard] },
  {
    path: 'aiJobs',
    loadComponent: () => import('./ai-jobs/ai-jobs').then((module) => module.AiJobs),
    canActivate: [teacherGuard],
  },
  { path: 'createGame', component: CreateGame, canActivate: [teacherGuard] },
  { path: '**', component: Start },
];
