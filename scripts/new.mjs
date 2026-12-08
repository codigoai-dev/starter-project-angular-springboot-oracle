// Creates a feature (or core pages: id "core") and what it contributes. Everything stays in its folder.
//   npm run new -- <feature>                              feature folder only
//   npm run new -- <feature> <page>                       public page at /<page>, in the menu
//   npm run new -- <feature> <page> --app                 app page (sidebar, noindex)
//   npm run new -- <feature> <page> --path '/docs/[slug]' choose the URL
//   npm run new -- <feature> --slot task.aside            show something in a spot another page offers
//   npm run new -- <feature> --api /api/tasks             API route
//   ... --data                                            give the page a server loader
//   ... --requires tracker,team                           features this one depends on
import { access, mkdir, writeFile } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import { dirOf, manifests } from './project.mjs';
import { register } from './registry.mjs';

const args = process.argv.slice(2);
const option = name => { const i = args.indexOf(name); return i >= 0 ? args[i + 1] : undefined; };
const app = args.includes('--app');
const urlArg = option('--path');
const slot = option('--slot');
const apiPath = option('--api');
const withData = args.includes('--data');
const requires = (option('--requires') ?? '').split(',').filter(Boolean);
const [id, page] = args.filter((a, i) => !a.startsWith('--') && !['--path', '--slot', '--api', '--requires'].includes(args[i - 1]));

const fail = message => { console.error(message); process.exit(1); };
const valid = /^[a-z][a-z0-9]*(_[a-z0-9]+)*$/;
const validPage = /^[a-z][a-z0-9]*([-_][a-z0-9]+)*$/;
if (!id || !valid.test(id) || (page && !validPage.test(page))) {
  fail('Usage: npm run new -- <feature> [page] [--app] [--path /url] [--slot name] [--api /api/x] [--data] [--requires a,b]');
}
const pascal = text => text.split(/[^a-z0-9]+/i).filter(Boolean).map(w => w[0].toUpperCase() + w.slice(1)).join('');
const exists = path => access(path).then(() => true, () => false);
const create = async (file, text) => {
  await mkdir(dirname(file), { recursive: true });
  await writeFile(file, text);
  console.log(`created ${file}`);
};

const found = await manifests();
for (const need of requires) if (need === id || !found.get(need)) fail(`--requires: no feature "${need}". Create it first.`);
const dir = dirOf(id);
const pack = `${dir.replace('/', '.')}.backend`;
const manifest = found.get(id) ?? { id, enabled: true, requires: [], pages: [] };
manifest.requires = [...new Set([...manifest.requires, ...requires])];
const everyPage = [...found.values()].flatMap(m => m?.pages ?? []);
const styles = join(dir, 'frontend', 'styles', `${id}.css`);
const files = []; // written only after every check has passed

if (page) {
  const url = urlArg ?? `/${page}`;
  if (!url.startsWith('/')) fail('--path must start with /');
  if (everyPage.some(p => p.path === url)) fail(`${url} is already served by a feature.`);
  const component = `${pascal(page)}Page`;
  const file = join(dir, 'frontend', 'pages', `${component}.ts`);
  if (await exists(file)) fail(`${file} already exists.`);

  const label = page.split(/[-_]/).join(' ').replace(/^./, c => c.toUpperCase());
  const params = [...url.matchAll(/\[(\w+)\]/g)].map(m => m[1]);
  files.push([file, `import { Component } from '@angular/core';\n\n@Component({ template: '<h1>${label}</h1>' })\nexport default class ${component} {}\n`]);
  const loader = withData || params.length ? `${pascal(page)}Loader` : undefined;
  if (loader) {
    const source = join(dir, 'backend', 'loaders', `${loader}.java`);
    if (await exists(source)) fail(`${source} already exists.`);
    files.push([source, `package ${pack}.loaders;\n\nimport core.backend.Context;\nimport core.backend.Loader;\nimport java.util.Map;\n\npublic class ${loader} implements Loader {\n    @Override\n    public Object load(Context context) {\n        // Runs on the server. What it returns reaches the page as data, and the browser.\n        // "_meta": Map.of("title", ..., "description", ...) sets this page's title and description.\n        return Map.of();\n    }\n}\n`]);
  }

  const entry = { path: url, label, area: app ? 'app' : 'public', component, title: label, ...(app ? {} : { description: 'TODO: one sentence.' }), ...(loader ? { loader } : {}) };
  if (!params.length) {
    entry.nav = Math.max(0, ...everyPage.filter(p => p.nav !== undefined && p.nav < 90).map(p => p.nav)) + 10;
  }
  manifest.pages.push(entry);
}

if (slot) {
  const component = pascal(`${id}-${slot}`);
  const head = slot === 'site.head';
  const file = join(dir, 'frontend', 'components', `${component}.${head ? 'html' : 'ts'}`);
  if (await exists(file)) fail(`${file} already exists.`);
  files.push([file, head
    ? `<!-- ${id}: tags and scripts added to every page's <head>. -->\n`
    : `import { Component } from '@angular/core';\n\n// Declare an input() for each value the "${slot}" spot passes in.\n@Component({ template: '<section class="${id}-part">${id}</section>' })\nexport default class ${component} {}\n`]);
  manifest.slots = [...(manifest.slots ?? []), { name: slot, component, order: 100 }];
}

if (apiPath) {
  if (!apiPath.startsWith('/api/')) fail('--api must start with /api/');
  const handler = `${pascal(apiPath.split('/').filter(p => p && !p.startsWith('[')).pop())}Api`;
  const file = join(dir, 'backend', 'api', `${handler}.java`);
  if (await exists(file)) fail(`${file} already exists.`);
  files.push([file, `package ${pack}.api;\n\nimport java.util.Map;\nimport org.springframework.web.bind.annotation.GetMapping;\nimport org.springframework.web.bind.annotation.RestController;\n\n// Served at the path in manifest.json; add sub-paths in the annotations, such as @GetMapping("{id}").\n@RestController\npublic class ${handler} {\n    @GetMapping\n    public Map<String, Object> get() {\n        return Map.of("ok", true);\n    }\n}\n`]);
  manifest.api = [...(manifest.api ?? []), { path: apiPath, handler }];
}

if ((page || slot) && !(await exists(styles))) {
  files.unshift([styles, `/* Styles for the ${id} feature. Prefix class names with "${id}-". */\n`]);
}
await create(join(dir, 'manifest.json'), JSON.stringify(manifest, null, 2) + '\n');
for (const [file, text] of files) await create(file, text);
await register();
