# Contrat et requêtes de l'API

| Élément | Contenu |
|---|---|
| `openapi.json` | Contrat OpenAPI 3.1 de l'API, **généré** à partir du code par le test `OpenApiContractTest` du backend ([ADR-008](../docs/adr/0008-conventions-api.md)). Ne pas le modifier à la main. |
| `bruno/` | Collection [Bruno](https://www.usebruno.com/) : requêtes et vérifications, à ouvrir dans l'application Bruno. |

## Le contrat

`cd backend && ./mvnw test` réécrit `openapi.json`. Une modification de l'API apparaît donc dans
la PR, et la CI vérifie :

1. que le fichier commité est celui que le code génère (sinon : contrat oublié) ;
2. qu'il n'y a pas de changement incompatible par rapport à `main` : route retirée, champ de
   réponse retiré, nouveau paramètre obligatoire… (outil oasdiff).

Une évolution incompatible voulue passe par une nouvelle version (`/api/v2`), jamais par une
modification silencieuse de `v1`.

## La collection Bruno

1. Ouvrir le dossier `api/bruno` dans Bruno (*Open Collection*), choisir l'environnement `local`.
2. Démarrer Keycloak et le backend (`deploy/compose/README.md`, `backend/README.md`).
3. Obtenir un jeton pour un persona (`sophie`, `karim`, `julie`, `marc`) :

   ```bash
   scripts/dev-token.sh karim
   ```

4. Le coller dans la variable secrète `accessToken` de l'environnement `local`. Les variables
   secrètes ne sont pas écrites dans les fichiers de la collection : rien n'est commité. Le
   jeton expire au bout de 5 minutes.

Chaque requête vérifie sa réponse (bloc `assert`) : la collection sert aussi de test manuel
rapide. Ajouter une requête par nouveau point d'accès, dans le dossier de son module.
