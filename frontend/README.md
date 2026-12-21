# Frontend (Angular)

Application web de la plateforme ITSM : Angular 22 (composants autonomes, signals, sans
`zone.js`), TypeScript 6, SCSS, Angular Material (Material 3).

Pages : l'accueil et l'état du système (versions de l'application et du schéma, état de la
base). Toutes demandent une connexion par Keycloak, sauf la page « Connexion impossible ».

## Prérequis

- Node.js 24 (LTS) et npm.
- Keycloak démarré sur le port 8081 (voir [deploy/compose](../deploy/compose/README.md)) : sans
  lui, l'application affiche « Connexion impossible ».
- Pour voir des données : le backend démarré sur le port 8080 (voir [backend](../backend/README.md)).

## Commandes

Depuis `frontend/` :

| Commande               | Rôle                                                                                                                   |
| ---------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| `npm ci`               | installe exactement les versions de `package-lock.json` (à préférer à `npm install`, sauf pour ajouter une dépendance) |
| `npm start`            | serveur de développement sur http://localhost:4200, rechargement automatique                                           |
| `npm test`             | tests Vitest en mode surveillance (`npm test -- --watch=false` pour une seule exécution)                               |
| `npm run lint`         | ESLint, dont les règles d'accessibilité des gabarits                                                                   |
| `npm run format`       | formate le code avec Prettier (avant chaque commit)                                                                    |
| `npm run format:check` | vérifie le formatage sans rien modifier (ce que fera la CI)                                                            |
| `npm run build`        | build de production dans `dist/itsm-frontend/`                                                                         |

## Appels à l'API

Le code appelle toujours des URL **relatives** (`/api/...`), jamais `http://localhost:8080`.

- **En développement**, `ng serve` redirige `/api/**` vers `http://localhost:8080`
  (`proxy.conf.json`). Le navigateur ne voit qu'une origine (`localhost:4200`) : aucune
  configuration CORS n'est nécessaire. Backend arrêté : le proxy répond `502 Bad Gateway`.
- **En production**, Caddy joue le même rôle (I0-10) : le frontend et l'API sont servis sous la
  même adresse.

Toute modification de `proxy.conf.json` demande de redémarrer `npm start`.

## Connexion (OpenID Connect)

`angular-auth-oidc-client` gère le flux Authorization Code avec PKCE
([ADR-007](../docs/adr/0007-identite-keycloak.md)) ; le réglage est dans
`src/app/core/auth/oidc.config.ts`.

- **Routes** : toute page ajoutée sous la route protégée de `app.routes.ts` est protégée sans
  rien ajouter. Après la connexion, l'utilisateur revient à la page demandée.
- **Jeton** : ajouté seulement aux URL relatives `/api/`, jamais à un autre site. Il dure 5
  minutes et se renouvelle en arrière-plan. Si le renouvellement échoue, un bandeau propose de
  se reconnecter, sans quitter la page.
- **Stockage** : `sessionStorage`, propre à l'onglet et vidé à sa fermeture. Un script injecté
  (XSS) pourrait le lire : d'où la durée courte, et la `Content-Security-Policy` à ajouter avant
  la mise en ligne.
- **Nom et rôles** : lus sur `GET /api/v1/me`. Ils servent à l'affichage ; c'est toujours le
  backend qui contrôle les droits.
- **Adresse de Keycloak** : lue au démarrage dans `/config.json` (`public/config.json` en
  développement). Elle n'est pas compilée : la même image Docker sert partout, il suffit de
  remplacer `/usr/share/nginx/html/config.json`.

## Thème et mise en page

`src/theme/_theme-colors.scss` est **généré** à partir du bleu acier `#2F5D8A`
(`ng generate @angular/material:theme-color`) ; `src/styles.scss` l'applique. Dans les
composants, utiliser les variables `--mat-sys-*`, pas des couleurs en dur. La police Inter est
livrée avec l'application, sans appel à un site externe.

Chaque page se place dans `<div class="page">` (1 280 px au plus, pour les tableaux), avec
`page--narrow` (800 px) pour les textes et les formulaires.

## Image Docker

`Dockerfile` multi-étapes : build Angular avec Node sur l'architecture de la machine, puis
image d'exécution `nginx` officielle (sans Node), avec les correctifs de sécurité d'Alpine
(`apk upgrade`). Nginx y tourne **sans les droits root** (utilisateur 101, port 8080) : le
`nginx.conf` complet remplace celui de l'image, sans directive `user`, avec le fichier PID et les
fichiers temporaires dans `/tmp`, seul endroit où cet utilisateur peut écrire. L'image
`nginxinc/nginx-unprivileged`, utilisée jusqu'en novembre 2026, publiait les correctifs de
sécurité de nginx plusieurs semaines après l'image officielle. `nginx.conf` renvoie
`index.html` pour toute route inconnue (application monopage), met en cache un an les fichiers
JS et CSS (leur nom contient une empreinte) et jamais `index.html`. HTTPS, compression et
routage de `/api` sont faits par Caddy devant (I0-10).

```bash
docker buildx build --load -t itsm-frontend:local .
docker run --rm -p 127.0.0.1:8082:8080 itsm-frontend:local   # http://localhost:8082
```

## Organisation

Le code est rangé par fonctionnalité : `src/app/system/` contient le composant `SystemStatus`,
son gabarit, ses styles, son test et le type `SystemInfo` (contrat de l'API). `src/app/core/`
contient ce qui sert à toutes : `auth/` (connexion) et `layout/` (en-tête et navigation).
`src/testing/` fournit aux tests la vraie bibliothèque OIDC, avec un stockage en mémoire.

## VS Code

Ouvrir la **racine** du dépôt. Les extensions recommandées (Angular Language Service, ESLint,
Prettier) sont proposées à l'ouverture. `.vscode/settings.json` (versionné) fait tourner
l'extension ESLint depuis `frontend/` et lui fait analyser les gabarits HTML. Le formatage à
l'enregistrement relève des réglages personnels.
