# ADR-011 : Base de données de Keycloak en ligne

- **Statut** : Accepté
- **Date** : 2026-12-22
- **Incrément** : I1

## Contexte

Keycloak gère l'identité ([ADR-007](0007-identite-keycloak.md)). En local et dans le pipeline,
il tourne en mode développement, avec sa base intégrée et sans volume : le realm est réimporté à
chaque création du conteneur. En ligne, Keycloak doit **conserver ses données** : comptes, mots
de passe hachés, rôles, sessions. Or la documentation de Keycloak (« Configuring the database »)
est explicite : la base intégrée `dev-file` « is not suitable for production use-cases, and must
be replaced before deploying to production ».

Contraintes :

- la VM a 12 Go de mémoire ; le budget du cahier technique (§5.4) prévoit 1 Go pour Keycloak en
  mode production, et rien pour une base de données ;
- l'Autonomous Database (ADB) gratuite héberge déjà la base de l'application (ADR-004, ADR-017),
  et le §5.4 y prévoyait aussi Keycloak, sous réserve de cet ADR ;
- le plan de repli de l'ADR-004 est un VPS avec Oracle Database Free en conteneur.

Faits vérifiés le 2026-12-22, à la source :

- **Keycloak 26** prend en charge Oracle Database 23.x (version testée : 23.5) et 19c,
  PostgreSQL 14 à 18, MariaDB, MySQL et SQL Server (documentation « Configuring the database ») ;
- **le pilote Oracle n'est pas livré avec Keycloak** : il faut ajouter `ojdbc17` et `orai18n`
  (version 23.26.3.0.0, publiés sur Maven Central sous licence « Oracle Free Use Terms and
  Conditions ») au dossier `providers` d'une image construite par nos soins, puis lancer
  `kc.sh build`. L'image du backend contient déjà `ojdbc17` et elle est publiée : rien de
  nouveau sur le plan de la licence ;
- **Keycloak ouvre jusqu'à 100 connexions** par défaut (`--db-pool-max-size`, aide de
  Keycloak 26.8.3) ;
- **l'ADB gratuite** accepte au plus **30 sessions simultanées** et 20 Go de données ; un compte
  Oracle Cloud a droit à **deux** ADB gratuites ; une ADB inactive 7 jours (connexions et
  processeur) est arrêtée, puis peut être supprimée après 90 jours d'inactivité cumulée
  (documentation « Always Free Autonomous Database »).

## Options étudiées

### Option 1 : un schéma `KEYCLOAK` dans la base Oracle de l'application

- Avantages : aucune mémoire ni aucun service de plus sur la VM ; sauvegardes et correctifs de la
  base assurés par Oracle, pour Keycloak comme pour l'application ; une seule base à administrer
  et surveiller, avec les mêmes outils (SQLcl) ; cohérent avec le §5.4 et avec l'objectif
  d'apprentissage autour d'Oracle ; reste valable avec le plan de repli (un schéma de plus dans
  Oracle Database Free, sur le VPS).
- Inconvénients : une image Keycloak à construire, analyser et mettre à jour (le pilote) ; les
  30 sessions sont partagées avec l'application, donc le pool de Keycloak doit être limité ;
  Keycloak sur Oracle est moins répandu que sur PostgreSQL (moins d'exemples et d'aide) ; à
  chaque montée de version, Keycloak migre son schéma (Liquibase) dans la base partagée.

### Option 2 : une seconde Autonomous Database, réservée à Keycloak

- Avantages : isolation complète (30 sessions et 20 Go pour Keycloak seul, maintenances
  indépendantes) ; même service géré.
- Inconvénients : la même image à construire ; deux bases à administrer (comptes, liste
  d'accès, mots de passe, surveillance) ; consomme la dernière ADB gratuite du compte (plus rien
  pour, par exemple, un environnement de test) ; n'existe pas dans le plan de repli.

### Option 3 : PostgreSQL en conteneur sur la VM

- Avantages : l'association la plus répandue pour Keycloak ; pilote livré, images officielles
  seulement, configuration la plus simple.
- Inconvénients : environ 256 Mo de plus sur la VM, et un volume de données ; sauvegardes, tests
  de restauration et montées de version majeures à notre charge ; une seconde technologie de base
  de données à exploiter, hors de l'objectif du projet.

### Option écartée : la base intégrée (`dev-file`)

Inadaptée à la production selon la documentation de Keycloak : ni accès concurrents, ni
sauvegardes, ni montée en charge.

## Décision

**Option 1 : en ligne, Keycloak range ses données dans son propre schéma `KEYCLOAK`, dans la
base Oracle de l'application.** C'est la seule option qui n'ajoute ni mémoire ni base à exploiter
sur la VM, avec des sauvegardes assurées par Oracle, et elle survit au plan de repli.

Règles associées :

- **Compte `KEYCLOAK`**, propriétaire de son schéma et de rien d'autre : aucun droit sur les
  objets `ITSM_*`, et les comptes de l'application n'en ont aucun sur les siens. Il est créé par
  le développeur avec le script des comptes de l'ADB, avec le profil `ITSM_SERVICE_PROFILE`
  (mot de passe sans expiration, verrou de 5 minutes) et le tablespace `DATA`. La liste exacte
  des droits, ceux qu'il faut à Keycloak pour créer et migrer ses tables, est vérifiée au
  premier déploiement.
- **Budget de 30 sessions** : pool de Keycloak limité à **10** (`--db-pool-max-size=10`), pool du
  backend à 10 (déjà en place) ; la dizaine restante sert à Flyway, aux sessions SQLcl du
  développeur et à la marge.
- **Image `itsm-keycloak`**, construite et publiée par le pipeline comme les deux autres (`amd64`
  et `arm64`, Trivy, GHCR) : l'image officielle `quay.io/keycloak/keycloak`, plus `ojdbc17` et
  `orai18n` téléchargés depuis Maven Central avec une **empreinte SHA-256 vérifiée à la
  construction**, puis `kc.sh build --db=oracle` pour un démarrage `start --optimized`.
  Dependabot ne suit pas la version du pilote : elle est revue à chaque montée de Keycloak, d'après
  la version que recommande sa documentation.
- **Connexion chiffrée sans wallet**, comme le backend ([ADR-017](0017-connexion-tls-autonomous-database.md)) :
  même forme d'URL JDBC (`tcps`, `ssl_server_dn_match=yes`), même liste d'accès de l'ADB.
- **Mode production en ligne** (ce que l'ADR-007 renvoyait ici) : `start --optimized` derrière
  Caddy, qui termine HTTPS (`--http-enabled=true`, `--proxy-headers=xforwarded`) ;
  `--hostname` fixé à l'adresse publique ; contrôles de santé sur le port de gestion (9000), non
  publié ; la console d'administration n'est pas joignable depuis Internet.
- **Rien ne change en local ni dans le pipeline** (ADR-007) : mode développement, base intégrée,
  sans volume. La configuration Oracle de Keycloak est donc vérifiée une première fois sur le
  poste, contre l'Oracle local (23.x, comme l'ADB), avant le premier déploiement.

## Conséquences

- Ce qui devient plus simple : rien de plus à faire tourner ni à sauvegarder sur la VM ; les
  données de Keycloak profitent des sauvegardes de l'ADB, avec celles de l'application.
- Ce qui devient plus difficile : une troisième image à maintenir ; les montées de version de
  Keycloak migrent son schéma dans la base partagée (lire leurs notes avant) ; le budget de
  sessions est à respecter par tous.
- Ce qu'il faudra surveiller : le nombre de sessions par compte (`V$SESSION`) ; la durée du
  démarrage et des migrations de Keycloak sur l'ADB ; une maintenance ou une panne de l'ADB coupe
  la connexion en même temps que l'application (qui en dépendait déjà).
- Ce qui pourrait nous faire revenir sur cette décision : des sessions régulièrement saturées
  (passer à l'option 2, en changeant seulement l'URL de la base) ; une version d'Oracle que
  Keycloak ne prend plus en charge (option 3) ; un départ d'Oracle Cloud sans base Oracle sur la
  nouvelle machine.
