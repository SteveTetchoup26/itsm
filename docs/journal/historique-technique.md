# Historique technique : I0 et I1

Ce qui a été construit, issue par issue, avec les choix et les incidents à retenir. Ce
fichier complète les PR et les ADR : il sert à reprendre le contexte rapidement. Les
entrées datées du journal (`AAAA-MM-JJ-sujet.md`) restent le récit personnel du
développeur.

- Préparation terminée : cahiers des charges, comptes (Oracle Cloud, GitHub, SonarQube Cloud,
  DuckDNS), poste de travail, ADR 001 à 005 et 012.
- **Incrément en cours : I0 (walking skeleton).** Issues I0-01 à I0-12 créées par
  `scripts/create-i0-issues.sh` (voir le jalon « I0 : walking skeleton »).
- **I0-01 terminée** (PR #25) : `deploy/compose/` démarre Oracle (`gvenzl/oracle-free`,
  2,5 Go, volume nommé, port sur `127.0.0.1`) ; le script d'init crée dans `FREEPDB1`
  `ITSM_OWNER`, `ITSM_APP` et le rôle `ITSM_APP_ROLE`. **Chaque migration Flyway qui crée une
  table accorde ses droits à `ITSM_APP_ROLE`** (pas de `DELETE` sur les tickets ni sur l'audit).
  En I0-08 : tablespace `DATA` au lieu de `USERS` sur Autonomous Database.
- **I0-02 terminée** (PR #26) : `backend/` Spring Boot 4.1.1, Java 25, wrapper Maven 3.9.16.
  - Flyway en `ITSM_OWNER` (table `FLYWAY_SCHEMA_HISTORY`), application en `ITSM_APP` avec
    `CURRENT_SCHEMA = ITSM_OWNER` (init SQL du pool) ; `V1__create_app_info.sql`,
    `R__schema_version_view.sql` (vue `SCHEMA_VERSION`, lecture seule pour le rôle).
  - `GET /api/v1/system/info` (`JdbcClient`, `build-info`) ; readiness inclut `db`, liveness
    non ; Hikari `connection-timeout: 5000` ; seul `health` exposé ; logs JSON ECS.
  - Variables : `ITSM_APP_PASSWORD`, `ITSM_OWNER_PASSWORD` (même `.env` que Compose).
    Lancement : `set -a; source ../deploy/compose/.env; set +a; ./mvnw spring-boot:run`.
  - Spotless + Palantir, `check` lié à `verify`. Pas de JPA ni de Modulith avant I1.
  - Aucun test : `contextLoads` généré supprimé, les tests arrivent en I0-03.
  - À trancher dans l'ADR-008 (I1) : préfixe `/api/v1` explicite (choix actuel) ou factorisé
    (`addPathPrefix`, versionnement natif de Spring Framework 7). Jamais
    `server.servlet.context-path` (déplacerait aussi Actuator).
- **I0-03 terminée** (PR #27) : `SystemInfoService` et `SystemInfoRepository` extraits du
  contrôleur ; tests unitaires `*Test` (surefire, Mockito déclaré en agent `-javaagent`) ;
  tests d'intégration `*IT` (failsafe) avec Testcontainers `testcontainers-oracle-free`, script
  d'init de `deploy/compose` copié dans le conteneur, `@DynamicPropertySource` (pas
  `@ServiceConnection`) ; JaCoCo 0.8.15, un seul `jacoco.exec` pour les deux.
  À faire avec plusieurs `*IT` (I1) : conteneur partagé et configuration de test commune.
- **Issue #28 (I0-13)** : CVE de Tomcat 11.0.24 et Jackson 3.1.5, à régler **avant I0-11**
  (Spring Boot 4.1.2 si publiée, sinon forcer Tomcat 11.0.26 et Jackson 3.1.7).
- `.~lock.*#` ignoré (PR #30).
- **I0-04 terminée** (PR #31) : `frontend/` Angular 22.2.1 (standalone, zoneless, SCSS),
  page d'état `src/app/system/` (`httpResource`), proxy `proxy.conf.json` (`/api/**` vers
  `localhost:8080`), Vitest (`provideHttpClientTesting`), angular-eslint 22.5.0 (règles
  d'accessibilité), Prettier (`.prettierignore`), `.vscode/settings.json` (ESLint depuis
  `frontend/`, validation du HTML). Version `package.json` à aligner à `v0.0.1` (I0-12).
- **I0-05 terminée** (PR #32) : `.github/workflows/ci.yml` (jobs `changes`, `backend`,
  `frontend`, `secrets` Gitleaks, `codeql` Java/TS/Actions, `ci` = seule vérification
  obligatoire, `if: always()`), actions épinglées par SHA, `npm ci --ignore-scripts` ; SonarQube
  Cloud en monorepo (`SteveTetchoup26_itsm-backend` via pom, `SteveTetchoup26_itsm-frontend` via
  `frontend/sonar-project.properties`, secret `SONAR_TOKEN`, sauté sans jeton) ; Dependabot
  (maven, npm, docker-compose ; Spring Boot et Angular en correctifs seulement ; bloc `docker` à
  activer en I0-06) ; ruleset `protect-main` (id 24036177) avec `ci` obligatoire
  (`integration_id` 15368, mode strict) ; `docs/pipeline-ci.md`. Premier run sur `main` vert.
- Suivi de I0-05 terminé : règle `code_scanning` (CodeQL, sévérité haute) dans `protect-main` ;
  protection éprouvée (PR #44 avec un test cassé, fusion refusée) ; Dependabot affiné (PR #46 :
  groupe `github-actions`, `typescript` et wrapper Maven en correctifs seulement) et premières PR
  triées ; Oracle 23.26.3 dans `docker-compose.yml`, `SystemInfoIT` et `backend/README.md`
  ensemble (PR #49 ; l'image est dupliquée, Dependabot ne voit pas le test : **source unique à
  étudier en I0-06**) ; remarque Sonar `java:S5778` corrigée.
- **I0-06 terminée** (PR #61) : `backend/Dockerfile` (compilation sur `$BUILDPLATFORM`, cache
  Maven, couches Spring Boot, `eclipse-temurin:25.0.4.1_1-jre-noble`, uid 10001,
  `MaxRAMPercentage=70`) ; `frontend/Dockerfile` (Node puis `nginx-unprivileged:1.30.6-alpine`, remplacée par `nginx:1.30.7-alpine` officielle rendue non root en novembre,
  uid 101, port **8080**, `apk upgrade`) et `nginx.conf` (repli `index.html`, cache) ; job
  `images` (QEMU, Buildx, Trivy par image épinglée, contrôle CRITICAL corrigeable, publication
  GHCR depuis `main`, cache `gha`) ; bloc `docker` de Dependabot. Spring Boot 4.1.2 (PR #57,
  issue #28 fermée). Images publiées : `ghcr.io/stevetetchoup26/itsm-backend` et
  `itsm-frontend`, étiquette `sha-<court>`, amd64 + arm64 + attestations de provenance,
  **publiques** (accès anonyme vérifié). Lancer en local : réseau `itsm_default`,
  `ITSM_DB_URL=jdbc:oracle:thin:@//oracle:1521/FREEPDB1`. Caddy (I0-10) : `frontend:8080`.
  Dette : image Oracle écrite dans `docker-compose.yml` et `SystemInfoIT`.
- PR Dependabot #51 à #56, #58 (fast-uri) et #62 (JaCoCo 0.8.16) fusionnées ; #59 (undici) et
  #60 (zod) fermées par Dependabot, corrigées par la montée d'Angular. Alertes **vite** (1 haute,
  outillage de développement, absent de l'image) : attendre un correctif de `@angular/build`.
  Fragilité : `dependency:go-offline` du `Dockerfile` télécharge aussi des extensions inutiles
  (502 de Maven Central sur #62) ; à simplifier si cela se reproduit.
- Code métier à partir de I1 (US-01 à US-03) ; I0-07 à I0-12 restent de l'infrastructure.
- **I0-07 en attente de capacité** (issue #18, branche locale `chore/i0-07-oracle-vm`, non
  poussée) : `itsm-vcn` créé (liste de sécurité : 80 et 443 ouverts, 22 limité à l'IP du poste
  `/32`) ; `deploy/vm/cloud-init.yaml` (Docker officiel, `deploy` dans le groupe `docker` sans
  sudo, mises à jour auto avec redémarrage à 04:00 UTC, rotation des journaux Docker),
  `deploy/vm/create-instance.sh` (OCI CLI, ne réessaie que sur « capacity », `MAX_ATTEMPTS`,
  code 75), `docs/runbooks/vm-oracle-cloud.md`. « Out of capacity » à Paris depuis le
  2026-10-29 : **minuteur systemd utilisateur** `itsm-create-vm.timer` (une tentative toutes les
  10 min, 1 OCPU et 6 Go, copie dans `~/.local/lib/itsm-vm/`, notification de bureau si statut
  0 ou erreur). OCI CLI configuré (`~/.oci`, clé d'API de l'utilisateur, à restreindre en I6).
  Restant : vérifications sur la VM, mot de passe console série, IP dans l'ACL de la base.
- **I0-08** (PR #72, issue #19 ouverte pour le critère 3 : connexion depuis la VM) :
  Autonomous Database 26ai `itsm-db` (23.26.4.1), TLS sans wallet avec ACL (**ADR-017**),
  service `itsm_tp`, `deploy/adb/create-itsm-accounts.sql` (profil `ITSM_SERVICE_PROFILE`
  sans expiration, tablespace `DATA`), écarts documentés dans `deploy/adb/README.md`. Backend
  vérifié contre la base en ligne (Flyway `V1` et `R__` appliquées).
- **PR #73** : permissions explicites du jeton (`actions: read` pour CodeQL,
  `pull-requests: read` pour Gitleaks). Le dépôt avait été passé en **privé** (CodeQL refusé) :
  remis en public le 2026-11-07 ; il doit rester public.
- **I0-10** (PR #74, issue #21 ouverte pour DuckDNS et le vrai certificat) :
  `deploy/compose/Caddyfile`, `compose.prod.yml` (Caddy 2.11.9, deux étiquettes d'image,
  64 Mo / 64 Mo / 1 Go, Hikari 10), `.env.prod.example` ; `.gitignore` : `!.env.*.example`.
  Testé en local contre la base en ligne. À faire en I0-11 : contrôle de santé du backend
  (502 au démarrage), choix des deux étiquettes au déploiement.
- **I0-09** (PR #75, issue #20 ouverte pour les critères qui demandent la VM) :
  `deploy/tailscale/policy.hujson` appliquée (grants : `tag:ci` vers `tag:itsm-vm` en
  `tcp:22`, membres vers la VM ; tests) ; identité fédérée OIDC, subject
  `repo:SteveTetchoup26/itsm:environment:production` ; environnement GitHub `production`
  limité à `main`, variables `TS_OAUTH_CLIENT_ID` et `TS_AUDIENCE` ; poste du développeur dans le
  tailnet. Restant : VM avec `tag:itsm-vm`, job SSH de test, fermeture du port 22.
- PR Dependabot #63, #65 à #71 fusionnées (Temurin 25.0.5, Angular 22.2.4 : alertes Vite
  fermées) ; reste une alerte moyenne minimatch (correctif majeur, pas de PR).
- **I0-11** (PR #76, issue #22 ouverte jusqu'au premier déploiement réel) : sur `main`, les deux
  images sont reconstruites dès que l'une change (une version `ITSM_TAG=sha-<commit>`) ;
  contrôles de santé (backend : Bash `/dev/tcp` vers readiness, l'image n'a ni curl ni wget ;
  frontend : wget BusyBox ; Caddy attend `healthy`) ; `deploy/compose/deploy.sh` (pull avant
  tout, `up --wait`, `.env.tag` et `.env.tag.previous`, retour arrière automatique, arrêt du
  backend si rien ne démarre) testé sur 5 scénarios ; job `deploy` désactivé tant que la
  variable `ITSM_DEPLOY_ENABLED` n'est pas `true` (réglages listés dans `docs/pipeline-ci.md`).
  Incident : `ITSM_OWNER` verrouillé (`ORA-28000`) par une boucle de redémarrage avec un mauvais
  mot de passe ; profil passé à `PASSWORD_LOCK_TIME 5/1440` (le profil `DEFAULT` : expiration
  360 jours, 10 échecs, verrou 1 jour).
- **I0-12 préparée** (PR #77) : README (schéma Mermaid, démarrage rapide), versions alignées
  `0.0.1-SNAPSHOT`, `release.yml` (une étiquette `v*.*.*` ajoute la version aux images du
  commit sans reconstruction, crée la release), procédure de livraison dans
  `docs/pipeline-ci.md`. Journal de I0 : à écrire par le développeur (trame donnée).
- **Décisions du 2026-11-07** : I1 démarre malgré I0 bloqué (exception à « un seul incrément
  actif » ; issues #18 à #23 étiquetées `status:blocked`, I0 à finir en priorité dès la VM) ;
  échéances SLA retirées de US-01 et reportées en I3 (module `sla`) ; Keycloak en ligne en
  I1-12 (ADR-011, probablement la seconde Autonomous Database gratuite). Échéance : si pas de
  VM vers le 2026-11-14, rediscuter du plan de repli (VPS, ADR-004).
- **Incrément I1 : issues #78 à #89** (`scripts/create-i1-issues.sh`). Ordre : I1-01 architecture (ADR-006, Spring Modulith
  2.1.2, construit contre Boot 4.1.2, ArchUnit 1.4.2 transitif), I1-02 Keycloak, I1-03 JWT,
  I1-04 conventions d'API (ADR-008), I1-05 référentiels, I1-06 domaine, US-01 à US-03, I1-10 et
  I1-11 frontend, I1-12 bout en bout et `v0.1.0`.
- PR Dependabot #90 à #93 fusionnées le 2026-11-14 (Angular 22.2.5, jsdom 31, login-action 4.8.0).
  VM toujours « Out of capacity » au 2026-11-14 : **plan de repli (VPS, ADR-004) à rediscuter**.
- **I1-01 terminée** (PR #94) : **ADR-006** accepté (monolithe
  modulaire ; hexagonal pour `ticket`, forme allégée pour `referential` et `system` : un paquetage,
  classes non `public` sauf l'API ; **ports dans `domain`**, cahier §4.4 ; API publique d'un module =
  paquetage racine ; FK entre modules permise en base, identifiant seul dans le code). Modules
  `ticket` (4 couches vides), `referential`, `shared`, `system` avec `package-info.java` et
  `@ApplicationModule(allowedDependencies)` ; `ModularityTest` (Spring Modulith 2.1.2, BOM,
  `starter-test` en test, `spring-modulith-api` en compile) ; `HexagonalArchitectureTest` (ArchUnit
  1.4.2, 5 règles). **À faire en I1-06 : retirer `allowEmptyShould(true)`.**
- **I1-02 terminée** (PR #95) : **ADR-007** accepté ; Keycloak
  26.8.2 dans `deploy/compose` (`start-dev --import-realm`, **sans volume**, 768 Mo, port
  `127.0.0.1:8081`, santé par `/dev/tcp` sur le port 9000) ; realm **`nordal`**
  (`keycloak/realm/nordal-realm.json`) : rôles `USER`, `TECHNICIAN`, `MANAGER`, `ADMIN` ; client
  public `itsm-frontend` (PKCE `S256` exigé, redirection `http://localhost:4200/*`) ; jeton de
  5 min, audience `itsm-backend`, rôles dans `realm_access.roles` ; personas `sophie`, `karim`,
  `julie`, `marc` ; variables `KEYCLOAK_ADMIN_PASSWORD` et `ITSM_TEST_USER_PASSWORD` dans `.env`
  (générées, jamais affichées). Issuer local : `http://localhost:8081/realms/nordal`.
- **I1-03 terminée** (PR #105 ; CSRF actif sauf requêtes Bearer, S4502 accepté dans Sonar) : serveur de ressources (`starter-security-oauth2-resource-server`),
  module `security` (`SecurityConfiguration` fermée par défaut, publics : `/actuator/health/**`,
  `GET /api/v1/system/info` ; stateless ; CSRF désactivé), `KeycloakRealmRoleConverter`
  (`realm_access.roles` vers `ROLE_*`, rôles inconnus ignorés), port **`shared.CurrentUserProvider`**
  + `CurrentUser` + `Role` (Java pur), `JwtCurrentUserProvider`, `GET /api/v1/me` ; variables
  `ITSM_OIDC_ISSUER`, `ITSM_OIDC_JWKS` ; **ids des personas fixés** dans le realm
  (`00000000-0000-4000-8000-00000000000N`) ; `JwtAuthenticationTest` (`@WebMvcTest`, JWKS servi par
  `HttpServer` du JDK, jetons signés par Nimbus). À faire en I1-12 : `ITSM_OIDC_ISSUER` en production.
- **I1-04 terminée** (PR #119) : **ADR-008** accepté ; module `web`
  (`ApiExceptionHandler` : Problem Details pour toute erreur, `code` stable, `errors` pour la
  validation ; 401/403 de Spring Security routés vers lui) ; springdoc **3.2.0** (3.2.1 = Boot 4.2) ;
  `api/openapi.json` réécrit par `OpenApiContractTest` (sans base) ; CI : contrat commité + oasdiff
  (image épinglée, pas l'action) ; champs de réponse toujours présents = `requiredMode = REQUIRED` ;
  `MeResponse` ; Swagger UI si `ITSM_API_DOCS_ENABLED=true` (local) ; `api/bruno/` ;
  `scripts/dev-token.sh <persona>`.
- **I1-05** (issue #82) : `V2__create_referential.sql` (`SUPPORT_GROUP`, `CATEGORY` à deux
  niveaux par `PARENT_ID` ; `ID` identité + `CODE` stable vérifié par `REGEXP_LIKE` ; `ACTIVE
  BOOLEAN` natif 23ai ; groupe obligatoire sur une racine par `CK_`, hérité sinon ; index sur
  chaque clé étrangère ; données §5.2 et §8.6 insérées par `INSERT ... SELECT FROM (VALUES ...)`
  et jointure sur le `CODE` ; `GRANT SELECT` seul). La profondeur de l'arbre n'est pas vérifiable
  par contrainte : règle du domaine en I3. `GET /api/v1/categories` (`JdbcClient`, une requête,
  `NLSSORT` français, sous-catégories masquées si la racine est inactive). Tests d'intégration :
  `OracleIntegrationTest` (conteneur et contexte Spring partagés, `ownerJdbcClient()`),
  `CategoryIT`. Limite connue : les tests de désactivation modifient les données de référence
  partagées et les remettent en état dans un `finally` (à revoir si les tests passent en
  parallèle). Reportés : codes de résolution, membres et managers des groupes (RG-18).
- **I1-06** (issue #83) : domaine du ticket en Java pur (`ticket.domain`) : agrégat `Ticket`
  (entité, égalité par la référence, ouverture par `Ticket.open`), `Priority.of` écrite comme la
  matrice du §8.3 (`switch` exhaustifs, 9 cas en `@CsvSource`), objets valeur `record` validés à la
  construction (longueurs en points de code), `InvalidValueException` avec le champ, port
  `TicketReferenceGenerator` (l'adaptateur et le choix séquence ou table de compteurs : US-01).
  Année de la référence calculée à Paris (interprétation : le cahier ne le précise pas).
  `allowEmptyShould` retiré des règles `domain` et `shared` ; il reste sur `application` et
  `adapter` jusqu'à US-01. Tests vus rouges (types vides) avant le code.
- **US-01, backend** (issue #84) : `V3__create_ticket.sql` (`TICKET` : `PRIORITY` colonne
  **virtuelle** calculée par Oracle, `DESCRIPTION` en `CLOB` car `MAX_STRING_SIZE = STANDARD`,
  `VERSION` pour RG-15, contraintes `CK_` en défense en profondeur ; `TICKET_REFERENCE_COUNTER` :
  une ligne par type et par année, incrémentée dans la transaction de création, donc sans trou
  ni réutilisation, au prix de créations sérialisées par type). JPA (`ddl-auto=validate`,
  `TicketEntity` distincte du domaine, conversion à la main plutôt que MapStruct pour une seule
  entité) ; `CounterTicketReferenceGenerator` (`Propagation.MANDATORY` ; s'appuie sur l'atomicité
  par instruction d'Oracle). `OpenTicketService` (droit d'agir pour un tiers §11, `Clock` injecté) ;
  port `CategoryRouting` implémenté par l'API publique `referential.CategoryDirectory`. **Décision
  du 2026-12-14 : un ticket va dans une sous-catégorie**, jamais une racine. `POST
  /api/v1/tickets` (201, `@ResponseStatus` pour le contrat) ; `InvalidValueException` et
  `OperationNotAllowedException` déplacées dans `shared`, traduites en 400 et 403. **CSRF ignoré
  aussi sans cookie** (décision du 2026-12-14 : 401 au lieu de 403 sans jeton). Tests :
  `TicketSchemaIT`, `TicketPersistenceIT` (10 créations simultanées, priorité Oracle = domaine),
  `OpenTicketServiceTest` (faux écrits à la main), `TicketApiIT`. Plus aucun `allowEmptyShould`.
- **US-01, idempotence** (ADR-008, règle 14) : `V4__ticket_idempotency_key.sql` (clé et empreinte
  SHA-256 de la requête dans `TICKET`, écrites dans la même transaction que le ticket ; index unique
  **sur expression** `(CASE WHEN IDEMPOTENCY_KEY IS NOT NULL THEN CREATED_BY END, IDEMPOTENCY_KEY)`,
  car un `UNIQUE (CREATED_BY, IDEMPOTENCY_KEY)` refuserait deux tickets sans clé du même
  utilisateur : vérifié sur Oracle 26ai). Une clé est propre à son créateur. Rejeu : même 201,
  `Idempotent-Replayed: true` ; autre contenu : 422 `IDEMPOTENCY_KEY_REUSED`. Empreinte calculée
  sur la requête normalisée par le domaine, champs préfixés par leur longueur. Course entre requêtes
  simultanées : la seconde bute sur l'index, sa transaction JPA est perdue (`DuplicateIdempotencyKeyException`),
  le service recommence dans une nouvelle transaction (`TransactionOperations` au lieu de
  `@Transactional`) et renvoie le premier ticket. `Ticket.restore` pour relire un ticket.
- **US-02, backend** (issue #85) : `GET /api/v1/tickets` (mes tickets, demandeur ou créateur,
  RG-12 ; `status`, `sort=createdAt,asc|desc`, `page`, `size` ≤ 100 ; réponse de l'ADR-008).
  Lecture en SQL (`JdbcTicketSearch`, port `TicketSearch`, `TicketSummary`) plutôt que JPA : pas
  d'agrégat chargé, requête exacte connue. Tri complété par `ID` (pagination stable). **Plan
  vérifié par un test** (`TicketListPlanIT` : 5 000 tickets, `DBMS_STATS`, `EXPLAIN PLAN` sur la
  requête de l'adaptateur) : le `OR` est servi par les deux index simples de `V3` combinés en
  `BITMAP OR`, puis trié. Une migration `V5` ajoutant `CREATED_AT` aux index a été écrite puis
  **retirée avant fusion** : le plan a montré qu'elle n'évitait pas le tri (le `BITMAP OR` perd
  l'ordre des index) et coûtait plus cher. Noms de variables liées sans mot réservé Oracle
  (`:size` et `:offset` donnent `ORA-01745` quand le texte est envoyé tel quel).
- **US-03, backend** (issue #86) : `V5__create_ticket_event.sql` (historique `TICKET_EVENT`,
  `DETAILS` au **type JSON natif** d'Oracle 23ai, `GRANT SELECT, INSERT` seul pour RG-09, index
  `(TICKET_ID, OCCURRED_AT, ID)` lu dans l'ordre car une seule condition, rattrapage de
  l'événement `CREATED` des tickets existants avec `JSON_OBJECT`). L'événement naît dans
  l'agrégat (`Ticket.open` → `newEvents()`), le dépôt l'écrit en SQL dans la transaction du
  ticket (JPA partage sa connexion). Visibilité RG-12 dans le domaine (`isVisibleTo`) ; un
  ticket invisible, inconnu ou une référence mal formée donnent le même 404
  (`ResourceNotFoundException` dans `shared`). `GET /api/v1/tickets/{reference}` renvoie le
  ticket et l'historique public. Les nettoyages de tests suppriment l'historique avant les tickets.
- **I1-10, frontend** (issue #87) : connexion OIDC (`angular-auth-oidc-client` 22, Authorization
  Code avec PKCE), garde `autoLoginPartialRoutesGuard` sur une route parente (toute page ajoutée
  est protégée), intercepteur limité à `/api/`, déconnexion de Keycloak, nom et rôles par
  `GET /api/v1/me`. Renouvellement par jeton de rafraîchissement 30 s avant l'expiration ; en cas
  d'échec, bandeau « session expirée ». Adresse de Keycloak lue dans `/config.json` (une image
  pour tous les environnements), jamais mise en cache sans revalidation par Nginx. Deux trous de
  la bibliothèque comblés : Keycloak arrêté donnait une page blanche, et un refus renvoyait vers
  une route inexistante ; les deux mènent à « Connexion impossible ». Angular Material, thème
  généré depuis `#2F5D8A`, contenu centré (1 280 px, ou 800 px pour les textes). Piège de test :
  l'intercepteur ignore tout tant que la configuration n'est pas chargée, donc les cas « jeton
  jamais envoyé » passaient à vide ; le test passe maintenant par `checkAuth`. **Reste à faire
  avant la mise en ligne** : `Content-Security-Policy` (§17), rotation des jetons de
  rafraîchissement dans Keycloak (`revokeRefreshToken`), `config.json` de production.
- **I1-11, frontend** (issue #88) : écrans de US-01 à US-03 et accueil (§14). Liste : filtre,
  tri et page dans l'adresse, liés aux `input()` par `withComponentInputBinding`, valeurs
  inattendues ignorées ; tableau sur ordinateur, cartes sous 600 px. Création en **Signal
  Forms** (stables en Angular 22) : radios natives en cartes, `mat-select` et `matInput` liés par
  `[formField]`, refus `VALIDATION_FAILED` du backend placés sous le bon champ en français.
  **Piège trouvé par un test** : une erreur rendue au niveau du formulaire le laisse invalide
  jusqu'à la modification d'un champ, ce qui empêchait de renvoyer les mêmes réponses après une
  coupure réseau ; l'échec d'envoi est donc un signal à part. `Idempotency-Key` gardée tant que le
  contenu est identique (vérifié dans Chrome : coupure, nouvel envoi, même clé, un seul ticket).
  Priorité estimée : troisième copie de la matrice §8.3, testée sur ses 9 cas. Détail : « Vous »
  ou « Une autre personne » faute de noms dans l'API (annuaire en I2). Locale `fr`.
- **I1-12, tests de bout en bout** (issue #89, critère 3) : projet `e2e/` (Playwright 1.66,
  `@axe-core/playwright`, TypeScript 6 comme le frontend). Un seul parcours, celui de la
  démonstration de I1 : Sophie se connecte, crée l'incident du scénario de US-01 (« Poste de
  travail », moi seul, bloqué : P3, `NEW`), le retrouve dans ses tickets, se déconnecte ; axe-core
  sur chaque écran. Éléments trouvés par rôle et nom, données créées par le test (titre unique).
  Pile `compose.e2e.yml` : Oracle et Keycloak de `docker-compose.yml`, Caddy, backend et frontend
  par `extends` de `compose.prod.yml` (routage et contrôles de santé de production testés), base
  sans volume. Job `e2e` du pipeline : images construites depuis le cache du job `images`,
  mots de passe tirés au hasard et masqués, pile démarrée pendant l'installation du navigateur,
  rapport, traces et journaux joints en cas d'échec. Vérifié sur le poste : pile `healthy` en
  38 s, parcours en 5 s ; le test échoue si l'historique du détail change. Restent : ADR-011,
  Keycloak en ligne et `v0.1.0`, qui dépendent de la VM.
- **I1-12, Keycloak de production** (issue #89, critère 2 préparé sans la VM) : ADR-011 accepté
  (PR #151). Image `itsm-keycloak` (`deploy/keycloak/`) : pilote `ojdbc17` et `orai18n`
  23.26.3.0.0 depuis Maven Central, empreinte SHA-256 vérifiée à la construction, `kc.sh build`.
  Compte `KEYCLOAK` (`02-create-keycloak-account.sh`, facultatif ; `deploy/adb/
  create-keycloak-account.sql`) : `CREATE SESSION` et `CREATE TABLE` suffisent (101 tables, 289
  index, 39 LOB créés par Keycloak). Vérifié en mode production contre l'Oracle local
  (`compose.keycloak-oracle.yml`) : schéma créé en 73 s, parcours Playwright de Sophie vert,
  4 sessions pour Keycloak.
