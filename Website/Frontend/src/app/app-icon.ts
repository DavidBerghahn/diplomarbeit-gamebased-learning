import { Component, input } from '@angular/core';

const paths = {
  home: 'm3 10 9-7 9 7M5 9v11h5v-6h4v6h5V9',
  games:
    'M8 7h8a4 4 0 0 1 4 3l1 5a2 2 0 0 1-3 2l-3-2H9l-3 2a2 2 0 0 1-3-2l1-5a4 4 0 0 1 4-3Zm0 2v4m-2-2h4m5 1h.01m3-2h.01',
  teams:
    'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2m20 0v-2a4 4 0 0 0-3-4M13 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0Zm4-4a4 4 0 0 1 0 8',
  statistics: 'M4 20h16M6 16v-4m6 4V8m6 8V4',
  cards:
    'M9 3h8a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2ZM4 8v12a2 2 0 0 0 2 2h8m-3-14h4m-4 4h4',
  clue: 'M14 4H5a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2h1v3l4-3h4a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2Zm4 5h1a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-1v3l-4-3h-2',
  code: 'M9 3 6 21M18 3l-3 18M4 9h17M3 15h17',
  arrow: 'M4 12h15m-6-6 6 6-6 6',
  plus: 'M12 5v14M5 12h14',
  search: 'm21 21-4.5-4.5M18 11a7 7 0 1 1-14 0 7 7 0 0 1 14 0Z',
  medal: 'M8 3h8l2 5-6 4-6-4 2-5Zm0 10a5 5 0 1 0 8 0m-4 0v5',
  upload: 'M12 16V4m-5 5 5-5 5 5M4 16v4h16v-4',
  refresh: 'M20 5v5h-5m5 0a8 8 0 1 0 0 6',
} as const;

@Component({
  selector: 'app-icon',
  template: `
    <svg
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      stroke-width="1.8"
      stroke-linecap="round"
      stroke-linejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      <path [attr.d]="paths[name()]" />
    </svg>
  `,
  styles: [
    `
      :host {
        display: inline-flex;
        flex: none;
        width: 1.15em;
        height: 1.15em;
        vertical-align: middle;
      }
      svg {
        width: 100%;
        height: 100%;
      }
    `,
  ],
})
export class AppIcon {
  readonly name = input.required<keyof typeof paths>();
  protected readonly paths = paths;
}
