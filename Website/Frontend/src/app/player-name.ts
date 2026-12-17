import { Component, booleanAttribute, input } from '@angular/core';

export type NameEffect =
  | 'NONE'
  | 'GOLD'
  | 'COPPER'
  | 'OCEAN'
  | 'JADE'
  | 'VIOLET'
  | 'FLAME'
  | 'EMBER_GOLD'
  | 'LIGHTNING'
  | 'MIND_WAVE'
  | 'STAR_CROWN';

@Component({
  selector: 'app-player-name',
  templateUrl: './player-name.html',
  styles: `
    :host {
      font-weight: 700;
      overflow-wrap: anywhere;
    }
    [data-effect='GOLD'] {
      --shade: #714005;
      --highlight: #93600c;
    }
    [data-effect='COPPER'] {
      --shade: #783b29;
      --highlight: #a55335;
    }
    [data-effect='OCEAN'] {
      --shade: #164b78;
      --highlight: #176f96;
    }
    [data-effect='JADE'] {
      --shade: #18523b;
      --highlight: #287452;
    }
    [data-effect='VIOLET'] {
      --shade: #54317b;
      --highlight: #8050a3;
    }
    [data-effect='FLAME'] {
      --shade: #851f2b;
      --highlight: #ac3e21;
    }
    [data-effect] {
      color: var(--shade, inherit);
    }
    @media (forced-colors: none) {
      [data-effect]:not(
        [data-effect='NONE'],
        [data-effect='EMBER_GOLD'],
        [data-effect='LIGHTNING'],
        [data-effect='MIND_WAVE'],
        [data-effect='STAR_CROWN']
      ) {
        background: linear-gradient(
          110deg,
          var(--shade) 12%,
          var(--highlight) 43%,
          var(--shade) 78%
        );
        background-clip: text;
        color: transparent;
      }
    }
    [data-effect='EMBER_GOLD'] {
      display: inline-block;
      max-inline-size: 100%;
      padding: 0.1em 0.42em;
      border-radius: 0.3em;
      background: var(--name-effect-background, #092e52);
      color: #ffda70;
      box-decoration-break: clone;
    }
    @media (forced-colors: none) {
      [data-effect='EMBER_GOLD'] {
        background:
          radial-gradient(circle at 8% 23%, #ffe79c 0 0.05em, transparent 0.075em),
          radial-gradient(circle at 91% 19%, #ffe79c 0 0.045em, transparent 0.07em),
          radial-gradient(circle at 95% 70%, #ffc55e 0 0.045em, transparent 0.07em),
          radial-gradient(circle at 16% 83%, #ffa231 0 0.045em, transparent 0.07em), #092e52;
      }
      [data-effect='EMBER_GOLD'] .name-text {
        background: linear-gradient(175deg, #fff5c3 15%, #ffd258 56%, #f6a523 95%);
        background-clip: text;
        color: transparent;
        filter: drop-shadow(0 0 1px #ffdf71) drop-shadow(0 0 4px #ff9a17c2);
      }
    }
    :is([data-effect='LIGHTNING'], [data-effect='MIND_WAVE'], [data-effect='STAR_CROWN']) {
      position: relative;
      display: inline-block;
      max-inline-size: 100%;
      padding: 0.26em 0.95em;
      border-radius: 0.3em;
      background: var(--field);
      color: var(--lit);
      isolation: isolate;
    }
    [data-effect='LIGHTNING'] {
      --field: radial-gradient(ellipse, #163d69, #091e42 76%);
      --lit: #e2fbff;
      --edge: #8fe6ff;
      --glow: #46baff;
    }
    [data-effect='MIND_WAVE'] {
      --field: radial-gradient(ellipse, #321e58, #171736 77%);
      --lit: #f2ceff;
      --edge: #b68bff;
      --glow: #ba68ff;
    }
    [data-effect='STAR_CROWN'] {
      --field: radial-gradient(ellipse, #19385b, #0d1533 77%);
      --lit: #edf8ff;
      --edge: #a3a9ff;
      --glow: #81a8ff;
    }
    .name-motion {
      position: absolute;
      inset: -42% 0 auto;
      width: 100%;
      height: 184%;
      pointer-events: none;
      opacity: 0.8;
    }
    .name-motion .trails,
    .name-motion .highlight {
      fill: none;
      stroke: var(--glow);
      stroke-width: 1.45;
      stroke-linecap: round;
      stroke-linejoin: round;
      opacity: 0.72;
    }
    .name-motion .highlight {
      stroke: var(--lit);
      stroke-width: 2.3;
    }
    .name-motion .sparkles {
      fill: var(--lit);
    }
    :has(> .name-motion) > .name-text {
      position: relative;
    }
    @media (forced-colors: none) {
      :has(> .name-motion) > .name-text {
        background: linear-gradient(110deg, var(--edge) 4%, var(--lit) 58%, var(--edge) 98%);
        background-clip: text;
        color: transparent;
        filter: drop-shadow(0 0 2px var(--glow));
      }
      .name-motion .highlight,
      .name-motion .sparkles {
        filter: drop-shadow(0 0 4px var(--glow));
      }
    }
    @media (forced-colors: active) {
      .name-motion {
        display: none;
      }
    }
    @media (prefers-reduced-motion: no-preference) and (forced-colors: none) {
      [data-effect='LIGHTNING'].animate .name-motion {
        animation: flash-in 850ms ease-out both;
      }
      [data-effect='MIND_WAVE'].animate .name-motion {
        animation: wave-in 1000ms ease-out both;
      }
      [data-effect='STAR_CROWN'].animate .sparkles {
        transform-origin: center;
        animation: stars-in 1150ms ease-out both;
      }
    }
    @keyframes flash-in {
      0% {
        opacity: 0;
        transform: translateX(-8%);
      }
      37% {
        opacity: 1;
      }
      100% {
        opacity: 0.8;
        transform: translateX(0);
      }
    }
    @keyframes wave-in {
      0% {
        opacity: 0;
        transform: translateX(-12%);
      }
      100% {
        opacity: 0.8;
        transform: translateX(0);
      }
    }
    @keyframes stars-in {
      0% {
        opacity: 0;
        transform: rotate(-24deg);
      }
      100% {
        opacity: 1;
        transform: rotate(0);
      }
    }
  `,
})
export class PlayerName {
  readonly name = input.required<string>();
  readonly effect = input<NameEffect>();
  readonly animate = input(false, { transform: booleanAttribute });
}
