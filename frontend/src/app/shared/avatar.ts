import { Component, computed, input } from '@angular/core';

/** Initials avatar with a stable hue derived from the name. */
@Component({
  selector: 'sw-avatar',
  template: `<span class="av" [style.--h]="hue()" [style.width.px]="size()" [style.height.px]="size()"
    [style.font-size.px]="size() * 0.4" [attr.title]="name()" aria-hidden="true">{{ initials() }}</span>`,
  styles: `
    :host { display: inline-flex; flex: none; }
    .av { display: grid; place-items: center; border-radius: 50%; font-weight: 650; letter-spacing: .02em;
      color: hsl(var(--h) 80% 78%); background: hsl(var(--h) 45% 22%); border: 1px solid hsl(var(--h) 40% 32%); }
    :host-context(.theme-light) .av { color: hsl(var(--h) 55% 30%); background: hsl(var(--h) 70% 90%); border-color: hsl(var(--h) 50% 80%); }
  `,
})
export class AvatarComponent {
  readonly name = input<string | null | undefined>('');
  readonly size = input(28);
  protected readonly initials = computed(() => initialsOf(this.name()));
  protected readonly hue = computed(() => hueOf(this.name() ?? ''));
}

export function initialsOf(name: string | null | undefined): string {
  const parts = (name ?? '').trim().split(/[\s._-]+/).filter(Boolean);
  if (!parts.length) return '?';
  return (parts.length === 1 ? parts[0].slice(0, 2) : parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}

function hueOf(s: string): number {
  let h = 0;
  for (const ch of s) h = (h * 31 + ch.charCodeAt(0)) % 360;
  return h;
}
