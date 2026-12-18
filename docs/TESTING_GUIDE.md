# SecureWatch: running and testing every feature

This guide runs SecureWatch end to end on Windows (PowerShell): Oracle, WildFly, Graylog, the REST API and the
Angular interface. Then it walks through every screen and checks what each role can and cannot do.

Run every command from the project folder, the one that contains `frontend`, `pom.xml` and `.git`.

---

## 1. Prerequisites

| Tool | Version | Check with |
|---|---|---|
| JDK | 21 | `java -version` |
| Maven | 3.9+ (or use `.\mvnw.cmd`) | `mvn -v` |
| WildFly | 42.0.0.Final | none |
| Oracle | 19c, PDB `orclpdb`, user/schema `SECUREWATCH` | none |
| Graylog | 7.2 on the Azure VM, reached through an SSH tunnel | none |
| Internet | the first build downloads Node.js from nodejs.org | none |

You don't need Node.js installed: the Maven profile `frontend` downloads its own copy into `target/node`.

---

## 2. Configure WildFly (once)

Start WildFly once, then open the CLI:

```powershell
& "$env:WILDFLY_HOME\bin\jboss-cli.bat" --connect
```

### 2a. Oracle datasource

Skip this if `java:/jdbc/SecureWatchDS` already exists. You need `ojdbc11.jar`, for example in `C:\drivers`.

```text
module add --name=com.oracle.ojdbc --resources=C:\drivers\ojdbc11.jar --dependencies=javax.api,jakarta.transaction.api
/subsystem=datasources/jdbc-driver=oracle:add(driver-name=oracle,driver-module-name=com.oracle.ojdbc,driver-class-name=oracle.jdbc.OracleDriver)
data-source add --name=SecureWatchDS --jndi-name=java:/jdbc/SecureWatchDS --driver-name=oracle --connection-url=jdbc:oracle:thin:@//localhost:1521/orclpdb --user-name=SECUREWATCH --password=<ORACLE_PASSWORD>
```

### 2b. Security domain

This is required for the JWT login to work:

```text
/subsystem=undertow/application-security-domain=securewatch-domain:add(security-domain=ApplicationDomain, enable-jaspi=true, integrated-jaspi=false)
/subsystem=ejb3/application-security-domain=securewatch-domain:add(security-domain=ApplicationDomain)
reload
```

The tables are created automatically on the first deployment (`hibernate.hbm2ddl.auto=update`).

---

## 3. Open the Graylog tunnel

Keep this window open for the whole test session:

```powershell
ssh -N -L 9000:127.0.0.1:9000 <AZURE_USER>@<AZURE_VM_IP>
```

---

## 4. Start WildFly with the environment variables

In a **new** PowerShell window, set the variables first, then start WildFly from that same window so it inherits them:

```powershell
$env:SECUREWATCH_ADMIN_PASSWORD   = "Admin-Password-2026!"
$env:SECUREWATCH_JWT_SECRET       = "change-me-to-a-random-secret-of-at-least-32-chars"
$env:GRAYLOG_API_URL              = "http://127.0.0.1:9000"
$env:GRAYLOG_API_TOKEN            = "<GRAYLOG_TOKEN>"
$env:GRAYLOG_STREAM_ID            = "<STREAM_ID>"
$env:GRAYLOG_POLL_INTERVAL_SECONDS = "30"

& "$env:WILDFLY_HOME\bin\standalone.bat"
```

- **Admin password:** 12 to 128 characters. It is only used on the **first** start, to create the `admin` account.
- **JWT secret:** at least 32 characters. Without it, a random key is generated and users are logged out every time
  WildFly restarts.

---

## 5. Build and deploy (API and interface in one WAR)

```powershell
mvn clean package -Pfrontend
Copy-Item target\securewatch-1.0-SNAPSHOT.war "$env:WILDFLY_HOME\standalone\deployments\"
```

The build runs the backend tests, the front-end tests and the Angular build. Then open
**http://localhost:8080/securewatch-1.0-SNAPSHOT/** and log in as `admin`.

---

## 6. Create one test user per role

**In the interface (recommended).** Log in as `admin`, open **Administration → Utilisateurs → Nouvel utilisateur** and
create `analyste` (SECURITY_ANALYST), `gestionnaire` (INCIDENT_MANAGER) and `lecteur` (VIEWER). The dialog checks the
password policy (12 to 128 characters) as you type and can generate a password; note it before closing.

**Or with the API**, if you prefer a script. All three accounts get the password `Test-Password-2026!`.

```powershell
$api = "http://localhost:8080/securewatch-1.0-SNAPSHOT/api"
$adminPwd = Read-Host "Admin password"
$t = (Invoke-RestMethod "$api/auth/login" -Method Post -ContentType "application/json" `
        -Body (@{ nomUtilisateur = "admin"; motDePasse = $adminPwd } | ConvertTo-Json)).token
$h = @{ Authorization = "Bearer $t" }

foreach ($u in @(
        @{ n = "analyste";     r = "SECURITY_ANALYST" },
        @{ n = "gestionnaire"; r = "INCIDENT_MANAGER" },
        @{ n = "lecteur";      r = "VIEWER" })) {
    $body = @{
        nomUtilisateur = $u.n
        email          = "$($u.n)@securewatch.local"
        nom            = $u.n
        prenom         = "Test"
        motDePasse     = "Test-Password-2026!"
        roles          = @($u.r)
    } | ConvertTo-Json
    Invoke-RestMethod "$api/utilisateurs" -Method Post -Headers $h `
        -ContentType "application/json; charset=utf-8" -Body $body
}
```

---

## 7. Set up test data in the interface (as `admin`)

1. **Systèmes surveillés → Nouveau système:** name `Yasser-VM`, hostname `Yasser-VM`, type `LINUX_SERVER`.
   The hostname must match the `source` field in Graylog. Otherwise no alert is created, and the WildFly log says
   "aucun système correspondant à la source".
2. **Règles de détection → Nouvelle règle:** create two rules, both with minimum level `Info`, threshold `1` and window `300` s:

   | Criterion | Severity | Purpose |
   |---|---|---|
   | `SECUREWATCH_E2E_TEST` | Critique | Creates an URGENTE incident **automatically** |
   | `SECUREWATCH_TEST_ELEVEE` | Élevée | Lets you create an incident **by hand** from its alert |

---

## 8. Generate events (on the Ubuntu VM)

```bash
logger -p authpriv.notice  "SECUREWATCH_E2E_TEST: critical test"
logger -p authpriv.warning "SECUREWATCH_TEST_ELEVEE: high test"
```

Wait about 30 seconds for the scheduler, or click **Lancer une analyse** in the top bar.

---

## 9. Test checklist

### As `admin`

**Shell and theme**

| Screen | Action | Expected result |
|---|---|---|
| Login | Wrong password, then press Enter | "Identifiants invalides ou compte indisponible." (same text for an unknown user or a disabled account) |
| Login | Stop WildFly, try to log in | "Serveur SecureWatch injoignable…" message, no technical details |
| Top bar | Click the sun / moon icon, then reload with F5 | Light theme stays after the reload (dark is the default) |
| Sidebar | "Replier le menu" | Icons only; hovering an icon shows its label. Alertes / Incidents badges show the counts |
| Top bar | Click "Lancer une analyse" | A toast with the counts (logs, rules, alerts, incidents); the KPIs and badges update |
| Top bar | Wait 60 s on the dashboard | "Mis à jour à l'instant" is refreshed without reloading the page |

**Supervision**

| Screen | Action | Expected result |
|---|---|---|
| Tableau de bord | Click the "Alertes critiques" KPI, then a doughnut segment | Alertes opens filtered on that severity |
| Tableau de bord | Click a bar of "Incidents par statut" | Incidents opens filtered on that status |
| Tableau de bord | Click "Lancer une analyse" again | No duplicate alerts (deduplication) |
| Alertes | Severity chips, search, previous / next | The list filters and pages; the URL keeps the filters (copy it into a new tab) |
| Alerte "Critique" | Open it | The linked incident is shown (it was created automatically) |
| Alerte "Élevée" | "Créer un incident", choose a priority | You land on the new incident (`INC-…`) |
| Alerte detail | Click a Graylog ID | The event inspector opens on the side: level, UTC and local time, message, every field (filterable, copyable) |
| Incident | Change status, priority, assignee; "M'assigner" | A toast confirms each change, the timeline records it |
| Incident | Write a comment, press Ctrl+Enter | The comment appears in the thread; counter limited to 2000 characters |
| Incident | Clôturer and confirm | A "Clôturé" banner appears; status, priority, assignee and comments are locked |
| Journaux | Search `SECUREWATCH`, period 1 h, then 24 h, then Personnalisée | Results for each window; an end before the start is refused |
| Journaux | Change "Résultats / page" to 500, use the paginator | Pages of up to 500 events |
| Journaux | Click a row, then copy the URL and open it in a new tab | The inspector opens on the same event (`?message=`) |

**Détection & Infra**

| Screen | Action | Expected result |
|---|---|---|
| Règles | Toggle a rule | Saved instantly; on error the toggle goes back |
| Règles | New rule with threshold 0 or window 0 | The field turns red immediately, Save stays disabled |
| Règles | Fill a valid rule | The preview sentence explains it ("Déclenche une alerte … si … en 5 min") |
| Systèmes | New system with an existing hostname (other case) | "Ce nom d'hôte est déjà utilisé par un autre système." before submitting |
| Systèmes | "Journaux 24 h" on a card | Journaux opens with `source:<hostname>` over 24 h |

**Administration and profile**

| Screen | Action | Expected result |
|---|---|---|
| Profil (user menu → Mon profil) | Change password with a wrong current password | Error under "Mot de passe actuel" |
| Profil | New password of 11 characters | Refused live (12 to 128 characters); the strength meter updates |
| Utilisateurs | Your own row | Its toggle is disabled (you cannot deactivate yourself) |
| Utilisateurs | Deactivate `lecteur`, then reactivate | Confirmation dialog, then the status changes; `lecteur` cannot log in while inactive |
| Utilisateurs | Add then remove a role on `analyste` | The role chip appears, then disappears after confirmation |
| Rôles & permissions | Matrix: tick a permission for VIEWER | The cell is highlighted and a save bar appears; "Enregistrer" saves it |
| Rôles & permissions | ADMIN column | `ROLE_MANAGE` and `USER_ROLE_ASSIGN` are locked |
| Rôles & permissions | "Nouveau rôle" with code `soc n2` | The code becomes `SOC_N2`; the role can be deleted while no user has it |
| Any page | Reload with F5 on `/incidents/1` | You stay logged in on the same page |
| Logged out | Open `…/incidents/1` | Login page, then you land back on `/incidents/1` |
| User menu | Se déconnecter | Back to the login page; Back button does not reopen the app |

### Role restrictions

Log out, then log in as each test user. With the default roles created by `DonneesInitiales`:

| User | Should see | Should NOT see |
|---|---|---|
| `analyste` | Journaux, Règles (read-only), Systèmes, "Lancer une analyse"; can create incidents, change status and priority, and comment | Dashboard KPIs and charts, Assign, Clôturer, the Administration section |
| `gestionnaire` | KPIs and charts, Journaux, Assign, Clôturer; Administration → Utilisateurs (read-only) | Rôles & permissions, New rule, New system, user edit buttons |
| `lecteur` | Dashboard (lists only), Alertes, Incidents, Systèmes; Mon profil (password change) | Journaux, Règles, "Lancer une analyse", every edit button, Administration |

Also check that typing `…/regles` or `…/admin/roles` directly in the address bar as `lecteur` shows the **Accès refusé** page.

### Optional API check

The existing PowerShell script still works against the same deployment:

```powershell
.\scripts\run-e2e-validation.ps1 -Query "SECUREWATCH_E2E_TEST"
```

### Automated tests

```powershell
mvn test                                        # backend (JUnit 5)
cd frontend; npm ci; npm test; npm run build    # front-end (Vitest, then production build)
```

---

## 10. Working on the interface only

To develop the UI against the deployed backend:

```powershell
cd frontend
npm ci
npm start   # http://localhost:4200, with /api forwarded to WildFly on port 8080
```

If the WAR is deployed under another context root, change `target` in `frontend/proxy.conf.json`.
Every screen calls the real `/api/*` endpoints: there is no mock data in the application, so WildFly must be running.

---

## 11. Troubleshooting

| Problem | Cause and fix |
|---|---|
| Cannot log in as `admin` | `SECUREWATCH_ADMIN_PASSWORD` was missing or shorter than 12 characters at the first start. The WildFly log says "Administrateur initial non créé". Set it and restart. |
| Logged out after a WildFly restart | `SECUREWATCH_JWT_SECRET` is not set, so the signing key changes on each start. |
| "Graylog est indisponible" (HTTP 502) | The SSH tunnel is closed, or `GRAYLOG_API_TOKEN` or `GRAYLOG_STREAM_ID` is wrong. |
| No alerts are generated | The system's hostname doesn't match the Graylog `source`, or the rule is inactive or its minimum level is too high. |
| 404 when reloading a page, or the old landing page appears | The WAR was built without `-Pfrontend`. |
| Maven fails while downloading Node | No access to nodejs.org from this machine. |
| Alert or incident dates look shifted by one or more hours | They are stored in the WildFly server's time zone without an offset and shown as is. Keep the server and the browsers in the same time zone until the backend sends dates with an offset (see `FRONTEND_ARCHITECTURE.md`, follow-up 2). Graylog log times are converted correctly. |
