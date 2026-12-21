# Tests de bout en bout (Playwright)

Les parcours utilisateur du cahier fonctionnel, joués dans un vrai navigateur sur l'application
complète : Caddy, frontend, backend, Oracle et Keycloak. Ils complètent les tests du backend et
du frontend sans les remplacer : **peu de tests, mais essentiels** (cahier technique §16).

| Parcours                                                                                                                 | Fichier                               |
| ------------------------------------------------------------------------------------------------------------------------ | ------------------------------------- |
| Sophie se connecte, crée un incident (scénario de US-01 : P3, `NEW`) et le retrouve dans ses tickets, puis se déconnecte | `tests/sophie-opens-a-ticket.spec.ts` |

Chaque écran traversé est aussi contrôlé par **axe-core** (règles WCAG 2.1 A et AA vérifiables
automatiquement, exigence du §20).

## Lancer les tests

Prérequis : Node 24. Depuis `e2e/` :

```bash
npm ci --ignore-scripts
npx playwright install chromium          # une fois par version de Playwright
set -a; source ../deploy/compose/.env; set +a   # mot de passe des utilisateurs de test
npm test
```

L'application doit répondre sur http://localhost:4200, et Keycloak sur http://localhost:8081.
Deux façons de l'obtenir :

1. **L'environnement de développement** (le plus rapide) : `docker compose up -d` dans
   `deploy/compose`, le backend (`./mvnw spring-boot:run`) et le frontend (`npm start`).
2. **Les images, comme le pipeline** : arrêter d'abord l'environnement de développement (ports
   4200 et 8081), puis, depuis la racine du dépôt :

   ```bash
   docker buildx build --load -t ghcr.io/stevetetchoup26/itsm-backend:e2e backend
   docker buildx build --load -t ghcr.io/stevetetchoup26/itsm-frontend:e2e frontend
   cd deploy/compose
   docker compose --env-file .env --env-file e2e.env -f docker-compose.yml -f compose.e2e.yml up -d --wait
   # ... npm test dans e2e/, puis :
   docker compose --env-file .env --env-file e2e.env -f docker-compose.yml -f compose.e2e.yml down
   ```

   Cette pile ne garde aucune donnée : chaque lancement repart d'une base neuve.

`E2E_BASE_URL` change l'adresse de l'application (par défaut `http://localhost:4200`).

## Lire un échec

- `npx playwright show-report` : le rapport HTML du dernier lancement.
- `npx playwright show-trace test-results/<test>/trace.zip` : chaque étape, avec le DOM, le
  réseau et la console, au moment de l'échec.
- Dans le pipeline, le job « End-to-end tests » joint en cas d'échec le rapport, les traces et
  les journaux de tous les conteneurs (artefact `e2e-report`, gardé 7 jours).

## Règles d'écriture

- **Les éléments sont trouvés comme un utilisateur les trouve** : par leur rôle et leur nom
  (`getByRole('button', { name: 'Créer le ticket' })`), jamais par une classe CSS. Un test qui
  ne trouve pas un bouton par son nom signale souvent un défaut d'accessibilité.
- **Chaque test crée ses données** (un titre unique) et ne dépend d'aucun autre test.
- **Pas d'attente fixe** (`waitForTimeout`) : Playwright attend qu'un élément soit prêt, et
  `expect` réessaie jusqu'à 10 secondes.
- Dans le pipeline, un test a droit à **une seule nouvelle tentative** ; un test qui ne passe
  qu'à la seconde est signalé comme instable (« flaky ») et doit être corrigé, pas ignoré.
