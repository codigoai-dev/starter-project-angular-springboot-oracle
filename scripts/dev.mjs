// npm run dev: builds the wiring, keeps it current, and rebuilds Angular on change beside Spring Boot, which
// serves it. Refresh the browser to see changes. Restart after changing Java files or a manifest.
import { spawn } from 'node:child_process';
import { rmSync, watch } from 'node:fs';
import { register } from './registry.mjs';

const refresh = () => register().catch(e => console.error(e.message));
await refresh();
let timer;
for (const dir of ['core', 'features']) {
  watch(dir, { recursive: true }, () => {
    clearTimeout(timer);
    timer = setTimeout(refresh, 300);
  });
}
// Pages saved by an earlier `npm run build` would hide your changes.
rmSync('dist', { recursive: true, force: true });
const children = [
  spawn(process.execPath, ['node_modules/@angular/cli/bin/ng.js', 'build', '--watch', '--configuration', 'development'], { stdio: 'inherit' }),
  spawn('mvn', ['-q', 'compile', 'spring-boot:run'], { stdio: 'inherit', shell: process.platform === 'win32' }),
];
const stop = code => { for (const child of children) child.kill(); process.exit(code ?? 0); };
for (const child of children) child.on('exit', stop);
process.on('SIGINT', () => stop(0));
process.on('SIGTERM', () => stop(0));
