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

Prérequis : Docker, et **Java 21 avec Maven 3.9** pour les options 1 et 2. Sans Java 21 ni Maven,
utilisez l'option 3, qui ne demande que Docker.

```bash
cp .env.example .env    # puis renseigner KERNEL_API_KEY (jamais commitée)
```

Si un port est déjà pris sur votre machine, changez-le dans `.env` :

| Variable | Défaut | Rôle |
|---|---|---|
| `APP_PORT` | `8080` | port de l'API |
| `DB_PORT` | `5432` | port de la base locale (par exemple `5434` si un PostgreSQL tourne déjà) |

Le frontend doit alors pointer vers le bon port (`TE_API_URL` dans son `.env`).

**Option 1 — tout dans Docker :**

```bash
docker compose up -d --build    # ou docker-compose up -d --build (Compose v1)
```

**Option 2 — base dans Docker, API avec Maven :**

```bash
docker compose up -d postgres
set -a; . ./.env; set +a
mvn spring-boot:run
```

**Option 3 — base dans Docker, API avec Maven dans un conteneur Java 21 :**

```bash
docker compose up -d postgres
docker run --rm -it --network host -v "$PWD":/w -w /w -v "$HOME/.m2":/root/.m2 --env-file .env \
  maven:3.9-eclipse-temurin-21 mvn -B spring-boot:run
```

Vérification : `curl localhost:8080/actuator/health` répond `"status":"UP"` (remplacez 8080 par
votre `APP_PORT`).

Si la construction de l'image échoue avec `Temporary failure in name resolution`, les conteneurs ne
résolvent pas les noms de domaine. L'option 3 contourne le problème (`--network host`). Pour le
corriger durablement, ajoutez des serveurs DNS dans `/etc/docker/daemon.json`
(`{"dns": ["1.1.1.1", "8.8.8.8"]}`), puis redémarrez Docker.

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

Tests : `mvn verify`. Les tests d'intégration démarrent PostgreSQL avec Testcontainers (Docker
requis, sinon ils sont ignorés). Sans Maven : la commande de l'option 3, avec `mvn -B verify`, en
ajoutant `-v /var/run/docker.sock:/var/run/docker.sock -e TESTCONTAINERS_HOST_OVERRIDE=localhost`.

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
