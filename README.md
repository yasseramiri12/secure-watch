# SecureWatch

Application de supervision et de détection d'incidents de sécurité développée avec **Java 21**, **Jakarta EE 11**, **JPA 3.2 (Hibernate)**, **WildFly 42**, **Oracle 19c** et intégrée à **Graylog 7.2**.

---

## Architecture du pipeline

```text
Ubuntu (rsyslog / Syslog UDP)
   │
   ▼
Graylog 7.2 (Stream: Ubuntu Security Logs)
   │  REST API (/api/views/search/sync)
   ▼
GraylogClient ──▶ LogIntegrationService ──▶ LogAnalysisService (GraylogPollingScheduler)
                                                   │
                                                   ▼
                                            DetectionEngine
                                                   │
                                     ┌─────────────┴─────────────┐
                                     ▼                           ▼
                                AlertService              IncidentService
                                     │                           │
                                     └─────────────┬─────────────┘
                                                   ▼
                                              Oracle 19c
                                                   │
                                                   ▼
                                      API REST (/api/*) + JWT / RBAC
```

> **Note d'architecture** : les objets `Log` ne sont pas persistés dans Oracle ; ils restent indexés dans Graylog. Oracle stocke les systèmes (`SW_SYSTEMES`), règles (`SW_REGLES_DETECTION`), checkpoints (`SW_COLLECTE_CHECKPOINTS`), alertes (`SW_ALERTES` + `SW_ALERTES_LOGS_GRAYLOG`) et incidents (`SW_INCIDENTS` + `SW_HISTORIQUES_INCIDENTS`).

---

## Prérequis et variables d'environnement

- **Java 21** (JDK 21), **Maven 3.9+**, **WildFly 42.0.0.Final**, **Oracle 19c** (`java:/jdbc/SecureWatchDS`, schéma `SECUREWATCH`), **Graylog 7.2**.
- Ne jamais commiter de secrets. Définir les variables dans l'environnement de WildFly :

| Variable | Obligatoire | Description |
|---|---|---|
| `SECUREWATCH_ADMIN_PASSWORD` | Recommandée (1er démarrage) | Mot de passe initial du compte `admin` (12 à 128 caractères) |
| `SECUREWATCH_ADMIN_USERNAME` | Non (défaut `admin`) | Nom d'utilisateur administrateur initial |
| `SECUREWATCH_ADMIN_EMAIL` | Non (défaut `admin@securewatch.local`) | Email administrateur initial |
| `SECUREWATCH_JWT_SECRET` | Recommandée | Clé HMAC-SHA256 d'au moins 32 octets pour signer les JWT |
| `GRAYLOG_API_URL` | Oui pour Graylog | URL de base de Graylog (ex. `http://127.0.0.1:9000`) |
| `GRAYLOG_API_TOKEN` | Oui pour Graylog | Jeton API Graylog (HTTP Basic `token:token`) |
| `GRAYLOG_STREAM_ID` | Recommandée | Identifiant du stream Graylog (`Ubuntu Security Logs`) |
| `GRAYLOG_POLLING_ENABLED` | Non (auto si URL + token définis) | `true` ou `false` pour activer/désactiver le scheduler |
| `GRAYLOG_POLL_INTERVAL_SECONDS` | Non (défaut `60`, min `5`) | Fréquence du polling EJB (`GraylogPollingScheduler`) |
| `GRAYLOG_PAGE_SIZE` | Non (défaut `100`, max `1000`) | Taille de page pour `/api/views/search/sync` |
| `GRAYLOG_CONNECT_TIMEOUT_MS` | Non (défaut `5000`) | Timeout de connexion HTTP vers Graylog |
| `GRAYLOG_REQUEST_TIMEOUT_MS` | Non (défaut `10000`) | Timeout de requête HTTP vers Graylog |
| `GRAYLOG_OVERLAP_SECONDS` | Non (défaut `5`) | Chevauchement temporel anti-événements tardifs |

---

## Configuration WildFly 42

SecureWatch utilise `WEB-INF/jboss-web.xml` (`<security-domain>securewatch-domain</security-domain>`).
Configurer `securewatch-domain` dans les deux sous-systèmes via `jboss-cli` :

```text
/subsystem=undertow/application-security-domain=securewatch-domain:add(security-domain=ApplicationDomain, enable-jaspi=true, integrated-jaspi=false)
/subsystem=ejb3/application-security-domain=securewatch-domain:add(security-domain=ApplicationDomain)
reload
```

---

## Compilation, tests et packaging

```powershell
mvn clean package
```
Le WAR généré est `target/securewatch-1.0-SNAPSHOT.war`.

Test réel Graylog optionnel (avec tunnel SSH ouvert et `GRAYLOG_LIVE_TEST=true`) :
```powershell
mvn -Dtest=GraylogLiveManualIT test
```

---

## Procédure complète de démonstration (End-to-End)

### 1. Démarrage Oracle et WildFly
- Vérifier qu'Oracle 19c et la datasource `java:/jdbc/SecureWatchDS` sont actifs.
- Démarrer WildFly avec les variables d'environnement configurées et déployer `target/securewatch-1.0-SNAPSHOT.war`.

### 2. Configuration Graylog (tunnel SSH)
Sur le poste local (Windows PowerShell), ouvrir le tunnel SSH vers la VM Azure hébergeant Graylog :
```powershell
ssh -N -L 9000:127.0.0.1:9000 <UTILISATEUR_AZURE>@<IP_VM_AZURE>
```

### 3. Authentification JWT (PowerShell)
```powershell
$baseUrl = "http://localhost:8080/securewatch-1.0-SNAPSHOT/api"
$securePwd = Read-Host "Mot de passe admin" -AsSecureString
$plainPwd = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
    [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePwd))

$login = Invoke-RestMethod -Uri "$baseUrl/auth/login" -Method Post `
    -ContentType "application/json; charset=utf-8" `
    -Body (@{ nomUtilisateur = "admin"; motDePasse = $plainPwd } | ConvertTo-Json)
$headers = @{ Authorization = "Bearer $($login.token)" }
```

### 4. Création idempotente du système surveillé (`Yasser-VM`)
```powershell
$systemes = Invoke-RestMethod -Uri "$baseUrl/systemes" -Method Get -Headers $headers
if (-not ($systemes | Where-Object { $_.nomHote -eq "yasser-vm" })) {
    $systemeBody = @{
        nom         = "Yasser-VM"
        nomHote     = "Yasser-VM"
        adresseIP   = "<IP_PRIVEE_OU_PUBLIQUE_YASSER_VM>" # ou $null
        typeSysteme = "LINUX_SERVER"
        description = "VM Ubuntu Azure collectée via rsyslog et Graylog 7.2"
    } | ConvertTo-Json
    Invoke-RestMethod -Uri "$baseUrl/systemes" -Method Post -Headers $headers `
        -ContentType "application/json; charset=utf-8" -Body $systemeBody
}
```

### 5. Création idempotente de la règle de détection (`CRITIQUE` → incident `URGENTE`)
```powershell
$regles = Invoke-RestMethod -Uri "$baseUrl/regles" -Method Get -Headers $headers
if (-not ($regles | Where-Object { $_.critere -eq "SECUREWATCH_E2E_TEST" })) {
    $regleBody = @{
        nom             = "Test E2E Critique"
        description     = "Déclenche une alerte CRITIQUE et un incident URGENTE"
        critere         = "SECUREWATCH_E2E_TEST"
        seuil           = 1
        fenetreSecondes = 300
        niveauMinimal   = "INFORMATION"
        severiteAlerte  = "CRITIQUE"
        active          = $true
    } | ConvertTo-Json
    Invoke-RestMethod -Uri "$baseUrl/regles" -Method Post -Headers $headers `
        -ContentType "application/json; charset=utf-8" -Body $regleBody
}
```

### 6. Génération d'un événement de test sur la VM Ubuntu (Bash)
```bash
logger -p authpriv.notice "SECUREWATCH_E2E_TEST: Graylog Java integration"
```

### 7. Vérification des logs et déclenchement de l'analyse (PowerShell)
```powershell
# Vérifier la présence de l'événement dans Graylog via SecureWatch
Invoke-RestMethod -Uri "$baseUrl/logs/evenements?requete=SECUREWATCH_E2E_TEST" -Method Get -Headers $headers

# Attendre le cycle automatique (30-60 s) OU déclencher manuellement :
Invoke-RestMethod -Uri "$baseUrl/analyses/lancer" -Method Post -Headers $headers
```

### 8. Vérification des alertes et de la déduplication
```powershell
Invoke-RestMethod -Uri "$baseUrl/alertes" -Method Get -Headers $headers
Invoke-RestMethod -Uri "$baseUrl/alertes/statistiques" -Method Get -Headers $headers

# Relancer l'analyse : le compteur d'alertes ne doit pas augmenter
Invoke-RestMethod -Uri "$baseUrl/analyses/lancer" -Method Post -Headers $headers
```

### 9. Vérification des incidents
```powershell
Invoke-RestMethod -Uri "$baseUrl/incidents" -Method Get -Headers $headers
Invoke-RestMethod -Uri "$baseUrl/incidents/statistiques" -Method Get -Headers $headers
```
