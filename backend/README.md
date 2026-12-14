# Backend (Spring Boot)

Application backend de la plateforme ITSM : Java 25, Spring Boot 4.1, Maven 3.9 (wrapper).

## Prérequis

- Java 25 (Temurin).
- La base Oracle locale démarrée : voir [deploy/compose](../deploy/compose/README.md).

## Lancer l'application

En ligne de commande, depuis `backend/` :

```bash
set -a; source ../deploy/compose/.env; set +a   # exporte les mots de passe
./mvnw spring-boot:run
```

Dans IntelliJ IDEA :

1. Ouvrir la racine du dépôt ; SDK du projet : Java 25.
2. `Settings > Build Tools > Maven` : *Maven home path* = **Use Maven wrapper** ;
   *Runner* : cocher **Delegate IDE build/run actions to Maven** (sans cela, la version
   affichée vaut `unknown` ou `@project.version@`).
3. Configuration de lancement Spring Boot `fr.nordal.itsm.ItsmApplication`, avec les variables
   d'environnement de `deploy/compose/.env`. Ne pas cocher « Store as project file » : le
   dossier `.run/` n'est pas ignoré par Git.

## Configuration

Toute la configuration passe par des variables d'environnement ; aucun secret dans le code.

| Variable | Défaut | Rôle |
|---|---|---|
| `ITSM_DB_URL` | `jdbc:oracle:thin:@//localhost:1521/FREEPDB1` | URL JDBC de la base |
| `ITSM_APP_USER` | `ITSM_APP` | Compte de l'application (lecture et écriture des données) |
| `ITSM_APP_PASSWORD` | aucun, obligatoire | Mot de passe de `ITSM_APP` |
| `ITSM_OWNER_USER` | `ITSM_OWNER` | Propriétaire du schéma, utilisé par Flyway au démarrage |
| `ITSM_OWNER_PASSWORD` | aucun, obligatoire | Mot de passe de `ITSM_OWNER` |

Une erreur `ORA-01017` au démarrage signifie le plus souvent que les variables ne sont pas
chargées : Spring envoie alors le texte `${ITSM_OWNER_PASSWORD}` comme mot de passe.

## Points d'accès

| URL | Rôle |
|---|---|
| `GET /api/v1/system/info` | Nom et version de l'application, version du schéma, état de la base (public) |
| `GET /api/v1/me` | Utilisateur du jeton : identifiant, nom, e-mail, rôles |
| `POST /api/v1/tickets` | Ouvre un ticket (US-01) : 201 avec le ticket (référence, priorité calculée, groupe déduit de la sous-catégorie) ; 400 `VALIDATION_FAILED` si une réponse manque ou enfreint une règle ; 403 pour un tiers sans être technicien ou manager. En-tête facultatif `Idempotency-Key` : un rejeu renvoie le même 201 et le premier ticket (`Idempotent-Replayed: true`), la même clé avec un autre contenu donne 422 `IDEMPOTENCY_KEY_REUSED` |
| `GET /api/v1/tickets` | Mes tickets, comme demandeur ou créateur (US-02, RG-12) : `status=NEW,ASSIGNED`, `sort=createdAt,desc` (défaut) ou `createdAt,asc`, `page` (dès 0), `size` (1 à 100, 20 par défaut) ; réponse `{content, page, size, totalElements}` |
| `GET /api/v1/tickets/{reference}` | Détail d'un ticket et son historique public, du plus ancien au plus récent (US-03) ; 404 si le ticket n'existe pas **ou** si l'appelant n'en est ni le demandeur ni le créateur (RG-12 : son existence n'est pas révélée) |
| `GET /api/v1/categories` | Arbre des catégories actives (deux niveaux, ordre alphabétique français), chacune avec le groupe de support qui reçoit ses tickets |
| `GET /actuator/health/liveness` | L'application est vivante (ne vérifie pas la base) |
| `GET /actuator/health/readiness` | L'application est prête : inclut la base (503 si elle est indisponible) |

Aucun autre point Actuator n'est exposé.

## Conventions d'API et contrat OpenAPI

Règles complètes dans l'[ADR-008](../docs/adr/0008-conventions-api.md) : préfixe `/api/v1` écrit
dans chaque contrôleur, actions métier explicites, erreurs au format Problem Details.

- **Erreurs** (module `web`, `ApiExceptionHandler`) : toute erreur, y compris les 401 et 403 de
  Spring Security, renvoie `application/problem+json` avec un `code` stable (`VALIDATION_FAILED`,
  `NOT_FOUND`, `UNAUTHORIZED`…) et, pour la validation, la liste `errors` (`field`, `code` de la
  contrainte, `message`). Une erreur inattendue renvoie 500 `INTERNAL_ERROR` sans aucun détail
  technique : la cause est dans les journaux.
- **Validation** : Bean Validation (`@Valid`) sur les objets de requête, pour la forme ; les règles
  métier restent dans le domaine.
- **Contrat** : `../api/openapi.json`, généré par springdoc et **réécrit par
  `OpenApiContractTest`** à chaque `./mvnw test`. Toute modification de l'API modifie ce fichier :
  le commiter avec le code (la CI échoue sinon). La CI refuse aussi un changement incompatible par
  rapport à `main` (route ou champ de réponse retiré…). Un champ toujours présent dans une réponse
  est déclaré `requiredMode = REQUIRED` : sans cela, son retrait ne serait pas détecté.
- **Documentation interactive** (Swagger UI), désactivée par défaut (production) :

```bash
ITSM_API_DOCS_ENABLED=true ./mvnw spring-boot:run   # avec les variables de ../deploy/compose/.env
xdg-open http://localhost:8080/swagger-ui/index.html
```

Bouton *Authorize* : coller un jeton obtenu avec `../scripts/dev-token.sh <persona>`.

## Migrations Flyway

Fichiers dans `src/main/resources/db/migration/`, appliqués au démarrage avec `ITSM_OWNER`
(ADR-005) :

- `V<n>__<description>.sql` : jamais modifiée après fusion dans `main` ; toute correction
  passe par une nouvelle migration.
- `R__<description>.sql` : vues et PL/SQL, réappliquées quand leur contenu change.
- Chaque migration qui crée une table accorde à `ITSM_APP_ROLE` **uniquement** les droits
  nécessaires (par exemple, jamais `DELETE` sur les tickets).

| Migration | Contenu |
|---|---|
| `V1__create_app_info.sql` | Table technique du squelette (I0) |
| `V2__create_referential.sql` | `SUPPORT_GROUP` et `CATEGORY` (deux niveaux) et leurs données initiales (cahier fonctionnel §5.2 et §8.6) ; lecture seule pour l'application, jamais de suppression (RG-17) |
| `R__schema_version_view.sql` | Vue `SCHEMA_VERSION` |

Les référentiels ont un `ID` généré (clés étrangères) et un `CODE` stable en anglais (données
initiales, tests). Une sous-catégorie sans groupe propre prend celui de sa racine.

L'application lit les tables sans préfixe : chaque connexion du pool exécute
`ALTER SESSION SET CURRENT_SCHEMA = ITSM_OWNER`.

## Logs

Format JSON (Elastic Common Schema) sur la sortie standard, une ligne par événement. Pour les
lire en local :

```bash
./mvnw spring-boot:run | jq -R -r 'fromjson? | "\(.log.level)\t\(.message)"'
```

## Architecture

Monolithe modulaire, architecture hexagonale dans les modules qui portent des règles métier
([ADR-006](../docs/adr/0006-monolithe-modulaire-hexagonal.md)). Un module est un sous-paquetage
direct de `fr.nordal.itsm` ; son `package-info.java` décrit son rôle et déclare les modules
dont il a le droit de dépendre.

| Module | Forme | Dépendances permises |
|---|---|---|
| `ticket` | hexagonale : `domain`, `application`, `adapter.in`, `adapter.out` | `referential`, `shared` |
| `referential` | allégée : un paquetage, classes non `public` sauf l'API | `shared` |
| `system` | allégée | aucune |
| `shared` | types techniques communs, Java pur | aucune |

Deux tests unitaires font échouer le build si ces règles sont violées :

- `ModularityTest` (Spring Modulith) : aucun module n'utilise les sous-paquetages d'un autre,
  ni un module qu'il n'a pas déclaré ; aucun cycle.
- `HexagonalArchitectureTest` (ArchUnit) : `domain` et `shared` ne dépendent d'aucun framework ;
  les dépendances pointent vers l'intérieur (`adapter` vers `application` vers `domain`). Les
  règles sur `application` et `adapter` tolèrent encore des couches vides (`allowEmptyShould`),
  jusqu'à leurs premières classes en US-01.

### Ouverture d'un ticket (US-01), de l'extérieur vers l'intérieur

1. `adapter.in.web.TicketController` : `POST /api/v1/tickets`, présence des réponses
   (`@Valid`), utilisateur courant.
2. `application.OpenTicketService` (`@Transactional`) : droit d'agir pour un tiers (§11), groupe de
   la sous-catégorie (port `CategoryRouting`), heure (`Clock`), puis `Ticket.open` et
   `TicketRepository.add`.
3. `adapter.out.referential` : le routage par l'API publique du module `referential`
   (`CategoryDirectory`) ; `adapter.out.persistence` : JPA (`TicketEntity`, distincte du domaine)
   et les références par la table `TICKET_REFERENCE_COUNTER` (sans trou, par type et par année).

### Domaine du ticket (`ticket.domain`)

Java pur, testé sans Spring ni base (`*Test`, quelques millisecondes) :

- `Ticket` : l'agrégat, une **entité** (identifiée par sa référence, constructeur privé). On
  l'ouvre par `Ticket.open(...)` : statut `NEW`, demandeur égal au créateur par défaut,
  priorité calculée par `Priority.of(impact, urgency)` (matrice du §8.3, RG-01), jamais stockée à part.
- Objets valeur (`record`, immuables, validés à la construction) : `Title` (5 à 120 caractères),
  `Description` (5 000 au plus), `TicketReference` (`INC-2026-000123`), `UserId`, `CategoryId`.
  Les longueurs comptent des caractères (points de code), comme Oracle en `VARCHAR2(... CHAR)`.
  Une valeur refusée lève `InvalidValueException`, qui porte le nom du champ.
- Port `TicketReferenceGenerator` : le numéro suivant d'un type pour une année (RG-11),
  implémenté par un adaptateur en US-01. L'année est celle de Paris (`Ticket.BUSINESS_ZONE`).

## Sécurité

Le backend est un serveur de ressources OAuth2 ([ADR-007](../docs/adr/0007-identite-keycloak.md)) :
chaque requête porte un jeton d'accès JWT émis par Keycloak (`Authorization: Bearer …`).

- **Fermé par défaut** : tout exige un jeton, sauf `/actuator/health/**` et
  `GET /api/v1/system/info` (sondes et tests de fumée). Sans jeton valide : 401.
- **Contrôles** : signature (clé publique de Keycloak, téléchargée à la première requête et non
  au démarrage), émetteur (`iss`), audience (`itsm-backend`), expiration. Aucun appel à Keycloak
  par requête ; pas de session HTTP.
- **Rôles** : `realm_access.roles` du jeton, convertis en autorités `ROLE_USER`, `ROLE_TECHNICIAN`…
  Les rôles propres à Keycloak (`offline_access`…) sont ignorés.
- **CSRF** : actif, sauf pour les requêtes qui portent un jeton `Bearer` (ajouté par notre code,
  jamais par le navigateur) ou qui n'ont aucun cookie (rien qu'une attaque CSRF puisse
  exploiter ; le client reçoit alors 401 et non 403).
- **Utilisateur courant** : les modules métier utilisent le port `shared.CurrentUserProvider`,
  jamais Spring Security (module `security`). `GET /api/v1/me` renvoie l'utilisateur du jeton.

| Variable | Défaut | Rôle |
|---|---|---|
| `ITSM_OIDC_ISSUER` | `http://localhost:8081/realms/nordal` | Émetteur attendu dans le jeton |
| `ITSM_OIDC_JWKS` | `<issuer>/protocol/openid-connect/certs` | Adresse des clés publiques, si Keycloak est joint par une autre adresse que l'émetteur (réseau de conteneurs) |

Essayer en local (Keycloak démarré, voir `deploy/compose/README.md`) : se connecter avec un
persona dans le frontend (I1-10), ou appeler `/api/v1/me` avec un jeton obtenu par le flux du
navigateur. Le client `itsm-frontend` n'accepte ni le flux par mot de passe ni l'absence de PKCE.

Tests : `JwtAuthenticationTest` vérifie la vraie chaîne de sécurité sans Keycloak (le test
publie sa propre clé publique et signe ses jetons, valides ou piégés) ;
`KeycloakRealmRoleConverterTest` vérifie la lecture des rôles.

## Tests

| Type | Nom des classes | Lancé par | Besoin |
|---|---|---|---|
| Unitaires | `*Test` | `./mvnw test` (surefire) | rien : ni Spring, ni base, ni Docker |
| Intégration | `*IT` | `./mvnw verify` (failsafe, après `package`) | Docker |

- Les tests d'intégration héritent de `OracleIntegrationTest` : un Oracle jetable démarré
  **une seule fois** pour toute l'exécution (même image qu'en local, lue dans
  `deploy/compose/docker-compose.yml`, seul endroit où sa version est écrite), avec le script
  d'initialisation de `deploy/compose/oracle/initdb/` : mêmes comptes `ITSM_OWNER` et
  `ITSM_APP` que les autres environnements. La base locale n'a pas besoin de tourner, et
  aucune variable d'environnement n'est nécessaire.
- Une sous-classe ne change pas la configuration (ni propriété, ni `@MockitoBean`) : Spring
  réutilise alors le même contexte, et l'application ne démarre qu'une fois.
- La base est partagée par tous les tests d'intégration : un test qui modifie des données (avec
  `ownerJdbcClient()`, le compte de l'application ne pouvant que lire) les remet en état.
- La connexion passe par `@DynamicPropertySource` (et non `@ServiceConnection`), pour que le
  reste de `application.yaml` s'applique tel quel.
- Mockito est déclaré comme agent Java pour surefire et failsafe (`-javaagent` dans `argLine`) :
  le chargement dynamique d'agents sera interdit par les prochains JDK.

Couverture (JaCoCo) des tests unitaires et d'intégration réunis, générée par `./mvnw verify` :

```bash
xdg-open target/site/jacoco/index.html   # rapport HTML ; jacoco.xml est destiné à SonarQube Cloud
```

La couverture indique ce qui n'est **jamais** exécuté par les tests ; une ligne couverte n'est
pas forcément vérifiée par une assertion.

## Image Docker

`Dockerfile` multi-étapes : compilation avec le JDK sur l'architecture de la machine, puis image
d'exécution `eclipse-temurin` (JRE seul), utilisateur non root `10001`, `.jar` découpé en couches
Spring Boot (seule la couche du code change d'une version à l'autre), tas limité à 70 % de la
mémoire du conteneur (`-XX:MaxRAMPercentage=70`). Le pipeline la construit pour `amd64` et `arm64`
et la publie sur `ghcr.io/stevetetchoup26/itsm-backend` depuis `main` (voir
[le pipeline](../docs/pipeline-ci.md)).

Construire et lancer en local, contre la base de `deploy/compose` (réseau Docker `itsm_default`) :

```bash
docker buildx build --load -t itsm-backend:local .
docker run --rm --network itsm_default -p 127.0.0.1:8081:8080 --memory 768m \
  --env-file ../deploy/compose/.env \
  -e ITSM_DB_URL='jdbc:oracle:thin:@//oracle:1521/FREEPDB1' itsm-backend:local
```

Dans un conteneur, `localhost` désigne le conteneur lui-même : la base est jointe par son nom de
service, `oracle`.

## Formatage

Spotless avec palantir-java-format ; `./mvnw verify` échoue si le code n'est pas formaté.

```bash
./mvnw spotless:apply   # formate (avant chaque commit)
./mvnw verify           # compile, teste et vérifie le formatage (ce que fait la CI)
```
