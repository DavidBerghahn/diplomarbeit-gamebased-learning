import { Component, input } from '@angular/core';

export type NameEffect = 'NONE' | 'GOLD' | 'COPPER' | 'OCEAN' | 'JADE' | 'VIOLET' | 'FLAME';

@Component({
  selector: 'app-player-name',
  template: `<span [attr.data-effect]="effect()">{{ name() }}</span>`,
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
    span {
      color: var(--shade, inherit);
    }
    @media (forced-colors: none) {
      [data-effect]:not([data-effect='NONE']) {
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
  `,
})
export class PlayerName {
  readonly name = input.required<string>();
  readonly effect = input<NameEffect>();
}
