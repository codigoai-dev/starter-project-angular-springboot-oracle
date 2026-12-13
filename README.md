# Free Angular + Spring Boot + Oracle Starter Template

CodigoAi gives you and your coding agent a working foundation. Add the theme, sign-in and product features your app needs as you build. Starting with fewer assumptions leaves you free to choose your tools and can save agent credits on rework.

[Free Angular + Spring Boot + Oracle starter template: details and setup](https://codigoai.dev/library/stacks/angular-springboot-oracle).

Related: [React + Spring Boot + Oracle](https://github.com/codigoai-dev/starter-project-react-springboot-oracle) · [Angular + Spring Boot + PostgreSQL](https://github.com/codigoai-dev/starter-project-angular-springboot-postgres) · [Angular + ASP.NET Core + SQL Server](https://github.com/codigoai-dev/starter-project-angular-dotnet-sqlserver) · [All starter templates](https://codigoai.dev/library/stacks).

**Stack:** Angular (TypeScript), Spring Boot (Java), Oracle Database.

Angular uses `@angular/build`. The module manifests configure routes and navigation.

Fixed public pages ship as HTML. Pages with data loaders serve metadata and load their content in the browser.

## Project structure

- `core/` owns the workflows the app needs to work and the utilities they share.
- `features/<name>/` holds optional modules. Core works with every feature turned off.
- `app/` connects the modules. Their manifests register pages, navigation and slots.

Follow [AGENTS.md](AGENTS.md) for module boundaries, project-specific security and how to verify changes.

## Run

Needs Java 21+, Maven, Node.js 24.15+, and Oracle Database once you store data. The first build downloads the Java libraries.

```bash
git clone https://github.com/codigoai-dev/starter-project-angular-springboot-oracle.git
cd starter-project-angular-springboot-oracle
npm install
npm run dev
```

Open http://localhost:3000 for a short manual page (`welcome.html`). Delete it when you build the home page. For production: `npm run build`, then `npm start` (or run `java -jar target/app.jar` from this folder).

When deploying behind an HTTPS proxy, set `SITE_URL` to the public origin used by browser requests.

## Add a module

```bash
npm run new -- core products products   # a core page
npm run new -- pay_card --slot checkout.payment   # a feature that fills a slot
npm run new -- docs docs                # a feature with a public page
npm run remove -- docs                  # remove a feature cleanly
```

Disable a feature in its manifest with `"enabled": false`. Use `npm run replace` and `npm run switch` to prepare and activate a replacement.

## Database

```bash
cp .env.example .env     # put your database address, user and password in it
npm run migrate          # creates tables and loads any sample data
```

No Oracle database yet? Oracle Database Free runs in Docker (using it accepts Oracle's license). Choose your own passwords:

```bash
docker run -d --name oracle -p 127.0.0.1:1521:1521 -e ORACLE_PWD='<admin-password>' container-registry.oracle.com/database/free:latest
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

- Set the site name, description and indexing policy in `core/site.json`. Use server-side access controls for private pages.
- Set shared styles in `core/frontend/styles/theme.css` and edit the menu and footer in `core/frontend/shell/`.
- Fixed text or data: `content/` in the module. Tests: `*.test.ts` or `*Test.java` beside the code.

## License

MIT, see `LICENSE`. Made by Aileen Suarez. See more at [codigoai.dev](https://codigoai.dev).
