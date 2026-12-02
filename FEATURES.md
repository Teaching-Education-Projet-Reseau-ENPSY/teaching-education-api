# Features — teaching-education-api

| Feature | Catégorie | Variables | Fichiers impactés |
| --- | --- | --- | --- |
| postgresql | database | DB_HOST, DB_PORT, DB_NAME, DB_USERNAME, DB_PASSWORD | docker-compose.yml, docker-compose.prod.yml, src/main/resources/application.yml |
| liquibase | migration | LIQUIBASE_ENABLED | src/main/resources/db/changelog/db.changelog-master.yaml |
| openapi | api-docs | SWAGGER_SERVER_URL | src/main/resources/application.yml |
| actuator | observability | - | src/main/resources/application.yml |
| docker | delivery | - | Dockerfile, docker-compose.yml, docker-compose.prod.yml |
| github-actions | delivery | - | .github/workflows/ci.yml |
| minio | custom | - | - |

Ce fichier est généré par le moteur de features Yowyob. Il sert de contrat entre les choix Initializr et le code produit.
