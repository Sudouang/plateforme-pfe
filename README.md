# Plateforme de gestion des projets de fin d'études – INSTA

Plateforme web qui centralise le cycle de vie des projets de fin d'études (PFE) de
l'Institut National Supérieur des Sciences et Techniques d'Abéché (INSTA) : proposition
et validation des sujets, vœux et affectation, suivi des livrables, planification
automatique des soutenances et évaluation.

Projet de fin d'études – filière Génie logiciel – GONBA Daniel,
sous l'encadrement de Dr Habib SENOUSSI.

## Architecture

| Dossier | Contenu | Technologies |
| --- | --- | --- |
| [`backend/`](backend) | API REST | Spring Boot 4.2, Java 25, Spring Security, JPA, Flyway |
| [`frontend/`](frontend) | Application web monopage | Angular 22, Angular Material |
| [`docker-compose.yml`](docker-compose.yml) | Déploiement complet | PostgreSQL 17, SeaweedFS (stockage S3), Mailpit, Nginx |
| [`.github/workflows/`](.github/workflows) | Intégration continue | GitHub Actions, JaCoCo, Vitest, SonarQube Cloud ([`sonar-project.properties`](sonar-project.properties)) |

## Prérequis

- JDK 25
- Node.js 26 (LTS)
- Docker et Docker Compose (pour la base de données et le déploiement)

## Démarrage rapide avec Docker

```bash
cp .env.example .env        # puis modifier les mots de passe et JWT_SECRET
docker compose up -d --build
```

Au premier démarrage, l'API crée un compte administrateur avec `ADMIN_EMAIL` et
`ADMIN_PASSWORD` (définis dans `.env`) s'il n'en existe aucun. C'est ce compte qui crée
ensuite les autres comptes. Sa première tâche : ouvrir l'année universitaire en cours
(écran « Années »), à laquelle seront rattachés les sujets, vœux et soutenances. Une seule
année est active à la fois.

Chaque compte créé reçoit un e-mail d'activation : la personne y choisit elle-même son mot
de passe (lien valable 72 heures, à usage unique). La page « Mot de passe oublié » envoie de
la même façon un lien valable 1 heure. En local, ces e-mails arrivent dans Mailpit ; les
liens pointent vers `APP_URL`.

Pour développer ou faire une démonstration sans données personnelles réelles, définissez
`DEMO_PASSWORD` dans `.env` : au démarrage, le backend crée 3 départements, 6 filières,
15 enseignants (dont 6 responsables de filière), 60 étudiants et l'année 2025-2026. Les
comptes fictifs ont des adresses en `@insta.example` (un domaine qui ne reçoit jamais
d'e-mail), des matricules `FICT-…` et tous le mot de passe `DEMO_PASSWORD`. Rien n'est
recréé s'ils existent déjà ; pour repartir de zéro : `docker compose down -v` (efface la base).
Ne jamais définir `DEMO_PASSWORD` en production.

Les étudiants peuvent aussi être importés depuis un fichier CSV (écran Comptes, « Importer
des étudiants ») avec les colonnes `nom ; prenom ; email ; matricule ; filiere` (code de la
filière). Le fichier est d'abord vérifié ligne par ligne ; les comptes ne sont créés que si
aucune ligne n'est en erreur.

`docker compose ps` indique l'état du backend : `healthy` s'il répond, `unhealthy` s'il ne répond
plus depuis environ une minute. Docker Compose ne le redémarre pas : relever d'abord l'état des fils
Java (`docker compose kill -s QUIT backend`, puis `docker compose logs backend`), et seulement
ensuite `docker compose restart backend`.

| Service | Adresse |
| --- | --- |
| Application | http://localhost |
| API | http://localhost:8080/actuator/health |
| Explorateur des fichiers stockés | http://localhost:8888 |
| Boîte mail de test (Mailpit) | http://localhost:8025 |

## Développement local

```bash
# 1. Services d'infrastructure
docker compose up -d postgres stockage mailpit

# 2. Backend (http://localhost:8080) : les variables de .env doivent être chargées
cd backend
set -a && . ../.env && set +a
./mvnw spring-boot:run

# 3. Frontend (http://localhost:4200, les appels /api sont redirigés vers le backend)
cd frontend
npm install
npm start
```

## Tests

```bash
cd backend && ./mvnw verify          # tests + rapport de couverture dans target/site/jacoco/
cd frontend && npm test -- --watch=false --coverage   # couverture dans coverage/frontend/
```

Les tests du backend utilisent une base H2 en mémoire : ils tournent sans Docker.

## Conventions de travail

- **Branches** : `main` est toujours stable. Chaque user story se développe sur une branche
  `us-XX-description-courte` (par exemple `us-08-authentification`), fusionnée par pull request
  une fois la CI au vert.
- **Commits** : message à l'impératif qui cite la story, par exemple
  `US-08 : ajouter la connexion par JWT`.
- **Base de données** : toute modification du schéma passe par une nouvelle migration Flyway
  (`backend/src/main/resources/db/migration/V<n>__description.sql`) ; une migration déjà
  poussée n'est jamais modifiée.
- **Secrets** : jamais dans le code ni dans Git ; ils passent par le fichier `.env`
  ou les variables d'environnement.

## Documentation du projet

- Cahier des charges et product backlog : documents partagés du projet
- Diagrammes UML : dossier `../uml/` (sources PlantUML et images)
