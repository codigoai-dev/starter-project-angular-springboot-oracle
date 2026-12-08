// Shows the page the server asked for inside its layout, and swaps pages when a link is clicked, keeping the
// menu and footer. Anything it can't handle (files, other sites, a failed request) loads normally.
import { NgComponentOutlet } from '@angular/common';
import { afterNextRender, ApplicationRef, Component, computed, DestroyRef, inject, InjectionToken, Injector, signal } from '@angular/core';
import { AppShell } from '../../core/frontend/shell/app-shell';
import { ErrorPage } from '../../core/frontend/shell/error-page';
import type { NavItem } from '../../core/frontend/shell/nav-links';
import { PublicShell } from '../../core/frontend/shell/public-shell';
import { PAGE } from '../../core/frontend/page';
import { SLOTS } from '../../core/frontend/slot';
import { pages } from '../../generated/features';
import { parts } from '../../generated/slots';
import { views } from '../../generated/views';

export type State = {
  status: number;
  route: string; // the manifest path that matched, such as /docs/[slug]
  data: unknown;
  params: Record<string, string>;
  user: { name: string; role?: string } | null;
};
type Head = { title: string; description: string; canonical: string | null };

const INITIAL = new InjectionToken<State>('initial state');
export const providers = (state: State) => [{ provide: INITIAL, useValue: state }, { provide: SLOTS, useValue: parts }];

const errors: Record<number, [string, string]> = {
  401: ['Sign in required', 'You need to sign in to see this page.'],
  403: ['No access', "You don't have permission to see this page."],
  404: ['Page not found', 'The page you are looking for does not exist.'],
  500: ['Something went wrong', 'Please try again.'],
};

// Menu links for one area: pages with a `nav` number, in that order.
const navLinks = (area: string, role?: string): NavItem[] => pages
  .filter(p => p.area === area && p.nav !== undefined && (!p.role || p.role === role))
  .sort((a, b) => a.nav! - b.nav! || a.path.localeCompare(b.path));

function tag(selector: string, create: () => HTMLElement, value: string | null, attribute: string) {
  const found = document.head.querySelector(selector);
  if (value === null) return found?.remove();
  (found ?? document.head.appendChild(create())).setAttribute(attribute, value);
}

function applyHead({ title, description, canonical }: Head) {
  document.title = title;
  const meta = (name: string) => () => Object.assign(document.createElement('meta'), { name });
  tag('meta[name="description"]', meta('description'), description, 'content');
  tag('meta[name="robots"]', meta('robots'), canonical ? null : 'noindex, nofollow', 'content');
  tag('link[rel="canonical"]', () => Object.assign(document.createElement('link'), { rel: 'canonical' }), canonical, 'href');
}

@Component({
  selector: 'app-root',
  imports: [NgComponentOutlet, AppShell, ErrorPage, PublicShell],
  template: `
    @if (view().error; as error) {
      <error-page [code]="error.code" [title]="error.title" [message]="error.message" />
    } @else if (view().area === 'app') {
      <app-shell [links]="view().links" [current]="view().route">
        <ng-container *ngComponentOutlet="view().component; injector: view().injector" />
      </app-shell>
    } @else {
      <public-shell [links]="view().links" [current]="view().route">
        <ng-container *ngComponentOutlet="view().component; injector: view().injector" />
      </public-shell>
    }
  `,
})
export class App {
  private readonly parent = inject(Injector);
  private readonly state = signal(inject(INITIAL));

  protected readonly view = computed(() => {
    const { status, route, data, params, user } = this.state();
    const page = pages.find(p => p.path === route);
    const component = views[route] ?? null;
    const code = status !== 200 ? status : page && component ? 200 : 404;
    const [title, message] = errors[code] ?? errors[500];
    return {
      error: code === 200 ? null : { code, title, message },
      area: page?.area,
      route,
      links: page ? navLinks(page.area, user?.role) : [],
      component,
      // A new injector for each state, so the page is created fresh and the layout stays.
      injector: Injector.create({ providers: [{ provide: PAGE, useValue: { data, params, user } }], parent: this.parent }),
    };
  });

  constructor() {
    const app = inject(ApplicationRef);
    const destroy = inject(DestroyRef);
    afterNextRender(() => this.navigate(app, destroy));
  }

  private navigate(app: ApplicationRef, destroy: DestroyRef) {
    let latest = 0;
    let shown = location.pathname + location.search;

    const show = async (url: URL, push: boolean) => {
      const request = ++latest;
      try {
        const response = await fetch(url, { headers: { 'x-page': '1' } });
        if (!response.headers.has('x-page')) throw new Error('not a page');
        const { state, head }: { state: State; head: Head } = await response.json();
        if (request !== latest) return; // a newer click won
        const final = new URL(response.url);
        final.hash = url.hash;
        if (push) history.pushState(null, '', final);
        shown = final.pathname + final.search;
        this.state.set(state);
        app.tick();
        applyHead(head);
        const target = final.hash && document.getElementById(decodeURIComponent(final.hash.slice(1)));
        if (target) target.scrollIntoView();
        else if (push) window.scrollTo(0, 0);
        // Tell keyboard and screen-reader users that the content changed.
        const main = document.querySelector('main');
        main?.setAttribute('tabindex', '-1');
        main?.focus({ preventScroll: true });
      } catch {
        if (request === latest) location.assign(url);
      }
    };

    const onClick = (event: MouseEvent) => {
      if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
      const link = (event.target as Element).closest?.('a[href]');
      if (!(link instanceof HTMLAnchorElement) || link.target || link.hasAttribute('download')) return;
      const url = new URL(link.href);
      if (url.origin !== location.origin || url.pathname.startsWith('/api/')) return;
      if (url.hash && url.pathname + url.search === shown) return; // same page: let the browser scroll
      event.preventDefault();
      show(url, url.href !== location.href);
    };
    const onBack = () => {
      if (location.pathname + location.search !== shown) show(new URL(location.href), false);
    };

    document.addEventListener('click', onClick);
    window.addEventListener('popstate', onBack);
    destroy.onDestroy(() => {
      document.removeEventListener('click', onClick);
      window.removeEventListener('popstate', onBack);
    });
  }
}
