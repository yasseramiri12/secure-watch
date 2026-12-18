# SecureWatch: front-end architecture

> **Recommendation: an Angular 22 single-page application with Angular Material, built by Maven
> and shipped inside the existing WAR on WildFly 42.** It talks to the existing `/api` JAX-RS
> layer over JWT, with no new server, no CORS and no extra deployable.

This document records the analysis of the backend, the decision and the reasons for it, the
architecture of the front-end in `frontend/`, and the remaining work in phases.

![Tableau de bord](screenshots/02-dashboard.png)

---

## 1. What the backend already gives us

| Finding | Where | Consequence for the UI |
|---|---|---|
| Pure REST API under `/api` (JAX-RS 4.0), JSON only. No JSF, no server-side views. | `HelloApplication.java:6` | The UI can be fully decoupled: a SPA is the natural client. |
| Stateless auth: a Bearer JWT (HS256) valid **8 h**, returned in the `/auth/login` body. No refresh token, no cookie. | `JwtService.java:27`, `AuthResource.java:41-66` | The client holds the token and sends `Authorization: Bearer`. It must log out on expiry. |
| JASPIC `HttpAuthenticationMechanism`: no header means `doNothing()`, an invalid or expired token means `401`. | `JwtAuthenticationMechanism.java:40-57` | Static files can be served from the same WAR without authentication. A global **401 → logout** handler is enough. |
| Fine-grained RBAC: 22 permission codes, 4 system roles, enforced by the `@RequirePermission` CDI interceptor. | `Permissions.java`, `DonneesInitiales.java`, `RequirePermissionInterceptor.java` | The UI must hide what a role cannot do (menu, buttons, routes). It needs the **effective permission list**. |
| `GET /auth/me` returns the roles but **not the permissions**, and `/roles` needs `ROLE_READ`, which only ADMIN has. | `UtilisateurDto.java`, `RoleResource.java:41` | **Gap.** Added `GET /api/auth/me/permissions` (§6). |
| A single error envelope `ErreurDto {statut, message, horodatage}` with stable status codes (400/401/403/404/409/502). | `ApiExceptionMapper.java:19-58` | One HTTP interceptor can map every error to a French message. 502 means Graylog is down. |
| Offset pagination (`debut`/`taille`) returns a **bare list without a total** for alerts and incidents. Graylog search returns `totalResults`. | `AlerteResource.java:31`, `IncidentResource.java:50`, `GraylogSearchPage.java` | The UI uses a "next/previous" pager for alerts and incidents and a full paginator for logs. |
| Dates are `LocalDateTime` **without an offset**. Entities use the JVM's local time (`LocalDateTime.now()`) and Graylog timestamps are UTC. | `Alerte.java:85`, `GraylogClient.java:460` | Two explicit parsers in `core/util/dates.ts`. Never `new Date(str)` blindly. |
| Logs are **not stored in Oracle**. They are read live from Graylog and capped at 500 per page. | `README.md`, `LogResource.java:33` | The log explorer is a thin, paged view over `/logs/evenements`. Alerts link to Graylog message IDs. |
| Incident workflow: `OUVERT → EN_COURS → RESOLU`, then closure through `POST /cloturer` only. A closed incident is read-only. | `Incident.java:164-226`, `IncidentResource.java` | The detail page offers status, priority, assignee, comments and history, and hides edits once `CLOTURE`. |
| French domain language throughout (`alertes`, `incidents`, `règles`…). | the whole codebase | French UI and `fr-FR` locale. TypeScript models mirror the Java record names 1:1. |

---

## 2. Decision

### Options considered

| Option | Verdict | Why |
|---|---|---|
| **Jakarta Faces 4.1 (JSF) + PrimeFaces** inside the WAR | Rejected | It is stateful and server-rendered, while the backend is a stateless JWT API. You would rebuild auth (Faces sessions) and bypass the REST layer that already has RBAC, validation and error mapping. Live dashboards, charts and interactive tables are harder. |
| **React + Vite** | Viable, not chosen | Excellent, but un-opinionated. You still have to pick a router, data layer, forms, DI and UI kit. More decisions and more drift for a Java/Jakarta team. |
| **Vue 3 / Svelte** | Viable, not chosen | Same trade-off as React, with a smaller enterprise component ecosystem. |
| **Separate Node/Next.js server (BFF)** | Rejected | It adds a runtime to operate and secure. SSR and SEO bring nothing to an authenticated SOC console. |
| **Angular 22 SPA + Angular Material, embedded in the WAR** | **Chosen** | See below. |

### Why Angular fits this project

1. **It mirrors the Jakarta EE mental model.** It has injectable services (CDI beans), functional
   HTTP interceptors (JAX-RS filters), route guards (`@RequirePermission`), typed reactive forms
   and strict TypeScript. Java developers are productive quickly, and the structure is enforced by the framework.
2. **Batteries included and long-term support.** Router, HttpClient, forms, i18n, testing (Vitest) and
   Material/CDK (data tables, dialogs, a11y) all come from one vendor with one coordinated
   six-monthly release and a documented upgrade path (`ng update`). That matters for a security product
   that must stay patched.
3. **Signals and `rxResource`.** Fine-grained reactivity without boilerplate suits a dashboard that
   auto-refreshes, filters and paginates.
4. **Same-origin deployment.** `ng build` outputs static files, and the Maven profile `frontend` drops them
   into the WAR. One artifact and one URL. There is no CORS to configure, so cross-origin calls stay impossible.
5. **Strict CSP compatible.** No inline scripts, and self-hosted fonts and icons (no Google Fonts CDN),
   so the app runs under `script-src 'self'` on an air-gapped SOC network.

### Stack

| Concern | Choice |
|---|---|
| Framework | Angular **22.3** (standalone components, zoneless, signals, new control flow) |
| UI kit | Angular **Material 3** + CDK (tables, dialogs, select, menus, sidenav, breakpoints) |
| Charts | **Chart.js 4**, tree-shaken, through a 30-line wrapper (`shared/chart.ts`). No extra Angular wrapper library. |
| Data fetching | `HttpClient` (fetch backend) + `rxResource` (signals) |
| Design system | Own SOC tokens in `styles.scss` (`--sw-*` CSS variables, `html.theme-dark` / `html.theme-light`) layered on Material 3 |
| Fonts and icons | Inter + JetBrains Mono (`@fontsource-variable/*`), `material-symbols` (all bundled, offline, CSP-safe) |
| Tests | Vitest via `@angular/build:unit-test` (+ jsdom) |
| Build | Angular CLI (esbuild) driven by `frontend-maven-plugin` (Node is installed per project, nothing global) |
| Node | 22.22+ LTS (pinned to `v22.23.5` in the POM) |

---

## 3. Runtime architecture

```text
                       ┌──────────────────────── WildFly 42 ─────────────────────────┐
 Browser               │  securewatch-1.0-SNAPSHOT.war                              │
 ┌──────────────────┐  │                                                            │
 │ Angular SPA      │  │  FrontendFilter (@WebFilter /*)                            │
 │  ├ AuthStore     │──┼─▶  • security headers (CSP, nosniff, DENY, no-referrer)    │
 │  ├ interceptors  │  │    • /incidents/42 → forward /index.html (deep links)      │
 │  ├ guards (RBAC) │  │                                                            │
 │  └ features/*    │  │  /index.html, /main-*.js, /media/*   (static, no auth)      │
 └────────┬─────────┘  │                                                            │
          │ fetch      │  /api/*  ──▶ JwtAuthenticationMechanism ──▶ JAX-RS Resources │
          │ Bearer JWT │                (JASPIC)          @RequirePermission          │
          └────────────┼──────────────────────────────────▶ Services ──▶ Oracle 19c   │
                       │                                         └──────▶ Graylog 7.2 │
                       └────────────────────────────────────────────────────────────┘

 Dev:  ng serve :4200 ──(proxy.conf.json: /api → :8080/securewatch-1.0-SNAPSHOT/api)──▶ WildFly
```

* **Base href.** The SPA is built with `--base-href=/${project.build.finalName}/`, and API calls use the
  **relative** URL `api/...`, which the browser resolves against `<base href>`. The same code therefore works
  under `ng serve` and inside the WAR, whatever the context root is.
* **Deep links and reloads.** `FrontendFilter` forwards any GET to a path that does not start with `/api` and
  has no file extension to `/index.html`. The Angular router then takes over.

---

## 4. Component design (`frontend/src/app`)

```text
core/                          framework-agnostic plumbing, no UI
  api/models.ts                TS mirror of every DTO and enum (dto/*.java, enumeration/*.java)
  api/api-base.ts              API_BASE_URL token ("api"), params() helper (drops null/empty)
  api/auth.api.ts              /auth/login, /auth/me, /auth/me/permissions, password change
  api/alertes.api.ts           /alertes, /alertes/{id}, /alertes/statistiques
  api/incidents.api.ts         /incidents + assignation, statut, priorite, cloturer, commentaires, historique
  api/logs.api.ts              /logs/evenements, /logs/{id}, /analyses/lancer
  api/referentiel.api.ts       SystemesApi (/systemes), ReglesApi (/regles + activation)
  api/admin.api.ts             UtilisateursApi (/utilisateurs, /actif, /roles), RolesApi (/roles, /permissions), PermissionsApi
  auth/auth.store.ts           signal store: token, user, permissions; sessionStorage; expiry timer; restore();
                               reloadUser() / reloadPermissions() after profile or matrix changes
  auth/auth.interceptor.ts     adds Bearer only to same-origin API calls
  auth/guards.ts               authGuard, permissionGuard(...P), anonymousGuard (all canMatch)
  auth/if-permission.directive.ts  *swIfPermission="P.X" | [P.X, P.Y]
  auth/permissions.ts          mirror of security/Permissions.java
  auth/permission-catalog.ts   French labels and icons per permission category (matrix, profile)
  http/error.interceptor.ts    ErreurDto → ApiError; 401 → logout('expiree'); other errors → toast
  http/http-context.ts         SILENT_ERRORS context token (caller renders the error itself, e.g. inline in a form)
  http/activity.ts             counts in-flight requests (topbar progress / refresh indicator)
  http/toast.ts, notifier.ts   toast stack (success / info / error, optional title)
  state/theme.store.ts         dark (default) / light, remembered in localStorage, follows nothing else
  state/refresh.store.ts       global "refresh" tick: 60 s auto-refresh while the tab is visible + manual button
  state/soc-counters.store.ts  sidebar badges and dashboard KPIs (critical alerts, open incidents, …)
  state/analysis.store.ts      "Lancer une analyse" (POST /analyses/lancer) + last ResultatAnalyseDto
  state/breadcrumb.store.ts    breadcrumb from route data, leaf overridable by detail pages (INC-…, Alerte #…)
  util/dates.ts                parseServerLocal (entities) / parseServerUtc (Graylog)
  util/validators.ts           password policy (12–128), match / different-from, unique value, role code pattern
  util/log-view.ts             normalises Log and GraylogMessageDto for the inspector drawer
layout/
  shell.ts/html/scss           collapsible sidebar (Supervision / Détection & Infra / Administration, badges),
                               topbar (breadcrumb, refresh indicator, "Lancer une analyse", theme, user menu)
  nav.ts                       menu definition (route, icon, permission, badge)
  logo.ts, forbidden.page.ts   brand mark, /acces-refuse
shared/                        presentational, mostly stateless
  badges.ts                    <sw-badge> for severity/status/priority/log level (+ pulse for CRITIQUE/URGENTE)
  chart.ts                     Chart.js wrapper, theme-aware (reads CSS variables), click → filter
  kpi-card.ts, empty-state.ts, skeleton.ts, avatar.ts, copy-button.ts, page-header.ts, pager.ts
  log-inspector.drawer.ts      side drawer for one Graylog message (level, UTC/local time, filterable and copyable fields)
  create-incident.dialog.ts    "Créer un incident" from an alert (inline errors)
  confirm.dialog.ts, relative-time.pipe.ts, server-date.pipe.ts
features/                      one lazy chunk per screen
  auth/login.page.*            split screen, generic 401 message, caps-lock hint, ?retour= (internal only), ?raison=expiree
  dashboard/                   clickable KPIs, dark charts (click → filtered list), analysis results, critical / incident feeds
  alertes/                     list (severity chips, search, query-param state) + detail (system, rule, Graylog IDs → drawer)
  incidents/                   list (status chips) + detail = investigation workspace (status, priority, assignee,
                               closure lock, chat comments ≤ 2000 chars, timeline)
  logs/                        Graylog search (query, 15 min / 1 h / 24 h / 7 j / custom, limit 1–500, inspector drawer)
  regles/                      table, instant toggle, create/edit dialog with live validation + plain-language preview
  systemes/                    card grid, type filter, create/edit dialog (unique nomHote checked live + 409)
  profil/                      identity, own profile edit (USER_UPDATE), password change 12–128, effective permissions
  admin/utilisateurs.page.ts   users: filters, create (generated password), activate/deactivate, roles add/remove
  admin/roles.page.*           role cards + permission matrix grouped by category, batched save
  admin/permission-matrix.ts   pure matrix logic (locks, diff) — unit tested
```

### Design system

* **Tokens.** Every colour is a CSS variable (`--sw-bg #0B1120`, `--sw-surface #111827`, `--sw-border #1F2937`, accent cyan,
  severity scales `--sw-crit / -high / -med / -low` with `-bg` and `-border` variants). `html.theme-light` redefines the same
  tokens, so components never test the theme. Charts read the variables when the theme changes.
* **Severity mapping.** CRITIQUE / URGENTE → red with a pulse, ELEVEE / HAUTE → amber, MOYENNE / NORMALE → blue-cyan,
  FAIBLE / BASSE → grey-green. One function (`toneOf`) drives badges, chart colours and row accents.
* **Typography.** Inter for the UI; JetBrains Mono (`.sw-mono`) for IPs, host names, `INC-` references, rule criteria and Graylog IDs.
* **States.** Every remote list has a skeleton, an empty state and an error state with "Réessayer"; mutations give a toast.
* **URL as state.** Filters, search, paging and the opened log (`?message=`) live in query parameters, so views can be bookmarked and shared.


### Routing and RBAC

| Route | Guard | Backend permission(s) used |
|---|---|---|
| `/login` | `anonymousGuard` | none |
| `/tableau-de-bord` | `authGuard` | widgets individually: `STATS_READ`, `ALERT_READ`, `INCIDENT_READ`, `LOG_READ` |
| `/alertes`, `/alertes/:id` | `ALERT_READ` | `INCIDENT_CREATE` for "Créer un incident" |
| `/incidents`, `/incidents/:id` | `INCIDENT_READ` | `INCIDENT_UPDATE`, `INCIDENT_ASSIGN` + `USER_READ`, `INCIDENT_CLOSE` |
| `/journaux` | `LOG_READ` | none |
| `/regles` | `RULE_READ` | `RULE_CREATE`, `RULE_UPDATE`, `RULE_DELETE` |
| `/systemes` | `SYSTEM_READ` | `SYSTEM_MANAGE` |
| `/profil` | `authGuard` | `USER_UPDATE` to edit one's own profile; password change for everyone |
| `/admin/utilisateurs` | `USER_READ` | `USER_CREATE`, `USER_UPDATE`, `USER_ROLE_ASSIGN` (+ `ROLE_READ` for role names) |
| `/admin/roles` | `ROLE_READ` | `ROLE_MANAGE`, `PERMISSION_READ` (catalogue), `USER_READ` (user counts) |
| topbar "Lancer une analyse" | `LOG_READ` | `POST /analyses/lancer` |

The admin screens mirror the server rules instead of discovering them by error: a user cannot change their own roles or
deactivate themselves; you can only grant permissions you hold (`verifierPeutAccorder`), so the other cells are locked;
`ADMIN` keeps `ROLE_MANAGE` and `USER_ROLE_ASSIGN`; system roles cannot be deleted and an assigned role cannot be deleted (409).

Client-side checks are **UX only**. Every call is still authorized server-side by `@RequirePermission`.

---

## 5. Data flows

**Login.** `LoginPage` calls `AuthStore.login()`, which posts to `/api/auth/login` (with silent errors so the form renders them). The store keeps
`{token, expiresAt, user}`, calls `GET /api/auth/me/permissions`, persists the session to `sessionStorage` and arms a
timer that logs out at `expiresAt`. It then navigates to `?retour=` (internal paths only) or `/`.

**Bootstrap or reload.** `provideAppInitializer` runs `AuthStore.restore()`. It reads `sessionStorage`, drops the session if expired,
then refreshes `me` and the permissions in parallel. If the account was disabled, locked or changed meanwhile, the server
answers 401 and the session is cleared before the first route is matched.

**Any API call.** The component calls `rxResource` / `XxxApi`, which goes through `HttpClient` (fetch), then `authInterceptor` (Bearer), then `errorInterceptor`. Errors map as follows:
* 401 calls `logout('expiree')`, which redirects to `/login?raison=expiree&retour=<url>`.
* 0, 403, 404, 409 or 502 show a toast with the backend's French message (`ErreurDto.message`) or a fallback.
* The `ApiError` is rethrown so the component can reset its busy state or reload.

**Mutations** (for example changing an incident's status) call `api.setStatus()`, then show a success toast and reload `incident`, `comments` and `history`.
The server is the source of truth. The only optimistic updates are the rule and user toggles, which roll back on error.

**Refresh.** `RefreshStore` emits a tick every 60 s (only while the tab is visible) and on the topbar button. Pages opt in with
`reloadOnRefresh(resource)`. `SocCountersStore` feeds the sidebar badges and the KPIs from the same tick.

**Forms with server rules.** Dialogs that can fail on a business rule (duplicate host name, wrong current password,
role code taken) send the request with `SILENT_ERRORS` and show the server message next to the field.

---

## 6. Backend changes in this branch

| Change | File | Why |
|---|---|---|
| `GET /api/auth/me/permissions` returns a sorted `List<String>` (any authenticated user) | `rest/AuthResource.java` | The UI needs effective permissions, and `/roles` is ADMIN-only. |
| `FrontendFilter`: security headers + SPA deep-link forward | `web/FrontendFilter.java` (+ `FrontendFilterTest`, 5 tests) | Reloading `/incidents/42` must not 404. CSP and anti-framing for the console. |
| Maven profile `frontend` | `pom.xml` | `mvn package -Pfrontend` installs Node locally, runs `npm ci`, the tests and `ng build`, and embeds the result in the WAR. Without the profile the build is **unchanged** (API only, landing page kept). |

Backend suite: **40/40 tests green** (35 existing + 5 new).

### Recommended backend follow-ups (not done here)

1. **Totals for lists.** Return `X-Total-Count` on `/alertes` and `/incidents` (or a page envelope like
   `GraylogSearchPage`) so the UI can show "1–20 of 312" and jump pages.
2. **Time zones.** Switch DTO dates to `Instant`/`OffsetDateTime` so every date carries its offset.
   Today entity times are in the server's zone without an offset, while Graylog times are UTC (see `dates.ts`).
   (Running WildFly with `-Duser.timezone=UTC` also works, but then the UI must parse entity dates with `parseServerUtc`.)
3. **`ALERT_ACKNOWLEDGE` has no endpoint.** The permission exists but no resource uses it. Add
   `POST /alertes/{id}/acquitter` (and a status field on `AlerteDto`) to support a triage workflow.
4. **`typeSysteme` is free text.** Promote it to an enum (the UI already proposes a controlled list).
5. **Live updates.** Add a Server-Sent Events endpoint (`GET /api/alertes/flux`, JAX-RS `Sse`) published by
   `AlertService`, so the dashboard updates instantly instead of polling every 60 s.
6. **Production hygiene.** `hibernate.hbm2ddl.auto=update` and `show_sql=true` (`persistence.xml:13-14`)
   should be profile-dependent. Add login rate limiting at the reverse proxy.
7. **Token hardening (optional).** Move the JWT to an `HttpOnly; Secure; SameSite=Strict` cookie and add a
   short-lived refresh flow. The UI is already isolated behind `AuthStore` and `authInterceptor`, so only those two files change.

---

## 7. Security notes (front-end)

* **Token storage.** `sessionStorage` is scoped to the tab and wiped on close. It is never `localStorage` and never in URLs.
  The strict CSP plus Angular's built-in output escaping (no `innerHTML`/`bypassSecurityTrust*` in the code base)
  are the XSS mitigations. Log messages from Graylog are attacker-controlled and are only rendered through interpolation.
* **Open redirect.** `?retour=` is accepted only if it starts with `/` and not `//`.
* **Least privilege in the UI.** Widgets do not even call endpoints the user cannot access (no 403 noise).
* **Session lifecycle.** The session is re-validated at startup, logs out automatically at JWT expiry, and logs out globally on any 401.
* **Headers.** CSP `default-src 'self'; script-src 'self'; frame-ancestors 'none'…`, plus `X-Content-Type-Options`,
  `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer` and `Permissions-Policy`.

---

## 8. Build sequence

### Phase 0: foundations ✅
- [x] Angular 22 workspace in `frontend/` (strict TS, zoneless, Vitest)
- [x] Dev proxy to WildFly (`proxy.conf.json`), production build into the WAR (`-Pfrontend`)
- [x] `FrontendFilter` (deep links + headers), `GET /auth/me/permissions`

### Phase 1: core ✅
- [x] DTO/enum mirror, typed API services, `API_BASE_URL`
- [x] `AuthStore` (signals, sessionStorage, expiry, restore), interceptors, guards, `*swIfPermission`
- [x] Material 3 theme, shell layout, French locale, self-hosted fonts and icons

### Phase 2: SOC features ✅
- [x] Login, dashboard (KPIs, charts, manual analysis, auto-refresh)
- [x] Alerts list and detail, create incident from alert
- [x] Incidents list and detail: status, priority, assignment, closure, comments, history
- [x] Graylog log explorer (query, range, pagination, field drill-down, deep link from alerts)
- [x] Detection rules CRUD + toggle; monitored systems CRUD

### Phase 3: SOC redesign and administration ✅
- [x] Design system: dark SOC theme by default, light theme toggle (remembered), Inter + JetBrains Mono, severity colours
- [x] Shell: collapsible grouped sidebar with badges, breadcrumb, refresh indicator, "Lancer une analyse", user menu
- [x] Every screen redesigned (skeletons, empty and error states, toasts, URL-driven filters)
- [x] `features/profil`: profile, password change (12–128 chars, strength meter), effective permissions
- [x] `features/admin/utilisateurs`: list, filters, create, activate/deactivate, assign or remove roles (`USER_READ`)
- [x] `features/admin/roles`: role CRUD + permission matrix grouped by category (`ROLE_READ`)

### Phase 4: hardening and polish
- [ ] Backend follow-ups 1–5 (§6), then wire totals and SSE into the UI
- [ ] Playwright E2E suite against a WildFly + Oracle test stack (smoke flows below)
- [ ] Accessibility audit (axe), table column chooser, CSV export of alerts and incidents

---

## 9. Testing strategy

| Level | Tooling | Scope | State |
|---|---|---|---|
| Unit | Vitest + TestBed + `HttpTestingController` | `AuthStore`, interceptors (token never sent to third-party hosts, 401 logout), guards, date parsing, validators (password policy, role code), theme store, badges and breadcrumbs, log normalisation, permission matrix (locks, diff), incident timeline, log time windows | 29 tests in 7 files, green |
| Backend | JUnit 5 | `FrontendFilter` routing rules + CSP | 5 tests, green |
| Smoke (manual, scripted) | Playwright against a throw-away mock API (not in the repo) that applies the backend's rules and sends the **same CSP** as `FrontendFilter` | login (401 message), dashboard KPIs and chart filters, analysis, alerts and detail drawer, alert → incident, investigation workspace (status, priority, assignee, comments, closure lock), log search and inspector deep link, rule toggle and live validation, unique host name, profile and password errors, users (create, roles, deactivate), roles (matrix locks, save, create, delete), light theme remembered, analyst restrictions, mobile layout | ~55 steps passed, no console error, no CSP violation |

Commands: `npm test` in `frontend/` (unit), `mvn test` (backend), `mvn package -Pfrontend` (everything).
The manual end-to-end procedure (Oracle, WildFly, Graylog, every screen and role) is in [`TESTING_GUIDE.md`](TESTING_GUIDE.md).

---

## 10. Screens

| | |
|---|---|
| ![Connexion](screenshots/01-login.png) | ![Tableau de bord](screenshots/02-dashboard.png) |
| ![Alertes](screenshots/03-alertes.png) | ![Alerte et inspecteur Graylog](screenshots/04-alerte-detail.png) |
| ![Incident](screenshots/05-incident-detail.png) | ![Journaux](screenshots/06-journaux.png) |
| ![Règles](screenshots/07-regles.png) | ![Systèmes](screenshots/08-systemes.png) |
| ![Profil](screenshots/09-profil.png) | ![Utilisateurs](screenshots/10-utilisateurs.png) |
| ![Rôles et permissions](screenshots/11-roles.png) | ![Thème clair](screenshots/12-theme-clair.png) |
