import { Component, inject, input } from '@angular/core';
import { DomSanitizer } from '@angular/platform-browser';

export type NavItem = { path: string; label: string; icon?: string };

// Menu links. Icons are SVG files from each feature's folder, checked and read at build time.
@Component({
  selector: 'nav-links',
  template: `
    @for (link of links(); track link.path) {
      <a [attr.href]="link.path" [attr.aria-current]="link.path === current() ? 'page' : null">
        @if (link.icon) { <span class="nav-icon" aria-hidden="true" [innerHTML]="svg(link.icon)"></span> }
        {{ link.label }}
      </a>
    }
  `,
})
export class NavLinks {
  readonly links = input.required<NavItem[]>();
  readonly current = input<string>();
  private readonly sanitizer = inject(DomSanitizer);
  protected svg = (icon: string) => this.sanitizer.bypassSecurityTrustHtml(icon);
}
