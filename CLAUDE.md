# CLAUDE.md

Ce fichier guide Claude Code (claude.ai/code) lorsqu'il travaille sur le code de ce dépôt.

Plateforme qui gère le cycle de vie des projets de fin d'études (PFE) de l'INSTA (Abéché, Tchad) : proposition et validation des sujets, formation des binômes, vœux et affectation, jalons et livrables, réunions, notifications, tableaux de bord. **Tout est écrit en français : identifiants du code, commentaires, messages de commit, textes de l'interface, messages d'erreur.** Il faut s'y tenir.

## Façon de travailler

- Toujours répondre en français.
- Avant une grosse tâche, proposer un plan court et attendre l'accord explicite avant de commencer.
- Une user story à la fois : l'implémenter avec ses tests (backend et/ou frontend), vérifier qu'ils passent, puis faire un commit clair au format `US-XX : …`.
- À la fin, expliquer en quelques phrases ce qui a été fait et pourquoi (choix techniques, alternatives écartées), pour que l'étudiant puisse le défendre à la soutenance.

## Définition de « terminé »

Reprise du product backlog et du mémoire (§3.2, BNF-07, BNF-08, BNF-11). Une story n'est terminée que si toutes ces conditions sont remplies ; ne pas la déclarer terminée avant.

- **Critère d'acceptation** : le critère de la story dans le backlog est vérifié, et il pourra être montré à l'encadrant lors de la démonstration de fin de sprint.
- **Tests et CI** : des tests unitaires et d'intégration couvrent la story ; la pull request est relue puis fusionnée dans `main` seulement quand les quatre tâches de la CI sont au vert.
- **Qualité SonarCloud** : la porte de qualité est validée (aucune nouvelle anomalie, couverture suffisante du code nouveau, peu de duplication) ; la couverture des tests backend reste d'au moins 70 % (BNF-08).
- **Confidentialité (BNF-11)** : aucune donnée réelle d'étudiant ou d'enseignant dans le code, les tests, les captures ou les commits ; uniquement les données fictives de `demo/DonneesFictives`.
- **Accessibilité (BNF-07)** : écrans conformes au niveau AA des WCAG 2.1 ; utilisables au clavier seul ; un état ou un retard n'est jamais signalé par la couleur seule (texte ou icône en plus) ; objectif Lighthouse accessibilité ≥ 90.
- **Documentation** : la documentation utile est à jour (guide utilisateur si besoin). Le backlog demande aussi l'API Swagger, qui n'est pas encore en place dans le backend : le signaler plutôt que la supposer présente.
- **Suivi** : à la fin, rappeler à l'étudiant de passer la story en « Terminé » dans le product backlog et indiquer ce qu'il faut ajouter au mémoire (chapitre 5, section du sprint).

## Organisation du dépôt

- `backend/` : API REST Spring Boot 4.2 / Java 25 (Spring Security avec JWT, JPA, Flyway, PostgreSQL 17). Paquet racine `td.insta.pfe`.
- `frontend/` : application monopage Angular 22 + Angular Material 3, testée avec Vitest (`@angular/build:unit-test`).
- `docker-compose.yml` : déploiement complet (PostgreSQL, SeaweedFS pour le stockage S3 des fichiers déposés, Mailpit comme boîte mail de test, Nginx qui sert le frontend).
- `.github/workflows/ci.yml` : intégration continue (backend `./mvnw -B verify` ; frontend : vérification des couleurs, tests, build de production ; SonarQube Cloud ; construction des images Docker).

## Commandes

```bash
# Services d'infrastructure pour le développement local
docker compose up -d postgres stockage mailpit

# Backend (http://localhost:8080) : charger .env d'abord
cd backend && set -a && . ../.env && set +a && ./mvnw spring-boot:run
./mvnw verify                          # tous les tests + rapport JaCoCo (target/site/jacoco/)
./mvnw test -Dtest=JalonTest           # une seule classe de test
./mvnw test -Dtest='JalonTest#nomDeLaMethode'

# Frontend (http://localhost:4200, /api et /actuator redirigés vers :8080)
cd frontend && npm install && npm start
npm test -- --watch=false                                   # tous les specs
npm test -- --watch=false --include='src/app/jalons/**/*.spec.ts'   # une partie seulement
npm test -- --watch=false --coverage
npm run verifier:couleurs              # la CI échoue sur une couleur écrite en dur (voir plus bas)
npm run build -- --configuration production
```

Les tests du backend tournent sur une base H2 en mémoire en mode PostgreSQL (`backend/src/test/resources/application.yml`) : pas besoin de Docker. Le stockage S3 y est remplacé par `StockageMemoire` ; le serveur SMTP pointe vers un port injoignable, donc les envois échouent et sont seulement journalisés.

Définir `DEMO_PASSWORD` dans `.env` fait créer par `demo/DonneesFictives` des départements, filières, enseignants et 60 étudiants fictifs (adresses en `@insta.example`). `ADMIN_EMAIL` et `ADMIN_PASSWORD` créent l'administrateur initial (`config/AdministrateurInitial`).

## Conventions de travail (reprises du README)

- Une branche par user story, `us-XX-description-courte`, fusionnée par pull request une fois la CI au vert. `main` reste stable.
- Messages de commit à l'impératif, qui citent la story : `US-08 : ajouter la connexion par JWT`. Les classes et la Javadoc citent souvent le numéro de la US qu'elles réalisent.
- Le schéma ne change que par une **nouvelle** migration Flyway `backend/src/main/resources/db/migration/V<n>__description.sql` ; une migration déjà poussée n'est jamais modifiée. Hibernate tourne en `ddl-auto: validate` : les entités doivent correspondre exactement aux migrations.
- Une instruction que H2 (tests) et PostgreSQL n'écrivent pas de la même façon (index sur une expression comme `LOWER(nom)`) va dans une migration propre à chaque base, sous `db/specifique/postgresql/` et `db/specifique/h2/` (même numéro, par exemple `V25_1__…`), chargées par `spring.flyway.locations` avec `{vendor}`.

## Architecture du backend

Les paquets sont découpés par fonctionnalité (`sujet`, `binome`, `voeu`, `affectation`, `jalon`, `livrable`, `reunion`, `notification`, `tableau`, …). Chacun contient en général l'entité, un `*Repository`, un `*Service`, un `*Controller` et une classe `*Dtos` qui regroupe les **records** de requête et de réponse en types imbriqués.

Mécanismes transverses à connaître avant toute modification :

- **Autorisations centralisées** dans `config/SecurityConfig` : chaque motif d'URL est associé à des rôles (`ETUDIANT`, `ENSEIGNANT`, `RESPONSABLE`, `ADMINISTRATEUR`, `ENCADRANT_EXTERNE`). Un nouveau point d'accès doit y être déclaré. Le JWT (HS256, secret `JWT_SECRET`) porte le rôle sous la forme `ROLE_<rôle>`.
- **Règles de périmètre** dans les services, pas dans la configuration de sécurité : par exemple `structure/PerimetreFilieres` renvoie les filières sur lesquelles un utilisateur peut agir (toutes pour l'administrateur, les siennes pour un responsable) et répond 404 pour les autres, pour ne rien révéler. `sujet/PerimetreResponsable` (année active + filières d'un responsable) joue le même rôle pour l'export et l'import des sujets. Les contrôleurs obtiennent l'appelant par `@AuthenticationPrincipal Jwt jwt`.
- **Année universitaire active** : une seule `AnneeUniversitaire` est active à la fois ; sujets, vœux, groupes et jalons y sont rattachés. Les services la recherchent eux-mêmes au lieu de la recevoir en paramètre.
- **Erreurs** : lever une `ResponseStatusException` avec un message en français lisible par l'utilisateur ; `config/GestionnaireErreurs` la transforme, ainsi que les exceptions courantes (contrainte d'unicité violée, verrouillage optimiste, fichier trop volumineux), en `ProblemDetail` au format RFC 9457. Le frontend affiche directement le champ `detail`.
- **Événements → e-mails + notifications** : les services publient des événements Spring (records dans les classes `Evenements*` ou imbriqués dans les services). Deux sortes d'écouteurs les consomment :
  - les composants `Courriels*` : `@Async @TransactionalEventListener`, ils envoient l'e-mail après le commit via `courriel/CourrielService` (`envoyer` pour un e-mail important, `envoyerSecondaire` pour un avis que l'utilisateur peut choisir de ne pas recevoir par e-mail) ;
  - `notification/NotificationsEvenements` : `@EventListener` synchrone, il enregistre une notification dans l'application dans la même transaction ; `FluxNotifications` la pousse au navigateur par SSE.

  Un nouvel événement doit être branché sur les deux (seuls les liens de mot de passe n'ont pas de notification).
- **Tâches planifiées**, activées par `config/Planification` : rappels d'échéance (`rappel/RappelsEcheance`, à 7 h), purge nocturne des notifications lues, maintien des flux SSE. Les crons utilisent le fuseau `Africa/Ndjamena`.
- Les fichiers (pièces jointes des sujets, livrables) passent par l'interface `stockage/Stockage` (`StockageS3` en production).

Les tests sont surtout des tests d'intégration `@SpringBootTest` + `MockMvc`, qui simulent les rôles avec `jwt()` et vérifient les événements publiés avec `@RecordApplicationEvents` ; les classes `Courriels*Test` testent directement le texte des e-mails.

## Architecture du frontend

- Composants autonomes (standalone), signaux, `inject()` ; chaque écran est chargé à la demande dans `app.routes.ts` et protégé par `connecteGuard`, `nonConnecteGuard` ou `roleGuard(...rôles)` de `core/auth/guards.ts`. Les rôles des routes doivent rester cohérents avec `SecurityConfig`.
- Les dossiers de fonctionnalités reflètent ceux du backend. Chacun a un service `*.api.ts` injectable qui encapsule les appels `HttpClient` vers `/api/...` et déclare les interfaces TypeScript des DTO.
- `core/auth/AuthService` garde la session (JWT + utilisateur) dans `sessionStorage` ; `jeton.interceptor.ts` ajoute l'en-tête `Authorization`. `core/annee/AnneeActive` fournit l'année active.
- Le menu et la barre du haut (`navigation/coquille`) sont chargés à part, par `@defer` dans `app.html` : la page de connexion n'en a pas besoin. `navigation/cadre` réserve leur place, et `navigation/echec-chargement` propose « Réessayer ». Ne pas les importer ailleurs, sinon ils reviennent dans le premier chargement (alerte à 400 kB, erreur à 500 kB dans `angular.json`).
- Nginx (`frontend/nginx.conf`) compresse seulement les fichiers de l'application, dans le bloc `location /`. Ne pas remonter `gzip` au niveau du serveur : les réponses de `/api` (données privées) et le flux SSE ne doivent pas être compressés.
- La locale est `fr` (dates, nombres).
- Les specs utilisent `TestBed` avec `provideHttpClientTesting()` et `HttpTestingController`.

### Styles (charte graphique US-62)

- Thème Material 3 dans `src/styles.scss`, palettes générées dans `src/styles/_palettes.scss`, jetons de la charte dans `src/styles/_jetons.scss` (variables CSS `--pfe-*`, reprises de la maquette Figma « V2 – unifiée » ; chaque couple texte/fond respecte le contraste WCAG AA de 4,5:1).
- **Aucune couleur écrite en dur sous `src/app`** (hexadécimal, `rgb()`, `hsl()` dans les `.scss`, `.html` ou `.ts`) : utiliser `var(--pfe-…)`. `npm run verifier:couleurs` le fait respecter en CI.
