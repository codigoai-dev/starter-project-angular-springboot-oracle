# angular-springboot-oracle: agent guide

Angular (TypeScript, standalone components, signals, zoneless) + Spring Boot (Java 21+, Maven) + Oracle Database (19c or newer).

Add the code and dependencies the requested workflow needs. Inspect the relevant modules first. Reuse shared design primitives and module wiring. Choose a theme, authentication and optional modules when the project calls for them.

## Architecture contract

- `app/`: wiring only.
- `core/`: what the product can't work without, plus shared plumbing. Works on its own.
- `features/<name>/`: optional modules that use core and plug into its slots. List only feature dependencies in `requires`.
- Core never imports from `features/`, `app/` or `generated/`.
- Core and features share one shape (see Feature folder); create only what you need.
- Before building, state the core/feature split. When reviewing, judge against these rules.

## Security baseline

Apply security as you build. Decide who may use each route or action and what data it may read or change. Match additional controls to the app's data and exposure.

- Validate request data on the server, including route parameters, headers you rely on and uploads. Use the validated fields to build database queries and return only the data the caller may see. Escape untrusted output and sanitize user HTML if you render it.
- Enforce permission and record ownership on every restricted server request. Deny access unless the policy allows it. Use the app's authentication requirements to choose a sign-in approach. Add public registration only when the project needs it.
- Keep secrets out of Git, logs and client code. Use least-privilege credentials and preserve the stack's request protections. Apply CSRF protection to cookie-authenticated writes and abuse limits to public forms and sign-in where relevant.
- Test invalid input and verify that unauthenticated or unauthorized requests cannot read or change restricted records. Verify protections in the deployment configuration before launch. Structural checks cover module boundaries. Use runtime tests and review for security behavior. See [OWASP ASVS](https://owasp.org/www-project-application-security-verification-standard/).

### Stack-specific guidance

Validate input in the Spring Boot handler using DTOs with explicit validation. Use `JdbcClient.param(...)` for Oracle values and enforce access in loaders and handlers.

## 1. Decide
- **Read first:** `README.md`, `core/manifest.json` and any `features/*/manifest.json`. Extend what exists before making something similar.
- **Clear request:** build. State any assumptions in one line.
- **Unknown what to build:** ask one open question ("What do you want to build? Include anything you've decided; skip what you don't know") and nothing else.
- **Thin or unsure:** reply with a short plan (what you understood, the look, pages in one line each) ending "Say go, or tell me what to change."
- Ask only what users see and feel, never how to build it. Never send a list of questions.
- **Sort the project** (a shop: home, products, cart and checkout are core; each payment method and reviews are
  features; checkout offers a `checkout.payment` slot). Never an "essential feature".

## 2. Set up
- `npm install`. Java 21+ and Maven must be installed; Maven fetches the Java libraries on first build.
- **Database:** copy `.env.example` to `.env` (if missing) and set `DATABASE_URL` (a `jdbc:` address), `DATABASE_USER` and `DATABASE_PASSWORD`. No Oracle database available: tell the user (`README.md` has setup options); don't install it unasked.
- **Site:** set `name`, `description`, `url` in `core/site.json`. Use `"mode": "private"` to set the indexing policy for private tools. Enforce access on the server.

## 3. Build
Build the essential workflow in core and add optional modules as needed. Start with the contract the workflow depends on, then build only the data, handlers and UI it needs.

```bash
npm run new -- core home --path /             # core page: the home page
npm run new -- core products products         # core page /products (core is created the same way as a feature)
npm run new -- pay_card --slot checkout.payment   # feature that fills a slot a core page offers
npm run new -- docs docs                      # feature with a public page /docs, in the menu
npm run new -- tracker board --app            # app page /board (sidebar, never indexed)
npm run new -- docs article --path '/docs/[slug]'
npm run new -- reports reports --app --requires tracker        # depends on tracker
npm run new -- comments --slot task.aside --requires tracker   # shows on another feature's page
npm run new -- tracker --api /api/tasks       # API route
npm run new -- core orders orders --data      # page with a server loader
npm run migrate                               # tables, then seed data
npm run dev
```

### Core
Same shape as a feature (sample data: `core/backend/db/seed.sql`). Its pages and APIs use the same manifest and
`npm run new -- core ...`. Core is always on and can't be removed or replaced.

### Feature folder
```
features/<f>/
├── manifest.json
├── icon.svg, public/         # optional; public/x.png is served at /gen/<f>/x.png
├── content/                  # fixed text and data as .ts (plans, docs copy), imported by pages
├── frontend/pages/ components/ styles/<f>.css
└── backend/loaders/, api/, lib/, db/migrations/0001_name.sql, db/seed.sql, and public classes other features may use
```
- Feature folder names use underscores (`pay_card`); URLs use hyphens. Java package names are folder paths
  (`features.pay_card.backend.api`).
- Oracle SQL: end each statement with `;` at the end of a line, and a PL/SQL block with `/` on its own line. Table
  changes can't be rolled back, so keep migration files small. Don't edit statements that already ran.
- `lib/`: plain logic (validation, calculations). Tests beside the code: `*.test.ts` and `*Test.java` (JUnit); `npm test`.

### Manifest
The build creates routes, menu links, icons and slot content from it. `npm run new` writes it.

```json
{ "id": "reports", "enabled": true, "requires": ["tracker"],
  "pages": [{ "path": "/reports", "label": "Reports", "area": "app", "component": "ReportsPage",
              "title": "Reports", "loader": "ReportsLoader", "nav": 30, "icon": "icon.svg" }],
  "slots": [{ "name": "task.aside", "component": "TaskTime", "order": 20 }],
  "api": [{ "path": "/api/reports", "handler": "ReportsApi" }] }
```

- `title`, `description`: the page's search and tab text, set by the server.
- `component`: a `.ts` file in `frontend/pages/` (pages) or `frontend/components/` (slots) whose default export is the component.
- `loader`: a class in `backend/loaders/` that returns the page's data.
- `handler`: a `@RestController` class in `backend/api/`, served at that `path`. API paths start with `/api/`.
- `area`: `public` or `app`. `nav`: menu order (omit to hide). `indexable`: true by default for public.
- `icon`: a plain SVG using `currentColor`.
- Unknown fields fail the build. To add one, also write what reads it (`scripts/registry.mjs`, then where it shows).

### Slots
A named spot that any number of features fill. Offer one where others are likely to add things:

```ts
import { Slot } from '../../../../core/frontend/slot';   // from core pages: '../slot'; add Slot to `imports`
// template: <app-slot name="task.aside" [inputs]="{ taskId: task.id }" />
```
Write the name as a plain attribute (the build looks for it). Every part in a slot declares an `input()` for each value passed.

- Built in: `site.header`, `site.footer` (public pages), `site.head` (an `.html` file of tags and scripts; never title, description or canonical; shows with `npm start`, not in dev).
- Other slot parts render in the browser (and at build time on prebuilt pages): they get inputs from the page, or fetch their own API.

### Using another feature
Only when yours can't work without it, or uses its data.
- List it in `requires`. One way only; no cycles.
- Import only the public classes directly in its `backend` package, such as a service that offers just what is needed:
  `import features.tracker.backend.Tasks;` (never from its `api`, `loaders` or `lib` packages).
- Never query its tables. A foreign key to them is fine.

### Code
- A page (`frontend/pages/`) is a component with a default export and no selector. It reads `{ data, params, user }` with
  `readonly page = inject<PageContext<Data>>(PAGE)` (both from `core/frontend/page`). Keep changing values in signals.
- Styles go in the module's `frontend/styles/*.css`, loaded for the whole site (not `styleUrl`); prefix class names.
- Public pages without a loader or `[param]` are turned into HTML at build time: no `window` or random values while rendering (use `afterNextRender`).
  Pages with a loader get their title from the server, but their content is drawn in the browser. If search traffic to
  database content matters a lot, tell the user.
- A loader: `public class XLoader implements Loader` (`core.backend`), constructor-injected. Its result is sent to the
  browser as JSON: return only what the page may show. A `"_meta"` entry (`title`, `description`) sets them from the data.
  Not found or not allowed: `throw new ResponseStatusException(HttpStatus.NOT_FOUND)`.
- An API class uses `@GetMapping`, `@PostMapping("{id}")` and so on, with no class-level path. Validate every input.
  The frontend calls it with `fetch`; after a plain `<form>` post, return a 303 redirect.
- Data: inject Spring's `JdbcClient` (`.sql("... where id = ?").param(id)`); `@Transactional` for several statements. No ORM. Oracle returns column names in capitals: map rows to records (`.query(Product.class)`) rather than
  sending maps. Page with `offset ? rows fetch next ? rows only`.
- Frontend never imports backend code. `core/site.json` reaches the browser: no secrets.
- Layouts are already applied; pages render content only, with no `<main>`, menu or footer.
  - Public: `a.skip`, `header.bar > nav > a.brand + links`, `main#content.page` (64rem; override for full width), `footer.bar.foot`.
  - App: `div.app > aside.side > nav > a.brand + links`, `main.work`. `base.css` covers layout, focus, `.form .row .table`.
- Links are plain `<a href>`, not `routerLink`; `app/frontend/app.ts` swaps the page and keeps the menu and footer. Don't add Angular Router.
- `npm run dev` rebuilds Angular changes (refresh the browser); restart it after changing Java or a manifest.

### Outside features
| What | Where |
| --- | --- |
| Components used by several features | `core/frontend/components/` |
| Shared colors, type, basics | `core/frontend/styles/theme.css` |
| Menu, footer, sidebar markup | `core/frontend/shell/` |
| Home page | Delete `welcome.html` (the bare-project manual), then `npm run new -- core home --path /`; offer slots there |
| Sitemap URLs for `[slug]` pages | `extra` in `app/backend/Sitemap.java` |
| Signed-in user (`user` in pages and loaders) | `app/backend/Session.java`, calling your login feature |
| Error pages (404, 401, 403, 500) | Messages in `app/frontend/app.ts`, markup in `core/frontend/shell/error-page.ts`. Style `.error-page` and `.error-code` in `theme.css`. Keep messages fixed; never show error details |

## 4. Rules
- **Isolation:** a feature edits only `features/<f>/`; core work stays in `core/`. Never edit `generated/` or `(gen)/` folders.
- **Public pages (SEO):** unique title and description, canonical, sitemap, crawlable links, fast. Content that must be
  searchable goes on a page without a loader (built into HTML); loader content is drawn in the browser (see Code).
- **All pages:** one `<h1>`, ordered headings, semantic elements, labels, alt text, keyboard use, contrast, phones.
- **Login** (when the workflow requires it): add the feature `auth`. If the app stores passwords, use a maintained password-hashing implementation.
  For browser sessions, set `HttpOnly`, `Secure` and an appropriate `SameSite` policy. Offer a `requireUser()` from a public class in its `backend` package; features
  call it in every protected loader and API, and list `auth` in `requires`.
- Free by default: no paid or third-party service or script unless asked. No unneeded dependencies or duplicate code. Delete what you don't use.

## 5. Design
The starter has no look of its own, on purpose. Design one for this product; aim for a polished commercial product:
- A clear direction with its own palette, type scale, spacing, depth and accent. Light, dark or both.
- Strong hierarchy: marketing pages need a real hero and varied sections; app screens need density and clear states.
- Style hover, focus, active, empty, loading and error states. No raw browser controls.
- Free system or self-hosted fonts; no UI library unless asked.

## 6. Done when
- `npm run build` and `npm test` pass. Show the result with `npm start` (minified), not the dev server.
- You ran it, loaded every page with no console or server errors, and checked desktop and phone width.
- `welcome.html` is deleted (the home page replaces it), unless the user wants to keep the manual.
- `README.md` is updated, and the user has the link and the run command.

## Only when asked
- **Turn a feature off:** `"enabled": false`. Its pages, APIs, links and slot content disappear; features requiring it go off too; data stays. Turning off a login feature can leave pages open.
- **Remove:** `npm run remove -- <f>` (never delete by hand). Refused while others require it. It lists what is left to edit and the SQL to drop data. Back up data worth keeping first.
- **Upgrade beside the working version** (small fixes: just edit it):
  1. `npm run replace -- tasks tasks_v2` (a disabled copy).
  2. Change the copy, keeping class names and the public classes in `backend`. Add only new, additive migrations.
  3. `npm run switch -- tasks tasks_v2`, then migrate and build. Reverse the names to go back.
  4. Once proven, `npm run remove -- tasks` (its migrations are kept).
