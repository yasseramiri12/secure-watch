import { Component, input } from '@angular/core';

/** SecureWatch shield mark (inline SVG: no external asset, CSP-safe). */
@Component({
  selector: 'sw-logo',
  template: `
    <svg [attr.width]="size()" [attr.height]="size()" viewBox="0 0 32 32" fill="none" aria-hidden="true">
      <defs>
        <linearGradient id="swg" x1="4" y1="2" x2="28" y2="30" gradientUnits="userSpaceOnUse">
          <stop stop-color="#22d3ee" /><stop offset="1" stop-color="#6366f1" />
        </linearGradient>
      </defs>
      <path d="M16 2.5 4.5 7v8.2c0 7.1 4.9 12.6 11.5 14.3 6.6-1.7 11.5-7.2 11.5-14.3V7L16 2.5Z" fill="url(#swg)" opacity=".18" />
      <path d="M16 2.5 4.5 7v8.2c0 7.1 4.9 12.6 11.5 14.3 6.6-1.7 11.5-7.2 11.5-14.3V7L16 2.5Z" stroke="url(#swg)" stroke-width="1.8" stroke-linejoin="round" />
      <circle cx="16" cy="15.5" r="4.6" stroke="url(#swg)" stroke-width="1.8" />
      <circle cx="16" cy="15.5" r="1.6" fill="#22d3ee" />
      <path d="M16 8.2v2.6M16 20.2v2.6M8.7 15.5h2.6M20.7 15.5h2.6" stroke="url(#swg)" stroke-width="1.6" stroke-linecap="round" />
    </svg>
  `,
  styles: `:host { display: inline-flex; }`,
})
export class LogoComponent {
  readonly size = input(28);
}
