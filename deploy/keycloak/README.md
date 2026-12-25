# Keycloak en production (ADR-011)

En ligne, Keycloak tourne en **mode production** et range ses données dans son propre schéma
`KEYCLOAK`, dans la base Oracle de l'application ([ADR-011](../../docs/adr/0011-base-de-keycloak.md)).
En local et dans le pipeline, il reste en mode développement, avec sa base intégrée
([ADR-007](../../docs/adr/0007-identite-keycloak.md)).

## L'image `itsm-keycloak`

[`Dockerfile`](Dockerfile) : l'image officielle, plus le pilote Oracle que Keycloak ne livre pas
(`ojdbc17` et `orai18n`, version 23.26.3.0.0, celle de la documentation de Keycloak).

- **Intégrité** : les deux fichiers viennent de Maven Central, et leur empreinte SHA-256 est
  vérifiée à chaque construction (une empreinte fausse fait échouer la construction :
  `digest mismatch`). Les empreintes SHA-1 publiées par Maven Central ont été comparées le
  2026-12-25.
- **Construction en deux étapes** : `kc.sh build` fige `db=oracle` et les contrôles de santé
  dans l'image ; l'image finale démarre en `start --optimized`.
- **Mises à jour** : Dependabot suit la version de Keycloak (ici et dans
  `deploy/compose/docker-compose.yml`), **pas celle du pilote**, à revoir à chaque montée de
  Keycloak.

```bash
docker buildx build --load -t itsm-keycloak:local deploy/keycloak
```

## Le compte `KEYCLOAK`

Propriétaire de son schéma et de rien d'autre : `CREATE SESSION` et `CREATE TABLE`, plus le
quota. **C'est suffisant** : Keycloak 26.8.3 y crée lui-même ses 101 tables, 289 index et 39 LOB
(vérifié le 2026-12-25).

- **En local** : [`02-create-keycloak-account.sh`](../compose/oracle/initdb/02-create-keycloak-account.sh),
  lancé à la création de la base si `KEYCLOAK_DB_PASSWORD` est défini dans `.env`. Sur une base
  qui existe déjà :

  ```bash
  cd deploy/compose
  docker compose up -d oracle    # transmet KEYCLOAK_DB_PASSWORD au conteneur
  docker compose exec -T oracle bash /container-entrypoint-initdb.d/02-create-keycloak-account.sh
  ```

- **Sur l'Autonomous Database** : [`create-keycloak-account.sql`](../adb/create-keycloak-account.sql),
  après `create-itsm-accounts.sql` (même profil `ITSM_SERVICE_PROFILE`, tablespace `DATA`).

## Vérifier sur le poste : le mode production contre l'Oracle local

[`compose.keycloak-oracle.yml`](../compose/compose.keycloak-oracle.yml) remplace le Keycloak de
développement par l'image de production, aux mêmes adresses (http://localhost:8081) : le
backend, le frontend et les tests de bout en bout marchent sans rien changer.

```bash
cd deploy/compose
docker compose -f docker-compose.yml -f compose.keycloak-oracle.yml up -d --build --wait keycloak
docker compose up -d keycloak    # retour au mode développement
```

Résultats du 2026-12-25 :

- démarrage en 6 s (`Profile prod activated`), puis création du schéma en 73 s au premier
  lancement seulement, et import du realm `nordal` ;
- **le parcours Playwright de Sophie passe** (8 s) : les jetons émis par Keycloak sur Oracle
  sont acceptés par le backend (émetteur `http://localhost:8081/realms/nordal`) ;
- sessions Oracle : 4 pour Keycloak (pool limité à 10), 10 pour le backend.

## Reste à faire pour la mise en ligne (I1-12)

- Service `keycloak` dans `compose.prod.yml` et route dans le `Caddyfile` ; adresse publique
  (`KC_HOSTNAME`), `KC_PROXY_HEADERS=xforwarded` derrière Caddy, console d'administration
  (`/admin`) non joignable depuis Internet.
- URL JDBC de l'ADB, chiffrée sans wallet, comme le backend
  ([ADR-017](../../docs/adr/0017-connexion-tls-autonomous-database.md)).
- Realm de production : adresses de redirection du domaine public, et pas d'utilisateurs de
  test avec un mot de passe connu.
- Contrôle de santé : laisser assez de temps au premier démarrage (création du schéma : 73 s en
  local, sans doute plus sur l'ADB).
