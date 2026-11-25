# ADR-008 : Conventions d'API : actions métier explicites, Problem Details, contrat OpenAPI

- **Statut** : Accepté
- **Date** : 2026-11-25
- **Incrément** : I1

## Contexte

Le premier point d'accès métier arrive avec US-01 (créer un ticket). D'autres suivront dans
chaque incrément, consommés par le frontend Angular, puis par des outils (Bruno, Playwright).
Sans règles écrites avant, chaque contrôleur inventerait sa forme d'URL, sa façon de valider
et son format d'erreur, et le frontend devrait gérer autant de cas.

Contraintes :

- le cahier technique (§14.3) fixe déjà l'essentiel : préfixe `/api/v1`, ressources au pluriel,
  actions métier explicites, pas de `DELETE` sur les tickets (RG-10), pagination, dates ISO 8601
  en UTC, Problem Details (RFC 9457) avec un code métier ;
- les messages d'erreur de l'API sont en anglais (convention du projet), l'interface est en
  français ;
- une erreur ne doit jamais exposer de détail technique (trace, nom de classe, requête SQL) ;
- le contrat de l'API doit être vérifiable : une modification incompatible doit se voir dans la
  PR qui la provoque, pas chez le client qui casse.

## Options étudiées

### Statut d'un ticket : `PATCH` générique ou actions métier

- `PATCH /tickets/{id}` avec `{"status": "RESOLVED"}` : une seule route, mais toutes les règles
  de transition et toutes les validations se mélangent dans un même point d'accès ; les droits
  dépendent du contenu de la requête.
- **Actions métier explicites** (`POST /tickets/{id}/resolution`, `.../assignment`,
  `.../cancellation`) : une route par intention, chacune avec ses champs, sa validation et ses
  droits ; le contrat dit ce que l'on peut faire, pas seulement ce que l'on peut modifier.

### Préfixe `/api/v1` : écrit dans chaque contrôleur ou factorisé

- Factorisé (`addPathPrefix`, ou le versionnement d'API de Spring Framework 7) : une ligne de
  moins par contrôleur, mais l'URL réelle n'apparaît plus dans le code ; une recherche sur
  `/api/v1/tickets` ne trouve rien.
- **Écrit dans chaque contrôleur** (`@RequestMapping("/api/v1/tickets")`) : l'URL se lit et se
  cherche telle qu'elle est appelée ; une future `v2` peut cohabiter contrôleur par contrôleur.
  `server.servlet.context-path` est exclu : il déplacerait aussi Actuator.

### Format d'erreur

- Format maison : à documenter et à maintenir par nous, inconnu des bibliothèques.
- **Problem Details (RFC 9457)**, `application/problem+json` : standard, pris en charge par
  Spring (`ProblemDetail`) ; extensible par des propriétés supplémentaires.

### Contrat OpenAPI : écrit à la main ou généré

- Écrit à la main (*contract first*) : le contrat précède le code, mais deux sources de vérité
  qui divergent tôt ou tard pour une équipe d'une personne.
- **Généré à partir du code** (springdoc), puis **versionné** dans `api/openapi.json` et
  **comparé** à chaque PR : une seule source de vérité, et toute évolution du contrat apparaît
  dans la revue.

## Décision

### URL et ressources

1. Préfixe **`/api/v1` écrit dans chaque contrôleur**. Une évolution incompatible crée `/api/v2`.
2. Ressources au pluriel (`/tickets`, `/tickets/{reference}/comments`).
3. **Actions métier explicites** pour les transitions, en `POST` sur une sous-ressource nommée
   par un nom (`/resolution`, `/assignment`, `/cancellation`). Aucun `DELETE` sur les tickets.
4. Pagination : paramètres `page` (à partir de 0) et `size` (100 au plus) ; réponse
   `{content, page, size, totalElements}`. Filtres et tri : paramètres nommés
   (`status=NEW,ASSIGNED`, `sort=createdAt,desc`).
5. Dates en ISO 8601, en UTC (`2026-09-24T07:10:00Z`) ; la conversion en heure de Paris se fait à
   l'affichage.

### Erreurs

6. **Toute** erreur, y compris 401 et 403 émis par Spring Security et 404 d'une route inconnue,
   renvoie `application/problem+json` :

   | Champ | Contenu |
   |---|---|
   | `type` | URI propre à l'erreur, `https://itsm-nordal.duckdns.org/errors/<code-en-minuscules>` |
   | `title` | Libellé court et fixe de l'erreur (anglais) |
   | `status` | Code HTTP |
   | `detail` | Explication pour un développeur (anglais), peut contenir des valeurs |
   | `instance` | Chemin de la requête |
   | `code` | **Code métier stable** (`VALIDATION_FAILED`, `INVALID_STATUS_TRANSITION`…) : le seul champ sur lequel un client prend une décision |
   | `errors` | Validation seulement : liste `{field, code, message}` |

7. Le `code` est un **contrat** : jamais renommé ni réutilisé pour une autre signification. Le
   frontend associe à chaque code son message en français ; il ne lit jamais `detail`.
8. Une erreur inattendue renvoie 500, `code` `INTERNAL_ERROR`, un `detail` générique, et rien
   de l'exception : la trace va dans les journaux, pas dans la réponse.
9. Le `traceId` OpenTelemetry demandé par le cahier technique est ajouté en I5, avec le
   traçage : il n'existe pas encore.

### Validation

10. Les requêtes sont validées par Bean Validation (`@Valid`, contraintes sur les objets de
    requête) : 400, `code` `VALIDATION_FAILED`, un élément de `errors` par champ en erreur, avec
    la contrainte non respectée (`NotBlank`, `Size`…). Les règles métier (transitions, droits)
    restent dans le domaine et les cas d'usage, pas dans les annotations.

### Contrat

11. Contrat OpenAPI **généré** par springdoc, enregistré dans `api/openapi.json` par un test ;
    la CI échoue si le fichier versionné diffère du code (contrat oublié), et signale les
    **changements incompatibles** par rapport à `main` (oasdiff).
12. Documentation interactive (Swagger UI) disponible **en local seulement** ; désactivée en
    production. Le contrat reste public dans le dépôt.
13. Collection Bruno dans `api/bruno/`, versionnée, sans secret.

### Conventions réalisées plus tard

14. **Idempotence** : en-tête `Idempotency-Key` accepté sur les `POST` de création ; une requête
    rejouée ne crée pas de doublon. Réalisée avec US-01.
15. **Concurrence** : `ETag` en réponse, `If-Match` exigé sur les modifications, 412 en cas de
    conflit. Réalisée en I2, avec les premières modifications de ticket.
16. **Corrélation** : en-tête `X-Correlation-Id` propagé. Réalisée en I5, avec le traçage.

## Conséquences

- Ce qui devient plus simple : un seul format d'erreur à gérer côté frontend ; des messages
  traduits par code ; une évolution du contrat visible dans chaque PR ; des contrôleurs qui se
  ressemblent tous.
- Ce qui devient plus difficile : une route par action métier, donc plus de routes qu'avec un
  `PATCH` ; chaque nouvelle erreur demande un code stable, à choisir avec soin ; le fichier
  `api/openapi.json` doit être régénéré et commité avec toute modification de l'API.
- Ce qu'il faudra surveiller : qu'aucune réponse d'erreur ne contienne de détail technique ; la
  liste des codes (pas de doublon de sens) ; les dépendances de springdoc, construites pour une
  version précise de Spring Boot (3.2.0 pour Boot 4.1, 3.2.1 pour Boot 4.2).
- Ce qui pourrait nous faire revenir sur cette décision : plusieurs clients externes ou une
  équipe dédiée au frontend (passage au *contract first*) ; une version de Spring Framework qui
  rende le versionnement d'API intégré plus avantageux que le préfixe écrit.
