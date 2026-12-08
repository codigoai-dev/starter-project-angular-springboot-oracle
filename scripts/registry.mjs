// Builds the wiring from core/manifest.json and features/*/manifest.json: pages, API routes, menu data, icons, slots
// and public files. Everything it writes is ignored by git. Runs on install, dev and build.
import { access, cp, mkdir, readFile, readdir, rm, writeFile } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import { pathToFileURL } from 'node:url';
import { activeIds, dirOf, manifests } from './project.mjs';

const header = '// Generated from core/manifest.json and features/*/manifest.json. Do not edit.\n';
const fail = message => { throw new Error(message); };
const exists = path => access(path).then(() => true, () => false);

async function put(file, text) {
  await mkdir(dirname(file), { recursive: true });
  if ((await readFile(file, 'utf8').catch(() => null)) !== text) await writeFile(file, text);
}

export async function register() {
  const found = await manifests();
  const on = activeIds(found);
  const ids = [...on].sort();
  for (const [id, m] of found) {
    if (m && m.enabled !== false && !on.has(id)) console.warn(`"${id}" is off: something it requires is disabled or missing.`);
  }

  const urls = new Map(); // url -> feature
  const claim = (url, id) => {
    const key = url.replace(/\[\w+\]/g, '[]');
    if (urls.has(key)) fail(`"${id}" and "${urls.get(key)}" both claim ${url}.`);
    urls.set(key, id);
  };
  const need = async file => ((await exists(file)) ? file : fail(`Missing ${file} (named in a manifest).`));
  const spec = file => `'../${file.replace(/\.ts$/, '')}'`;

  const pages = [];
  const slots = new Map();
  const views = { imports: '', entries: '' };
  let n = 0;
  for (const id of ids) {
    const m = found.get(id);
    for (const page of m.pages ?? []) {
      claim(page.path, id);
      if (page.path === '/' && (await exists('welcome.html'))) fail('"/" is still the welcome page. Delete welcome.html first.');
      const view = await need(join(dirOf(id), 'frontend/pages', `${page.component}.ts`));
      views.imports += `import P${n} from ${spec(view)};\n`;
      views.entries += `  ${JSON.stringify(page.path)}: P${n},\n`;
      if (page.loader) await need(join(dirOf(id), 'backend/loaders', `${page.loader}.java`));
      n++;
      const svg = page.icon && (await readFile(join(dirOf(id), page.icon), 'utf8'));
      const { component, loader, title, description, ...info } = page;
      pages.push({ ...info, icon: svg ? svg.trim() : undefined, indexable: page.indexable ?? page.area === 'public', feature: id, dynamic: Boolean(loader) || page.path.includes('[') });
    }
    for (const api of m.api ?? []) {
      claim(api.path, id);
      if (!api.path.startsWith('/api/')) fail(`"${id}": API paths start with /api/ (got ${api.path}).`);
      await need(join(dirOf(id), 'backend/api', `${api.handler}.java`));
    }
    for (const slot of m.slots ?? []) {
      if (!slots.has(slot.name)) slots.set(slot.name, []);
      // site.head parts are plain HTML (Angular templates drop scripts); the others are components.
      const extension = slot.name === 'site.head' ? 'html' : 'ts';
      const file = await need(join(dirOf(id), 'frontend/components', `${slot.component}.${extension}`));
      slots.get(slot.name).push({ id, file, order: slot.order ?? 100 });
    }
  }

  await put('generated/features.ts', `${header}
export type Page = {
  path: string; label: string; area: string; indexable: boolean; feature: string;
  nav?: number; icon?: string; role?: string; dynamic: boolean;
};

export const pages: Page[] = ${JSON.stringify(pages, null, 2)};

const enabled: string[] = ${JSON.stringify(ids)};
export const isEnabled = (id: string) => enabled.includes(id);
`);

  await put('generated/views.ts', `${header}import type { Type } from '@angular/core';
${views.imports}
export const views: Record<string, Type<unknown>> = {
${views.entries}};
`);

  const imported = [];
  const entries = [];
  let head = '';
  for (const [name, list] of [...slots].sort(([a], [b]) => a.localeCompare(b))) {
    list.sort((a, b) => a.order - b.order || a.id.localeCompare(b.id));
    if (name === 'site.head') {
      for (const item of list) head += await readFile(item.file, 'utf8');
      continue;
    }
    const names = list.map(item => {
      const local = `Slot${imported.length}`;
      imported.push(`import ${local} from ${spec(item.file)};\n`);
      return local;
    });
    entries.push(`\n  ${JSON.stringify(name)}: [${names.join(', ')}],`);
  }
  await put('generated/slots.ts', `${header}import type { Type } from '@angular/core';
${imported.join('')}
export const parts: Record<string, Type<unknown>[]> = {${entries.join('')}${entries.length ? '\n' : ''}};
`);
  await put('generated/head.html', head);

  // Every active module's styles, loaded with the page. Prefix class names with the feature's name.
  let styles = '/* Generated. Do not edit. */\n';
  for (const id of ids) {
    const dir = join(dirOf(id), 'frontend/styles');
    for (const name of (await readdir(dir).catch(() => [])).sort()) {
      if (name.endsWith('.css') && !(id === 'core' && ['base.css', 'theme.css'].includes(name))) styles += `@import '../${dir}/${name}';\n`;
    }
  }
  await put('generated/styles.css', styles);

  // A feature's own files, served from /gen/<feature>/...
  await rm('public/gen', { recursive: true, force: true });
  await mkdir('public/gen', { recursive: true });
  for (const id of ids) {
    await cp(join(dirOf(id), 'public'), join('public/gen', id), { recursive: true }).catch(e => {
      if (e.code !== 'ENOENT') throw e;
    });
  }
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) {
  await register().catch(e => { console.error(e.message); process.exit(1); });
}
