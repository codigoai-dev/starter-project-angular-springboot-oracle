// Second half of the build: saves each fixed public page's HTML and the site.head tags for the server.
import { cp, mkdir, rename, rm, writeFile } from 'node:fs/promises';
import { pathToFileURL } from 'node:url';

const { prerender } = await import(pathToFileURL('dist/server/main.server.mjs').href);
await mkdir('dist/pages', { recursive: true });
for (const [path, html] of Object.entries(await prerender())) {
  await writeFile(`dist/pages/${encodeURIComponent(path)}.html`, html);
}
await cp('generated/head.html', 'dist/head.html');
await rename('dist/client/index.csr.html', 'dist/client/index.html');
await rm('dist/server', { recursive: true });
