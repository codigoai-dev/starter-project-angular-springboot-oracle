import { Component, input } from '@angular/core';
import { site } from '../../site';
import { NavLinks, type NavItem } from './nav-links';

// Full-screen shell for tools and dashboards: sidebar, no footer. Add a sign-out form or similar after </nav>.
@Component({
  selector: 'app-shell',
  imports: [NavLinks],
  template: `
    <div class="app">
      <aside class="side">
        <nav aria-label="App">
          <a class="brand" href="/">{{ name }}</a>
          <nav-links [links]="links()" [current]="current()" />
        </nav>
      </aside>
      <main class="work"><ng-content /></main>
    </div>
  `,
})
export class AppShell {
  readonly links = input.required<NavItem[]>();
  readonly current = input<string>();
  protected readonly name = site.name;
}
