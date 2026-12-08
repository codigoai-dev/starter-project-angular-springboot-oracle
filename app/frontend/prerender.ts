// Used at the end of `npm run build` (scripts/prerender.mjs): draws the HTML of fixed public pages (no loader,
// no [params]), so search engines get their content. The server puts it into the response.
import { bootstrapApplication, type BootstrapContext } from '@angular/platform-browser';
import { renderApplication } from '@angular/platform-server';
import { pages } from '../../generated/features';
import { App, providers } from './app';

const draw = (route: string) => (context: BootstrapContext) => bootstrapApplication(
  App, { providers: providers({ status: 200, route, data: null, params: {}, user: null }) }, context);

export default draw('/');

export async function prerender(): Promise<Record<string, string>> {
  const html: Record<string, string> = {};
  for (const page of pages) {
    if (page.area !== 'public' || page.dynamic) continue;
    const document = await renderApplication(draw(page.path), { document: '<html><body><app-root></app-root></body></html>', url: page.path });
    html[page.path] = /<app-root[^>]*>([\s\S]*)<\/app-root>/.exec(document)![1];
  }
  return html;
}
