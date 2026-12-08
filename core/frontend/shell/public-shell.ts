import { Component, input } from '@angular/core';
import { site } from '../../site';
import { Slot } from '../slot';
import { NavLinks, type NavItem } from './nav-links';

// Nav + footer for public pages.
@Component({
  selector: 'public-shell',
  imports: [NavLinks, Slot],
  template: `
    <a class="skip" [attr.href]="(current() ?? '') + '#content'" (click)="skip($event)">Skip to content</a>
    <header class="bar">
      <nav aria-label="Main">
        <a class="brand" href="/">{{ name }}</a>
        <nav-links [links]="links()" [current]="current()" />
        <app-slot name="site.header" />
      </nav>
    </header>
    <main id="content" class="page"><ng-content /></main>
    <footer class="bar foot">
      <app-slot name="site.footer" />
      <p>© {{ year }} {{ name }}</p>
    </footer>
  `,
})
export class PublicShell {
  readonly links = input.required<NavItem[]>();
  readonly current = input<string>();
  protected readonly name = site.name;
  protected readonly year = new Date().getFullYear();

  // Move to the content without touching the address, which may have [params] or a query.
  protected skip(event: Event) {
    event.preventDefault();
    const main = document.getElementById('content')!;
    main.setAttribute('tabindex', '-1');
    main.focus();
  }
}
