# Guide de Soutenance — Projet SecureWatch

Ce document est conçu spécifiquement pour préparer et structurer **la présentation orale, la démonstration en direct et les réponses aux questions du jury** lors de la soutenance du projet **SecureWatch**.

---

## 1. Pitch d'introduction (1 à 2 minutes)

> **Problématique** : Un serveur exposé sur Internet (comme notre VM Ubuntu sur Azure) subit en permanence des tentatives d'intrusion SSH, des élévations de privilèges `sudo` et des erreurs système. Consulter manuellement des milliers de lignes `/var/log/auth.log` ou même un outil d'indexation brut ne suffit pas à gérer la réponse à incident ni à tracer qui a traité quelle alerte.
>
> **Solution — SecureWatch** : Nous avons conçu et développé une plateforme **SIEM / SOC légère de bout en bout** qui :
> 1. **Collecte** automatiquement les journaux de sécurité Linux centralisés dans **Graylog 7.2**.
> 2. **Corrèle** ces événements en Java via un moteur de règles à **fenêtre temporelle glissante**.
> 3. **Qualifie et persiste** dans **Oracle 19c** des **alertes** rattachées aux actifs du parc informatique, sans dupliquer inutilement les téraoctets de logs bruts.
> 4. **Automatise la réponse à incident** (ouverture automatique d'un incident **URGENTE** dès qu'une alerte **CRITIQUE** survient, assignation, commentaires et piste d'audit immuable).
> 5. **Sécurise l'accès** avec une authentification **JWT stateless**, du hachage **PBKDF2 (600 000 itérations)** et un contrôle d'accès **RBAC dynamique** à 22 permissions, exploité depuis une interface **Angular 22** dédiée aux analystes SOC.

---

## 2. Architecture globale & justification des choix techniques

```text
[VM Ubuntu Azure] ──(rsyslog UDP 5140)──▶ [Graylog 7.2 + MongoDB + Data Node]
                                                   │
                                     Tunnel SSH (127.0.0.1:9000)
                                     POST /api/views/search/sync
                                                   │
                                                   ▼
┌─────────────────────────── WildFly 42 (Java 21 / Jakarta EE 11) ───────────────────────────┐
│                                                                                            │
│  [GraylogPollingScheduler] (@Singleton @Startup EJB Timer)                                 │
│            │                                                                               │
│            ▼                                                                               │
│  [LogAnalysisService] ──▶ [LogIntegrationService] ──▶ [GraylogClient] (Java 21 HttpClient) │
│            │                                                                               │
│            ├──▶ Curseur incrémental : [CollecteCheckpoint] (anti-perte & anti-doublon)     │
│            ├──▶ Corrélation :         [DetectionEngine] / [RegleDetection.evaluer()]       │
│            ├──▶ Qualification :       [AlertService] (résolution Systeme par hôte/IP)      │
│            └──▶ Escalade :            [IncidentService] (Alerte CRITIQUE ──▶ Incident)     │
│                                                                                            │
│  [Ressources JAX-RS /api/*] ◀── Sécurité : [JwtAuthenticationMechanism] + [@RequirePermission]
└──────────────────────────────────────────────┬─────────────────────────────────────────────┘
                                               │ JTA / JPA 3.2 (Hibernate 7.4)
                                               ▼
                                      [Oracle Database 19c]
                                    (12 entités JPA + table logs IDs)
                                               ▲
                                               │ JSON / HTTPS / Proxy REST
                                    [Frontend SOC Angular 22]
```

### Pourquoi ces choix technologiques ? (Réponses prêtes pour le jury)
1. **Pourquoi hybrider Graylog + Oracle 19c au lieu de tout mettre dans Oracle ?**
   - Un SGBD relationnel n'est pas fait pour indexer en plein texte des millions de lignes de logs bruts.
   - **Graylog (OpenSearch/Data Node)** excelle dans l'ingestion Syslog haut débit et la recherche plein texte (`Log` est volontairement une classe métier **non persistée** dans `model/`).
   - **Oracle 19c** garantit l'intégrité transactionnelle ACID sur les données structurées critiques : utilisateurs, droits RBAC, règles, checkpoints, alertes (qui ne stockent que les `_id` Graylog dans `SW_ALERTES_LOGS_GRAYLOG`) et cycle de vie des incidents.
2. **Pourquoi Jakarta EE 11 & WildFly 42 (et non Spring Boot) ?**
   - Respect strict des standards d'entreprise Jakarta EE 11 : **CDI 4.1** pour l'injection et les événements transactionnels, **EJB 4.0** (`@Singleton @Startup` + `TimerService`) pour l'ordonnancement natif sans librairie tierce, **JPA 3.2** en JTA, **JAX-RS 4.0** pour l'API REST et **Jakarta Security 4.0 (Soteria)** pour l'authentification.
3. **Pourquoi un tunnel SSH vers Graylog ?**
   - Principe de **défense en profondeur** : l'interface et l'API REST de Graylog sur Azure ne sont jamais exposées sur Internet (`127.0.0.1:9000` uniquement via tunnel chiffré SSH).

---

## 3. Fonctionnement interne étape par étape (Le cœur métier)

### Étape 1 — Collecte incrémentale résiliente (`GraylogPollingScheduler` & `LogAnalysisService`)
- Au démarrage de WildFly, `GraylogPollingScheduler` vérifie si `GRAYLOG_API_URL` et `GRAYLOG_API_TOKEN` sont présents et crée un timer périodique (ex. toutes les 30 secondes).
- Un verrou atomique (`AtomicBoolean collecteEnCours`) empêche deux collectes de se chevaucher si Graylog répond lentement.
- `LogAnalysisService` charge l'entité `CollecteCheckpoint` (`SW_COLLECTE_CHECKPOINTS`) correspondant au stream :
  - **1re exécution** : interroge les 15 dernières minutes.
  - **Exécutions suivantes** : repart de `dernierHorodatage - overlapSeconds` (5 s par défaut) afin de ne jamais rater un événement indexé légèrement en retard par Graylog.
  - Les identifiants `_id` récents mémorisés dans le checkpoint filtrent immédiatement les logs déjà vus lors du chevauchement.
- `LogIntegrationService` pagine automatiquement sur `/api/views/search/sync` (`offset` / `limit`, tri chronologique ascendant) pour ne manquer aucun événement même en cas de pic (> 100 logs).
- **Tolérance aux pannes** : toute la passe s'exécute dans une transaction `@Transactional`. Si Graylog ou Oracle échoue au milieu, la transaction fait **rollback** et le checkpoint n'avance pas ; les logs seront retraités proprement au cycle suivant.

### Étape 2 — Algorithme du moteur de détection (`DetectionEngine` & `RegleDetection.evaluer`)
Chaque règle active possède 5 paramètres clés : `critere`, `niveauMinimal`, `seuil`, `fenetreSecondes`, `severiteAlerte`.

L'évaluation dans `RegleDetection.evaluer(List<Log> logs)` fonctionne en **3 passes propres** sans jamais muter la liste d'entrée :
1. **Filtrage unitaire** : conserve chaque log tel que :
   - `log.atteintNiveau(niveauMinimal)` (comparaison d'ordre de sévérité `DEBOGAGE < INFORMATION < AVERTISSEMENT < ERREUR < CRITIQUE`),
   - `log.contient(critere)` (recherche insensible à la casse `Locale.ROOT` dans `message`, `source` et `champsSupplementaires` comme l'IP ou l'utilisateur extraits par regex SSH/sudo).
   - Si le nombre de logs filtrés est `< seuil`, arrêt immédiat (`O(n)`).
2. **Tri chronologique** : copie triée par `horodatage` croissant (`O(k log k)`).
3. **Fenêtre glissante à deux pointeurs (`debut`, `fin`)** (`O(k)`) :
   - Tant que `horodatage[fin] - horodatage[debut] > fenetreSecondes`, `debut` avance.
   - La borne est **inclusive** : un écart exactement égal à `fenetreSecondes` est accepté.
   - Dès que `fin - debut + 1 >= seuil`, la règle déclenche et englobe tous les événements suivants qui tiennent encore dans cette même fenêtre, puis retourne une liste non modifiable (`List.copyOf`).

### Étape 3 — Génération d'alerte et triple déduplication (`AlertService`)
Pour éviter toute tempête d'alertes en SOC, **trois barrières anti-doublons** se complètent :
1. **Mémoire de lot** : `LinkedHashMap` par `idGraylog` pendant la pagination dans `LogIntegrationService`.
2. **Checkpoint persistant** : fenêtre d'IDs déjà traités dans `SW_COLLECTE_CHECKPOINTS`.
3. **Vérification métier SQL** : `alerteRepository.existeAlertePourLog(regle.getId(), log.getIdGraylog())` vérifie en JPQL dans `SW_ALERTES_LOGS_GRAYLOG` qu'aucune alerte n'a déjà utilisé ce log pour cette règle.

Ensuite, `AlertService` résout l'actif concerné via `systemeRepository.trouverParSource(log.getSource())` (comparaison normalisée en minuscules avec `nomHote` ou `adresseIP`). Si le système est reconnu, l'`Alerte` est persistée.

### Étape 4 — Gestion des incidents et modèle domaine riche (`Incident` & `IncidentService`)
- **Escalade automatique** : dans `LogAnalysisService`, si `alerte.getSeverite() == SeveriteAlerte.CRITIQUE` et qu'aucun incident n'y est encore lié (`!incidentRepository.existeParAlerte(...)`), un incident `OUVERT` de priorité `URGENTE` est créé automatiquement.
- **Modèle objet encapsulé (DDD léger)** :
  - Aucune entité n'expose de `setter` public arbitraire.
  - Les mutations passent par des méthodes métier explicites : `incident.assigner(...)`, `incident.changerStatut(...)`, `incident.definirPriorite(...)`, `incident.ajouterCommentaire(...)`, `incident.cloturer(...)`.
  - **Règle d'intégrité Hibernate ("Validate everything, then assign")** : toutes les validations (`requireNonNull`, règles métier, `verifierNonCloture()`) sont exécutées **avant** la première affectation de champ pour qu'une exception ne laisse jamais une entité à moitié modifiée dans le contexte de persistance.
  - **Traçabilité automatique** : chaque transition ajoute un objet `HistoriqueIncident` (`ASSIGNATION`, `CHANGEMENT_STATUT`, `CHANGEMENT_PRIORITE`, `CLOTURE`) persisté par cascade (`CascadeType.PERSIST`), et toute action après `CLOTURE` est bloquée (`IllegalStateException` → HTTP `409 Conflict`).

---

## 4. Architecture de Sécurité (Focus Cybersécurité)

### A. Authentification & Protection des mots de passe
- **Politique stricte** (`PolitiqueMotDePasse`) : 12 à 128 caractères, rejet des chaînes vides ou composées uniquement d'espaces.
- **Hachage cryptographique** (`HachageMotDePasse`) : `Pbkdf2PasswordHash` standard Jakarta Security configuré en `PBKDF2WithHmacSHA256`, **600 000 itérations** (recommandation OWASP), sel aléatoire de 32 octets.
- **Hygiène mémoire** : les mots de passe transitent en `char[]` dans `UserService` et `DonneesInitiales`, puis sont effacés avec `Arrays.fill(motDePasse, '\0')` dans un bloc `finally`. Aucun secret, hachage ou token n'apparaît jamais dans les logs.
- **Verrouillage anti-bruteforce** : dans `UserService.authentifier()`, un mauvais mot de passe **ne lève pas d'exception** (ce qui annulerait la transaction JTA), mais incrémente `tentativesEchec` et retourne `Optional.empty()`. Au **5e échec**, le compte est verrouillé pour **15 minutes** (`verrouilleJusqua`) et le compteur retombe à 0.

### B. Mécanisme JWT + WildFly 42 / Soteria
- Au login (`POST /api/auth/login`), `JwtService` émet un JWT signé en **HMAC-SHA256** (`sub`, `username`, `iat`, `exp` = 8 h).
- Sur chaque requête suivante, `JwtAuthenticationMechanism` (`HttpAuthenticationMechanism`) :
  1. Vérifie la signature HMAC en temps constant (`MessageDigest.isEqual`).
  2. Vérifie l'expiration `exp`.
  3. Recharge l'`Utilisateur` depuis Oracle pour vérifier immédiatement qu'il n'a pas été **désactivé** ou **verrouillé** entre-temps.
  4. Notifie le conteneur via `notifyContainerAboutLogin(new SecureWatchPrincipal(...), permissions)`.
- **Intégration WildFly 42 (`WEB-INF/jboss-web.xml`)** : l'application utilise un domaine de sécurité dédié `securewatch-domain` déclaré dans `undertow` (`integrated-jaspi=false`, permettant à Soteria de créer l'identité dynamiquement depuis Oracle sans `application-users.properties`) et dans `ejb3` (pour l'exécution des timers EJB).

### C. Autorisation RBAC dynamique & protections anti-abus
- **4 rôles préconfigurés** par `DonneesInitiales` :
  - `ADMIN` (22 permissions),
  - `SECURITY_ANALYST` (lecture globale + gestion règles, analyses, alertes, création/mise à jour d'incidents),
  - `INCIDENT_MANAGER` (gestion complète, assignation et clôture des incidents + statistiques),
  - `VIEWER` (consultation seule).
- **Intercepteur `@RequirePermission`** : vérifie les permissions avant chaque appel REST (`401` si non authentifié, `403` si permission manquante).
- **`PermissionCache` réactif** : met en cache les permissions par `utilisateurId` (`ConcurrentHashMap`) et écoute l'événement CDI `@Observes(during = TransactionPhase.AFTER_SUCCESS) PermissionsModifiees` pour n'invalider le cache que si la transaction Oracle a réellement réussi.
- **Garde-fous d'administration dans `UserService`** :
  - Interdiction de désactiver son propre compte ou de modifier ses propres rôles.
  - Interdiction de désactiver ou retirer le rôle `ADMIN` au **dernier administrateur actif**.
  - **Anti-escalade de privilèges** (`verifierPeutAccorder`) : un utilisateur ne peut attribuer un rôle ou une permission que s'il possède lui-même toutes les permissions correspondantes.

---

## 5. Architecture Frontend Angular 22

- **Architecture moderne sans `NgModule`** : composants 100 % standalone, routage lazy-loaded par fonctionnalité (`tableau-de-bord`, `alertes`, `incidents`, `journaux`, `regles`, `systemes`, `profil`, `admin/utilisateurs`, `admin/roles`).
- **Gestion d'état réactive par Signals** :
  - `AuthStore` : session dans `sessionStorage`, réhydratation et revalidation serveur au démarrage (`provideAppInitializer` → `/auth/me` + `/auth/me/permissions`), déconnexion automatique à l'expiration du JWT.
  - `SocCountersStore`, `RefreshStore`, `ThemeStore` (bascule Dark SOC / Light).
- **Double protection UI + Serveur** : les `canMatch` guards (`authGuard`, `permissionGuard`) et la directive structurelle `*swIfPermission` adaptent l'interface aux droits de l'utilisateur, tandis que `@RequirePermission` reste l'autorité de sécurité côté WildFly.
- **Déploiement flexible** : exécutable en serveur de dev (`npm start` sur `:4200` avec `proxy.conf.json`) ou embarqué directement dans le WAR Java via `mvn clean package -Pfrontend` et routé par `FrontendFilter.java`.

---

## 6. Qualité logicielle et couverture de tests

Le projet compte **40 tests automatisés backend** (`mvn test` → `40/40 PASS`) + tests unitaires frontend Vitest + un script de validation E2E réel (`scripts/run-e2e-validation.ps1`) :

| Classe de test | Nb | Ce qu'elle démontre |
|---|---|---|
| `GraylogClientTest` | 9 | Contrat JSON `/api/views/search/sync` Graylog 7.2, Basic Auth, filtre stream, pagination, parsing, erreurs HTTP 400/401/403, timeouts et masquage de secrets |
| `GraylogPipelineIntegrationTest` | 3 | Parcours intégré multi-pages, checkpoint incrémental, alerte `CRITIQUE` → incident `URGENTE`, alerte non critique → 0 incident, rollback du checkpoint si erreur HTTP 500 |
| `RegleDetectionTest` | 4 | Règles inactives, bornes inclusives de la fenêtre glissante, filtrage par niveau et extraction de grappe |
| `AlertAndIncidentServiceTest` | 2 | Résolution système par hostname/IP, déduplication `existeAlertePourLog`, cycle de vie complet d'un incident et verrouillage après clôture |
| `JwtAuthenticationMechanismTest` | 4 | Requête anonyme, JWT invalide/expiré, compte absent/inactif/verrouillé, propagation de `SecureWatchPrincipal` et des permissions |
| `RequirePermissionInterceptorTest` | 3 | Rejet `401` (non authentifié), rejet `403` (permission absente), autorisation accordée |
| `UserServiceTest` | 2 | Verrouillage 15 min après 5 échecs, déverrouillage après expiration, attribution/retrait de rôles et invalidation de `PermissionCache` |
| `SystemeServiceTest` | 2 | Création, normalisation `nomHote`, modification et détection des conflits d'unicité (`409`) |
| `LogResourceTest` | 3 | Validation stricte de la pagination Graylog (`limit` par défaut `50`, borne `1..500`) |
| `RepositoryJpqlComplianceTest` | 3 | Conformité stricte JPQL Hibernate 7.4 (absence de `FETCH JOIN` aliasé invalide) |
| `FrontendFilterTest` | 5 | Routage SPA Angular vs préservation des routes `/api/*` et des assets statiques |

---

## 7. Scénario de démonstration Live (Jour de la soutenance — 5 minutes)

1. **Montrer l'infrastructure active (30 s)** :
   - Graylog 7.2 ouvert sur `http://127.0.0.1:9000` (stream `Ubuntu Security Logs` recevant les vrais logs SSH de `Yasser-VM`).
   - WildFly 42 démarré avec Oracle 19c et le scheduler planifié toutes les 30 secondes.
2. **Connexion & RBAC dans SecureWatch (`http://localhost:4200`) (45 s)** :
   - Se connecter sur l'interface Dark SOC.
   - Montrer brièvement le **Tableau de bord** (KPIs + graphiques) puis **Administration → Rôles** (matrice des 22 permissions).
3. **Montrer la configuration métier (45 s)** :
   - **Systèmes surveillés** : `Yasser-VM` (`yasser-vm`, `LINUX_SERVER`).
   - **Règles de détection** : règle active `Test E2E Critique` (`critere = SECUREWATCH_E2E_TEST`, `>= 1 en 5 min`, sévérité `Critique`).
4. **Simuler un événement de sécurité en direct sur Ubuntu (1 min 30)** :
   ```bash
   logger -p authpriv.notice "SECUREWATCH_E2E_TEST: Intrusion detectee soutenance $(date +%H%M%S)"
   ```
   - Montrer l'arrivée immédiate dans Graylog, puis dans **Journaux Graylog** sur SecureWatch (ouvrir le tiroir d'inspection du log).
   - Cliquer sur **Lancer une analyse** (ou laisser le timer de 30 s s'exécuter).
5. **Montrer la réponse à incident et l'auditabilité (1 min 30)** :
   - Ouvrir la nouvelle **Alerte Critique** créée et montrer le lien vers l'`_id` Graylog et l'**Incident Urgente** généré automatiquement.
   - Dans le **détail de l'incident** : s'assigner l'incident, passer le statut à `EN_COURS`, ajouter un commentaire d'investigation, puis **clôturer** l'incident et montrer la **timeline d'historique** ainsi que le verrouillage des actions après clôture.

---

## 8. Questions fréquentes du jury & réponses synthétiques

- **« Que se passe-t-il si Graylog tombe pendant 10 minutes ? »**
  `GraylogClient` lève une `GraylogException` sur timeout/erreur réseau ; `GraylogPollingScheduler` l'intercepte proprement sans tuer le timer EJB, la transaction annule toute modification et `CollecteCheckpoint` conserve le dernier horodatage valide. Dès que Graylog revient, SecureWatch rattrape automatiquement tous les logs manqués depuis ce curseur.
- **« Que se passe-t-il si un même log est relu deux fois à cause de l'overlap de 5 secondes ? »**
  Il est filtré dès la collecte grâce aux derniers `_id` stockés dans `SW_COLLECTE_CHECKPOINTS`, et même s'il atteignait `AlertService`, la requête `existeAlertePourLog(regleId, idLog)` empêche toute création d'alerte en double.
- **« Si un administrateur retire une permission ou désactive un utilisateur, son JWT de 8 heures reste-t-il utilisable ? »**
  **Non.** À chaque requête HTTP, `JwtAuthenticationMechanism` vérifie en base Oracle que l'utilisateur est toujours `actif` et non verrouillé, et `PermissionCache` est invalidé immédiatement à la fin de la transaction de modification des rôles/permissions. L'effet est donc instantané.
- **« Pourquoi utiliser JPQL dynamique avec `StringBuilder` plutôt que `(:param IS NULL OR ...)` pour les filtres optionnels ? »**
  Avec Oracle 19c et JDBC/Hibernate, passer un paramètre typé `NULL` dans un prédicat `(:p IS NULL OR col = :p)` peut poser des problèmes d'inférence de type SQL. Construire la clause `WHERE` uniquement quand le filtre est présent produit un SQL plus propre et permet à Oracle d'utiliser ses index de manière optimale.
