# teaching-education-api

Projet généré par Yowyob Initializr.

## Stack

- Java 21
- Spring Boot 4.0.6
- Architecture hexagonale
- Web: webflux
- Persistence: r2dbc
- Features: postgresql,liquibase,openapi,actuator,docker,github-actions

## Démarrer

```bash
cp .env.example .env
mvn test
mvn spring-boot:run
```

## Pour les développeurs de l'équipe

À lire avant d'écrire du code : **[docs/CONVENTIONS.md](docs/CONVENTIONS.md)**. Le module
`exemple` (mémos d'une institution) est un **modèle à lire, pas un module à développer** (voir
la section 2 du guide). Il montre un module complet, du contrôleur à la migration :
reproduisez sa structure dans votre package. Les contrats d'API sont dans [docs/contrats/](docs/contrats/).

Ce que fournit le socle (`shared/`, `kernel/`) :

- validation des jetons du Kernel (JWKS), utilisateur courant et rôles par institution ;
- isolation des institutions (`X-Institution-Id` vérifié, garde-fou `IsolationDesEntitesTest`) ;
- format d'erreur unique, pagination, identifiant de corrélation `X-Correlation-Id` ;
- clients Kernel complets (GET/POST/PUT/PATCH/DELETE, jeton utilisateur, nouvelles tentatives).

Documentation interactive : `http://localhost:8080/swagger-ui.html`.

Tests : `mvn test`. Les tests d'intégration démarrent PostgreSQL avec Testcontainers (Docker
requis, sinon ils sont ignorés).

## Kernel

Services consommés :

```text
auth,kyc,roles,administration,organization,file,notification,payment,plan
```

Renseigner les secrets réels dans l’environnement d’exécution, jamais dans Git.

## Production Yowyob

`docker-compose.yml` est réservé au développement local et peut lancer PostgreSQL. En production,
utiliser exclusivement `docker-compose.prod.yml`. Les choix effectifs sont consignés dans
`.yowyob/infrastructure.yaml` : `shared`, `dedicated`, `external` ou `disabled` indépendamment pour
PostgreSQL, Redis, Kafka, Elasticsearch et MinIO. Seuls les services marqués `dedicated` peuvent
être créés par ce Compose ; la CI refuse toute création non déclarée. Traefik reste partagé.

Le `.env` de production n'est jamais commité. Un DevOps le crée avec le playbook
`yowyob/deployment-platform/ansible/playbooks/provision-env.yml` à partir d'un Ansible Vault situé
hors du dépôt. Seul `.env.example`, sans secret, est versionné.
