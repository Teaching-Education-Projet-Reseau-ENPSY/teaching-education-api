# Conventions de développement — Teaching/Education API

Ce guide est la référence commune des 10 membres. Toute exception se discute avec M1 (socle
technique) **avant** d'être codée. Le module `exemple` applique chaque règle : en cas de doute,
copiez-le.

---

## 1. Organisation du code

Monolithe modulaire, architecture hexagonale. Un module = un dossier sous
`com.yowyob.teachingeducation` :

```text
com.yowyob.teachingeducation
├── kernel/                  clients du Kernel Yowyob (M1) — ne pas dupliquer
├── shared/                  socle commun (M1)
│   ├── config/              configuration transverse (journaux, OpenAPI)
│   ├── web/                 erreurs, pagination, corrélation
│   ├── securite/            jetons, utilisateur courant, ContexteRequete
│   ├── isolation/           institution courante, @PorteeGlobale
│   ├── evenement/           événements entre modules (boîte d'envoi / de réception)
│   └── autorisation/        rôles campus et plateforme, GET /api/moi
├── comptes/                 M2  comptes publics
├── institutions/            M3  institutions et abonnements
├── campus/                  M4  programmes et classes virtuelles
├── evaluation/              M5  évaluations, notes, bulletins
├── catalogue/               M6  catalogue public et certification
├── vente/                   M7  tarification, panier, commandes, paiement
├── acces/                   M8  accès, revenus, progression
├── plateforme/              M9  façades FILE et NOTIFICATION, administration
├── exemple/                 module modèle (à supprimer avant la recette)
└── <chaque module>/         (packages déjà créés, avec un package-info.java)
    ├── domain/              règles métier : Java pur, sans Spring ni base
    ├── application/
    │   ├── port/in/         interfaces des cas d'utilisation (ce que le module offre)
    │   ├── port/out/        interfaces de ses besoins (persistance, Kernel, autre module)
    │   └── service/         implémentation des cas d'utilisation
    └── adapter/
        ├── in/web/          contrôleurs REST + objets requête/réponse
        ├── out/persistence/ entités et dépôts R2DBC
        └── out/kernel/      ports de sortie implémentés avec les clients Kernel
```

**Règles de dépendance**

- `domain` ne dépend de rien (pas de Spring, pas de R2DBC, pas de `shared.web`… sauf exceptions
  métier simples comme `IllegalArgumentException`).
- `application` dépend de `domain` et de `shared` ; jamais d'un `adapter`.
- Un module n'appelle **jamais** le dépôt, l'entité ou le service d'un autre module. Il passe par
  son **port d'entrée** (`application.port.in`). Exemple : le module institutions appelle
  `GererAutorisationsUseCase`, pas `AutorisationRepositoryAdapter`.
- Les classes d'adaptateurs (entités, dépôts) sont *package-private* quand c'est possible.
- Quand un fait d'un module doit déclencher un effet dans un autre (paiement confirmé → droits),
  on publie un **événement** (`PublicationEvenements`) et l'autre module s'y abonne
  (`AbonneEvenement`). Mode d'emploi et catalogue : [`docs/evenements.md`](evenements.md).

## 2. Le module `exemple` : un modèle, pas un module à développer

**Personne ne travaille dans `exemple/`.** Il a été écrit par M1 et il est terminé. C'est une
fonctionnalité fictive (les mémos internes d'une institution), qui ne répond à aucune exigence du
cahier des charges. Il sert uniquement de **modèle de référence** : chaque règle de ce guide y est
appliquée dans un code qui compile et qui est testé.

**À quoi il sert :** quand vous écrivez une partie de votre module, ouvrez le fichier équivalent
dans `exemple/` et reproduisez sa structure dans **votre** package.

| Je dois écrire… | Je regarde… |
|---|---|
| une règle métier | `exemple/domain/Memo.java` |
| un cas d'utilisation (interface) | `exemple/application/port/in/GererMemosUseCase.java` |
| un besoin de persistance | `exemple/application/port/out/MemoRepositoryPort.java` |
| un contrôle de droits par rôle | `exemple/application/service/MemoService.java` |
| un endpoint REST, une validation, une liste paginée | `exemple/adapter/in/web/MemoController.java` |
| un accès R2DBC filtré par institution | `exemple/adapter/out/persistence/MemoRepositoryAdapter.java` |
| une migration | `src/main/resources/db/changelog/exemple/changelog.yaml` |
| un contrat d'API | `docs/contrats/exemple.yaml` |
| un test de domaine | `src/test/java/.../exemple/domain/MemoTest.java` |
| un test d'isolation entre institutions | `src/test/java/.../integration/SocleIntegrationTest.java` |

**Règles :**

- ne modifiez pas `exemple/` ; une amélioration du modèle se propose à M1 ;
- n'appelez jamais `exemple/` depuis votre module : il disparaîtra ;
- ne copiez pas les noms (`Memo`, `exemple_memo`, `/api/exemple`) : renommez selon votre module.

**Suppression avant la recette (M1) :** le dossier `exemple/` (code et tests), le dossier
`db/changelog/exemple/` et sa ligne `include` dans le changelog maître, la partie « mémos » de
`SocleIntegrationTest`, et les routes de `docs/contrats/exemple.yaml` (ses schémas communs
`ErreurApi` et réponses d'erreur sont déplacés dans `socle.yaml`). Sur une base déjà déployée,
la table est supprimée par un **nouveau** changeSet `dropTable`, jamais en effaçant l'ancien.

## 3. Nommage

| Élément | Convention | Exemple |
|---|---|---|
| Package de module | minuscule, singulier, sans accent | `evaluation`, `inscription` |
| Cas d'utilisation (port in) | `Verbe` + `UseCase` | `GererMemosUseCase` |
| Service | nom métier + `Service` | `MemoService` |
| Port de sortie | `…RepositoryPort`, `…Port` | `MemoRepositoryPort` |
| Contrôleur | nom + `Controller` | `MemoController` |
| Requête / réponse REST | `…Requete` / `…Reponse` (records) | `CreerMemoRequete` |
| Table | `<module>_<nom>` en snake_case | `exemple_memo` |
| Colonne | snake_case, `institution_id`, `cree_le` | |
| Route | `/api/<module>/<ressources au pluriel>` | `/api/exemple/memos` |
| Route publique (sans jeton) | `/api/public/<module>/…` | `/api/public/certificats/{code}` |

Le code est en français (domaine métier du cahier des charges), sauf les termes techniques
imposés par les frameworks.

## 4. Sécurité et contexte de requête

- L'API **ne gère aucun mot de passe**. Le frontend obtient un jeton auprès du Kernel (core AUTH)
  et l'envoie dans `Authorization: Bearer …`. L'API vérifie la signature (JWKS du Kernel),
  l'émetteur, l'expiration et le tenant.
- Toutes les routes exigent un jeton, sauf `/api/public/**`, la santé et la documentation.
  N'ajoutez **pas** de règle dans `SecuriteConfiguration` : placez simplement la route publique
  sous `/api/public/`.
- Chaque cas d'utilisation commence par `ContexteRequete` :

```java
// tout membre de l'institution
contexte.institution().flatMap(ctx -> ...)
// formateurs ou administrateurs uniquement (403 sinon)
contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR).flatMap(ctx -> ...)
// hors institution (compte public, catalogue…)
contexte.utilisateur().flatMap(moi -> ...)
// administrateur de la plateforme
contexte.administrateurPlateforme().flatMap(admin -> ...)
```

- Le contrôle des droits est **dans le service**, pas dans le contrôleur : il vaut ainsi pour
  tout point d'entrée.
- Un utilisateur est identifié par l'identifiant Kernel (`sub` du jeton) : colonne
  `varchar(64)`, jamais un UUID local.
- Les rôles campus (`ADMINISTRATEUR`, `FORMATEUR`, `ETUDIANT`) sont attribués via
  `GererAutorisationsUseCase` (M3 lors de l'inscription d'une institution, des invitations, des
  imports). Le dernier administrateur d'une institution ne peut pas être retiré.
- Les premiers administrateurs de la plateforme sont listés dans `ADMINISTRATEURS_PLATEFORME`
  (identifiants Kernel séparés par des virgules).

## 5. Isolation des institutions (RNF-06)

1. L'institution courante vient de l'en-tête `X-Institution-Id`, **vérifiée** par
   `ContexteRequete.institution()`. N'utilisez jamais un `institutionId` lu dans le corps ou l'URL.
2. Toute table d'un module campus a une colonne `institution_id uuid NOT NULL`, indexée.
3. Toute méthode de dépôt filtre sur l'institution : `trouver(id, institutionId)`, jamais
   `trouver(id)` seul.
4. Une ressource d'une autre institution renvoie **404** (comme une ressource inexistante), pas 403.
5. Une table sans institution (catalogue, rôles plateforme…) porte `@PorteeGlobale(raison = "…")`.
   Le test `IsolationDesEntitesTest` fait échouer la CI sinon.

## 6. Erreurs

Format unique pour toutes les erreurs :

```json
{ "success": false, "status": 404, "error": "Not Found", "code": "RESSOURCE_INTROUVABLE",
  "message": "Mémo introuvable.", "details": { "champ": "message" },
  "path": "/api/exemple/memos/…", "correlationId": "…", "timestamp": "…" }
```

Levez une exception de `shared.web.Erreurs`, jamais `RuntimeException` :

| Exception | Statut | Quand |
|---|---|---|
| `RequeteInvalide(code, message)` | 400 | requête incohérente |
| `NonAuthentifie()` | 401 | (rare : géré par le socle) |
| `AccesRefuse(message)` | 403 | rôle insuffisant |
| `RessourceIntrouvable(message)` | 404 | absente ou d'une autre institution |
| `Conflit(code, message)` | 409 | doublon, version dépassée |
| `RegleMetier(code, message)` | 422 | règle métier violée |

Le `code` est stable, en MAJUSCULES_SOULIGNÉES : le frontend le teste. Les erreurs de validation
`@Valid` sont traduites automatiquement (400, `details` par champ). Une erreur inattendue renvoie
500 sans détail ; la trace est dans les journaux, retrouvable par `correlationId`.

**Doublons.** Vérifier qu'un enregistrement n'existe pas puis l'insérer ne suffit pas : deux requêtes
simultanées passent la vérification, et la seconde insertion viole la contrainte d'unicité. Le socle
traduit cette violation en **409** (au lieu de 500), avec le code `DEJA_EXISTANT`. Pour un code
propre, déclarez la contrainte dans la configuration de votre module :

```java
@Bean
ContrainteUnicite codeInstitutionUnique() {
    return new ContrainteUnicite("uk_institutions_institution_code",   // nom exact dans le changelog
            "CODE_INSTITUTION_DEJA_UTILISE", "Ce code d'institution est déjà utilisé.");
}
```

Gardez la vérification préalable (message clair dans le cas courant) : la contrainte et cette
déclaration couvrent le cas des requêtes simultanées. Nommez toujours vos contraintes d'unicité
(`constraintName`) : sans nom, impossible de leur associer un code.

## 7. Pagination

Toute liste est paginée : paramètres `page` (à partir de 0) et `taille` (défaut 20, max 100) ;
réponse `PageReponse` :

```json
{ "elements": [ … ], "page": 0, "taille": 20, "total": 57, "pages": 3 }
```

```java
@GetMapping
public Mono<PageReponse<MemoReponse>> lister(@RequestParam(required = false) Integer page,
                                             @RequestParam(required = false) Integer taille) {
    return memos.lister(PageDemandee.de(page, taille)).map(p -> p.map(MemoReponse::de));
}
```

## 8. Persistance (R2DBC)

- Créer avec `R2dbcEntityTemplate.insert(...)`. `repository.save()` d'une entité dont l'identifiant
  est déjà renseigné fait un `UPDATE` et échoue silencieusement (0 ligne).
- Dates en `Instant` / `timestamp with time zone`.
- Montants en `numeric(…)` / `BigDecimal`, jamais `double`.
- Opérations à plusieurs écritures : `@Transactional` sur la méthode du service.

## 9. Migrations Liquibase

- Un fichier par module, **déjà créé et inclus** dans `db.changelog-master.yaml` :
  `src/main/resources/db/changelog/<module>/changelog.yaml`. Remplacez `databaseChangeLog: []`
  par vos changeSets ; ne modifiez pas le fichier maître (réservé à M1).
- Identifiant de changeSet : `<module>-<NNN>-<description>` ; `author` : votre code membre (M4…).
- **Ne jamais modifier un changeSet déjà fusionné** : en ajouter un nouveau.

## 10. Appeler le Kernel Yowyob

Un client par core dans `kernel/` (`OrganizationKernelClient`, `PaymentKernelClient`…). Les
chemins sont ceux de `API_USAGE.md`.

```java
// au nom de l'application (X-Client-Id, X-Api-Key, X-Tenant-Id ajoutés)
organisations.post("", corps);

// au nom de l'utilisateur connecté (son jeton + son organisation sont transmis)
contexte.appelKernel().flatMap(appel -> paiements.post("/sessions", corps, appel));

// réponse typée
organisations.get("/" + id, OrganisationKernel.class, KernelAppel.application());
```

Fournis par le socle : délai max 10 s, 2 nouvelles tentatives pour GET/PUT/DELETE sur erreur
passagère (jamais pour POST/PATCH : risque de doublon), recopie du `X-Correlation-Id`, erreurs
traduites en `KernelApiException`. Encapsulez le client derrière un **port de sortie** de votre
module : le service ne doit pas manipuler de JSON brut.

FILE et NOTIFICATION ne sont appelés que par la façade du module plateforme.

**Tâches planifiées (`@Scheduled`).** Tous les modules partagent 4 fils d'exécution
(`spring.task.scheduling.pool.size`). Une tâche qui appelle le Kernel traite un lot limité et ne
reprend pas toujours les mêmes lignes en tête : sinon elle occupe un fil et bloque les suivantes.

## 11. Journaux et corrélation (RNF-14)

Chaque requête reçoit un `X-Correlation-Id` (repris du client s'il est fourni), renvoyé dans la
réponse, présent dans chaque ligne de journal et transmis au Kernel. Ne journalisez **jamais** un
jeton, un mot de passe, une clé ni des données personnelles complètes.

## 12. Contrats d'API

Avant de coder un endpoint consommé par le frontend, le contrat est écrit dans
`docs/contrats/<module>.yaml` (OpenAPI 3) et validé avec le membre frontend concerné. Voir
`docs/contrats/README.md`.

## 13. Tests

| Niveau | Quoi | Outil |
|---|---|---|
| Domaine | règles métier | JUnit + AssertJ, sans Spring |
| Service | droits et orchestration | faux ports en mémoire, `StepVerifier` |
| Intégration | API + base réelle + isolation | `@SpringBootTest` + Testcontainers |

Chaque module fournit au moins un test d'isolation : une donnée de l'institution A est invisible
(404) depuis l'institution B. Voir `SocleIntegrationTest`. Les tests Testcontainers sont ignorés
si Docker est absent ; la CI les exécute.

## 14. Git

- Branche par tâche : `<membre>/<sujet>` (ex. `m4/evaluations-qcm`), depuis `main`.
- Commits en français, à l'impératif : « Ajoute la correction automatique des QCM ».
- Pull request vers `main`, **ouverte automatiquement** au premier push sur `mN/…`
  (`pr-automatique.yml`) ; relue et approuvée par M1 (`.github/CODEOWNERS`) ; CI verte obligatoire.
- Jamais de secret dans Git (`.env`, `KERNEL_API_KEY`) : uniquement `.env.example` sans valeur.
