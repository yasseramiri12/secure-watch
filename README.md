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

---

## Prérequis

- **Java 21** (JDK 21)
- **Maven 3.9+**
- **WildFly 42.0.0.Final**
- **Oracle 19c** avec la datasource JTA `java:/jdbc/SecureWatchDS`
- **Graylog 7.2** accessible via REST API (ex. tunnel SSH local `http://127.0.0.1:9000`)

---

## Variables d'environnement

Ne jamais commiter les secrets dans le dépôt. Définir les variables ci-dessous dans l'environnement de WildFly avant le démarrage :

| Variable | Obligatoire | Description |
|---|---|---|
| `SECUREWATCH_ADMIN_PASSWORD` | Recommandée (1er démarrage) | Mot de passe initial du compte `admin` créé par `DonneesInitiales` (12 à 128 caractères) |
| `SECUREWATCH_ADMIN_USERNAME` | Non (défaut `admin`) | Nom d'utilisateur du compte administrateur initial |
| `SECUREWATCH_ADMIN_EMAIL` | Non (défaut `admin@securewatch.local`) | Email du compte administrateur initial |
| `SECUREWATCH_JWT_SECRET` | Recommandée | Clé secrète HMAC-SHA256 d'au moins 32 octets pour signer les JWT |
| `GRAYLOG_API_URL` | Oui pour Graylog | URL de base de Graylog (ex. `http://127.0.0.1:9000`) |
| `GRAYLOG_API_TOKEN` | Oui pour Graylog | Jeton API Graylog (authentification HTTP Basic `token:token`) |
| `GRAYLOG_STREAM_ID` | Recommandée | Identifiant du stream Graylog (ex. `Ubuntu Security Logs`) |
| `GRAYLOG_POLLING_ENABLED` | Non (auto si URL + token définis) | `true` ou `false` pour activer/désactiver le scheduler |
| `GRAYLOG_POLL_INTERVAL_SECONDS` | Non (défaut `60`, min `5`) | Fréquence du polling EJB (`GraylogPollingScheduler`) |
| `GRAYLOG_PAGE_SIZE` | Non (défaut `100`, max `1000`) | Taille de page pour `/api/views/search/sync` |
| `GRAYLOG_CONNECT_TIMEOUT_MS` | Non (défaut `5000`) | Timeout de connexion HTTP vers Graylog |
| `GRAYLOG_REQUEST_TIMEOUT_MS` | Non (défaut `10000`) | Timeout de requête HTTP vers Graylog |
| `GRAYLOG_OVERLAP_SECONDS` | Non (défaut `5`) | Chevauchement temporel anti-événements tardifs |

---

## Configuration WildFly 42 (Domaine de sécurité dédié)

SecureWatch utilise `WEB-INF/jboss-web.xml` avec `<security-domain>securewatch-domain</security-domain>`.
Pour permettre à Soteria (`JwtAuthenticationMechanism`) d'authentifier les utilisateurs depuis Oracle sans impacter les autres applications (`other`) et sans casser le déploiement des EJB (`GraylogPollingScheduler`, `DonneesInitiales`), configurer les deux sous-systèmes dans `jboss-cli` :

```text
/subsystem=undertow/application-security-domain=securewatch-domain:add(security-domain=ApplicationDomain, enable-jaspi=true, integrated-jaspi=false)
/subsystem=ejb3/application-security-domain=securewatch-domain:add(security-domain=ApplicationDomain)
reload
```

---

## Compilation, tests et packaging

### Tests unitaires et compilation du WAR
```powershell
mvn clean package
```
Le WAR généré se trouve dans `target/securewatch-1.0-SNAPSHOT.war`.

### Test réel Graylog 7.2 (optionnel)
Avec le tunnel SSH vers Graylog ouvert et `GRAYLOG_LIVE_TEST=true`, `GRAYLOG_API_URL`, `GRAYLOG_API_TOKEN`, `GRAYLOG_STREAM_ID` définis :
```powershell
mvn -Dtest=GraylogLiveManualIT test
```

---

## Procédure de démonstration (End-to-End)

1. **Authentification (`POST /api/auth/login`)** :
   Récupérer un token JWT avec le compte `admin` :
   ```powershell
   $login = Invoke-RestMethod -Uri "http://localhost:8080/securewatch-1.0-SNAPSHOT/api/auth/login" `
     -Method Post -ContentType "application/json" `
     -Body '{"nomUtilisateur":"admin","motDePasse":"<MOT_DE_PASSE>"}'
   $headers = @{ Authorization = "Bearer $($login.token)" }
   ```
2. **Enregistrer le système source** (`POST /api/systemes`) avec le `nomHote` exact émis par Graylog (ex. `Yasser-VM`).
3. **Créer ou vérifier une règle de détection active** (`POST /api/regles`, ex. critère `SECUREWATCH_E2E_TEST`, seuil `1`, fenêtre `300`, niveau `INFORMATION`, sévérité `CRITIQUE`).
4. **Générer un événement côté Ubuntu** :
   ```bash
   logger -p authpriv.notice "SECUREWATCH_E2E_TEST: Graylog Java integration"
   ```
5. **Déclencher l'analyse ou attendre le cycle du `GraylogPollingScheduler`** (`POST /api/analyses/lancer`).
6. **Vérifier les résultats dans SecureWatch** :
   - `GET /api/logs/evenements`
   - `GET /api/alertes` et `GET /api/alertes/statistiques`
   - `GET /api/incidents` et `GET /api/incidents/statistiques`
