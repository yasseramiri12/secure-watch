import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { MatIconRegistry } from '@angular/material/icon';
import { ThemeStore } from './core/state/theme.store';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet],
  template: '<router-outlet />',
})
export class App {
  constructor() {
    // Self-hosted Material Symbols (no Google Fonts CDN: works offline / under a strict CSP).
    inject(MatIconRegistry).setDefaultFontSetClass('material-symbols-outlined');
    // Applies the remembered theme (dark SOC by default) before the first screen renders.
    inject(ThemeStore);
  }
}
