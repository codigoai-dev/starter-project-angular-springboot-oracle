# Free Angular + Spring Boot + Oracle Starter Template

A free Angular + Spring Boot + Oracle starter template and boilerplate for building websites or web apps with an AI coding agent. The starter project separates app wiring, core capabilities and optional features. A skeleton, not a finished product: no theme, content or optional features are included.

[Free Angular + Spring Boot + Oracle starter template: details and setup](https://codigoai.dev/library/stacks/angular-springboot-oracle).

Related: [React + Spring Boot + Oracle](https://github.com/codigoai-dev/starter-project-react-springboot-oracle) · [Angular + Spring Boot + PostgreSQL](https://github.com/codigoai-dev/starter-project-angular-springboot-postgres) · [Angular + ASP.NET Core + SQL Server](https://github.com/codigoai-dev/starter-project-angular-dotnet-sqlserver) · [All starter templates](https://codigoai.dev/library/stacks).

It keeps code in the right place. It doesn't check that the code works or is secure, so review what gets built.

**Stack:** Angular (TypeScript), Spring Boot (Java), Oracle Database. No UI library or ORM.

**Build tool:** Angular's own (`@angular/build`). Pages and menu come from the manifests, not Angular Router.

**Search engines:** fixed public pages are built into real HTML. Pages showing database content get a proper title and description, but their content loads in the browser. If search traffic to that content is central, a server-rendered starter suits better.

## Structure

```
app/        wiring only: server, page rendering, menu, sitemap, error messages
core/       the project's essentials (home, products, checkout...) plus shared plumbing
features/   optional extras, one folder each (a payment method, reviews, a blog)
scripts/    new, remove, replace, switch, migrate, check
```

- **Core** is what the project can't work without. It works on its own.
- **Features** can be added, removed, turned off or swapped. They use core; core never uses them. A feature fills slots that core pages offer.
- Core and every feature have the same shape: `manifest.json`, `frontend/`, `backend/` (with `db/migrations`). The manifest creates the pages, menu links, icons and slot content, so nothing is wired by hand.
- Why: files have assigned places, changes stay inside one folder, parts can be removed or replaced safely, and people can work on separate features without conflicts. The build checks these rules.

## Run

Needs Java 21+, Maven, Node.js 24.15+, and Oracle Database once you store data. The first build downloads the Java libraries.

```bash
git clone https://github.com/codigoai-dev/starter-project-angular-springboot-oracle.git
cd starter-project-angular-springboot-oracle
npm install
npm run dev
```

Open http://localhost:3000 for a short manual page (`welcome.html`). Delete it when you build the home page. For production: `npm run build`, then `npm start` (or run `java -jar target/app.jar` from this folder).

Behind a proxy that handles HTTPS, set `SITE_URL` to the public address, or form posts to your API are refused.

## Add things

```bash
npm run new -- core products products   # a core page
npm run new -- pay_card --slot checkout.payment   # a feature that fills a slot
npm run new -- docs docs                # a feature with a public page
npm run remove -- docs                  # remove a feature cleanly
```

Turn a feature off with `"enabled": false` in its manifest. Upgrade one beside the working version with `npm run replace` and `npm run switch`.

## Database

```bash
cp .env.example .env     # put your database address, user and password in it
npm run migrate          # creates tables and loads any sample data
```

No Oracle database yet? Oracle Database Free runs in Docker (using it accepts Oracle's license). Choose your own passwords:

```bash
docker run -d --name oracle -p 1521:1521 -e ORACLE_PWD='<admin-password>' container-registry.oracle.com/database/free:latest
```

Once it reports that the database is ready, create the user the app signs in as:

```bash
docker exec -it oracle sqlplus system@FREEPDB1
```

```sql
create user app identified by "<your-password>";
grant connect, resource, create view, unlimited tablespace to app;
```

## Where things go

- Site name, description, private mode: `core/site.json` (`"mode": "private"` keeps the whole project out of search engines).
- Colors, fonts, spacing, error-page look: `core/frontend/styles/theme.css`.
- Menu and footer markup: `core/frontend/shell/`.
- Fixed text or data: `content/` in the module. Tests: `*.test.ts` or `*Test.java` beside the code.
- Agents: read `AGENTS.md`.

## License

MIT, see `LICENSE`. Made by Aileen Suarez. See more at [codigoai.dev](https://codigoai.dev).
