# SecureWatch UI (Angular 22)

Front-end of SecureWatch: a single-page application served from the same WAR as the Jakarta EE API.
Architecture, the reasons for each choice, and the roadmap are in [`../docs/FRONTEND_ARCHITECTURE.md`](../docs/FRONTEND_ARCHITECTURE.md).
To run the whole stack and test every feature, follow [`../docs/TESTING_GUIDE.md`](../docs/TESTING_GUIDE.md).

## Prerequisites

- Node.js **22.22+** (LTS) and npm 10+. This is only needed for development; the Maven build downloads its own Node.
- The SecureWatch backend deployed on WildFly at `http://localhost:8080/securewatch-1.0-SNAPSHOT`.

## Development

```bash
cd frontend
npm ci
npm start          # http://localhost:4200, with /api proxied to WildFly (proxy.conf.json)
```

Log in with the admin account created at first start (`SECUREWATCH_ADMIN_USERNAME` / `SECUREWATCH_ADMIN_PASSWORD`).
If your WAR is deployed under another context root, change `target` in `proxy.conf.json`.

## Tests and build

```bash
npm test           # Vitest unit tests (auth, interceptors, guards, dates, validators, stores, permission matrix…)
npm run build      # production build in dist/securewatch-ui/browser
```

## Packaging into the WAR

From the repository root:

```bash
mvn clean package -Pfrontend
```

This installs Node into `target/node`, runs `npm ci`, `npm test` and `ng build --base-href=/securewatch-1.0-SNAPSHOT/`, and
copies the output to the root of `target/securewatch-1.0-SNAPSHOT.war`. Deploy the WAR and open
`http://localhost:8080/securewatch-1.0-SNAPSHOT/`.

Without `-Pfrontend`, the Maven build is unchanged: an API-only WAR with the static landing page.

## Layout

```text
src/app/core       API clients (typed DTOs), auth store, interceptors, guards, RBAC directive,
                   session stores (theme, refresh, SOC counters, analysis, breadcrumb), validators
src/app/layout     shell (grouped sidebar with badges, top bar), access-denied page
src/app/shared     badges, KPI card, chart, skeleton, empty state, log inspector drawer, dialogs, pipes
src/app/features   login, dashboard, alertes, incidents, journaux (Graylog), règles, systèmes,
                   profil, admin (utilisateurs, rôles & permissions)
src/styles.scss    design system: --sw-* tokens for the dark (default) and light themes, .sw-* utility classes
```

## Conventions

- **One lazy route per screen** (`loadComponent` / `loadChildren`) and standalone components only.
- **Signals for state** (`signal`, `computed`, `rxResource`). No NgModules, no global store library.
- **Mirror the backend.** Update `core/api/models.ts` and `core/auth/permissions.ts` whenever a Java DTO, enum or
  permission changes.
- **Dates.** Use `serverDate` / `parseServerLocal` for entity dates and `'utc'` / `parseServerUtc` for Graylog timestamps.
- **RBAC.** Use `permissionGuard(P.X)` on routes and `*swIfPermission="P.X"` in templates. The server stays the authority.
- **Errors.** The error interceptor shows them as toasts. Pass `{ context: silent() }` only when the component renders the error itself.
- **Theme.** Use the `--sw-*` CSS variables, never hard-coded colours, so both themes work. Monospace (`.sw-mono`) for IPs,
  host names, `INC-` references and Graylog IDs. Severity colours come from `toneOf()` in `shared/badges.ts`.
- **Real data only.** Every screen reads the real `/api/*` endpoints; do not add mock data to the application.
- **Filters in the URL.** List filters, search and paging are query parameters (bound as component inputs).
