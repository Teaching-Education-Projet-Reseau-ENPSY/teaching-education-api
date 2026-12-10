# Module `acces` (M8) : les droits d'accès

Ce document explique **à quoi sert le module, comment il est construit, pourquoi chaque choix a été fait,
et comment l'utiliser**. Il est écrit pour quelqu'un qui n'a pas participé à sa rédaction.

---

## 1. À quoi sert ce module ?

Sur Teaching/Education, personne ne lit un contenu payant ou privé « par défaut ». Il faut un **droit**.
Ce module répond à une seule question, partout dans la plateforme :

> **L'utilisateur X a-t-il le droit de lire l'unité Y, maintenant ?**

Exemples concrets :

| Situation | Droit créé | Par qui |
|---|---|---|
| Awa achète l'unité A après un paiement Mobile Money confirmé | un droit d'origine `ACHAT` | M7 (vente) |
| Un étudiant est inscrit à un programme | un droit `INSCRIPTION` sur les cours du programme | M4 (campus) |
| Un étudiant est inséré dans une classe virtuelle | un droit `CLASSE` | M4 (campus) |
| Un co-formateur reçoit un cours à éditer | un droit `CO_FORMATEUR` | M6 (catalogue) |

Quand l'utilisateur ouvre un contenu, **le module `acces` décide** : autorisé ou refusé, et pourquoi.
(Cahier des charges : RF-APP-01 ; isolation entre institutions : RNF-06 ; idempotence : RNF-03.)

---

## 2. Les notions à connaître

- **Droit d'accès** : une ligne qui dit « cet utilisateur peut lire cette cible ». Il a une *origine*,
  une *cible*, un *état*, une *date de début*, une *date de fin* facultative, et un *motif* s'il est révoqué.
- **Cible** : un **cours entier** (accès campus) ou **une seule unité** (achat à l'unité).
- **État** : `ACTIF` ou `REVOQUE`. « Expiré » n'est pas un état stocké : un droit dont la date de fin est
  passée est simplement hors période, ce qui se calcule à chaque lecture (pas de tâche de nettoyage à écrire).
- **Référence d'origine** : ce qui a créé le droit (identifiant du paiement, de l'inscription, de la classe…).
  Elle sert à deux choses : ne jamais créer deux fois le même droit, et révoquer d'un coup tout ce qu'une
  inscription a créé.
- **Phase du campus** : l'étape de l'abonnement d'une institution (`ACTIF`, `LECTURE_SEULE`, `EXPORT`,
  `BLOQUE`, `ANONYMISE`). La fin d'abonnement **ne révoque aucun droit** : elle restreint seulement la
  lecture, ce qui permet à un renouvellement de tout rétablir sans rien recréer.

### La règle « peut lire ? » (fichier `PolitiqueLecture`)

Dans cet ordre, la première condition qui échoue refuse la lecture :

1. le compte est actif (ni suspendu, ni bloqué, ni supprimé) ;
2. l'utilisateur a un droit **actif**, **dans sa période**, qui **couvre** l'unité (droit sur l'unité ou sur son cours) ;
3. si le droit est un droit **campus** : l'utilisateur et l'unité appartiennent à **la même institution**
   (isolation) **et** le campus est en phase `ACTIF` ou `LECTURE_SEULE` ;
4. si le droit est **public** (achat) mais que l'unité est un contenu **privé de campus** : refus
   (un contenu campus n'est jamais public).

Résultat : `DecisionLecture` = autorisée, ou refusée avec un motif (`COMPTE_NON_ACTIF`, `AUCUN_DROIT_ACTIF`,
`ISOLATION_INSTITUTION`, `CAMPUS_NON_LISIBLE`).

---

## 3. Technologies utilisées, et pourquoi

### Imposées par la répartition du développement

| Technologie | Rôle ici |
|---|---|
| **Java 21** | langage ; on utilise les *records* (classes immuables courtes) |
| **Spring Boot WebFlux** | serveur web **réactif** : les méthodes renvoient `Mono` (0 ou 1 résultat) ou `Flux` (0 à N) au lieu de bloquer un thread en attendant la base ou le réseau |
| **R2DBC + PostgreSQL** | accès **réactif** à la base : indispensable avec WebFlux (JDBC bloquerait les threads et annulerait l'intérêt) |
| **Liquibase** | versionne les changements de base de données (migrations) ; un dossier par module : `db/changelog/acces/` |
| **Architecture hexagonale** | séparation `domain` / `application` / `adapter`, voir section 4 |
| Tables préfixées `acces_` | règle commune : un module ne touche jamais aux tables d'un autre |

### Choisies pour ce lot (modifiables)

| Choix | Pourquoi |
|---|---|
| **Migration en YAML (format du projet)** | lisible par tous, et s'inclut dans n'importe quel changelog principal ; à remplacer par YAML/XML si M1 l'impose |
| **`R2dbcEntityTemplate`** au lieu d'un `ReactiveCrudRepository` | avec un identifiant UUID créé côté Java, la méthode `save()` de Spring Data croit que la ligne existe déjà et tente un `UPDATE` qui échoue. `insert()` et `update()` explicites évitent ce piège |
| **Identifiants externes en `String`** | les identifiants de l'utilisateur, de l'unité, de l'institution viennent d'autres modules ou du Kernel ; on ne présume pas de leur format |
| **JUnit 5 seul, sans bibliothèque en plus** | pas de dépendance à ajouter ; le « test de propriétés » est fait avec un `Random` à graine fixe (résultat reproductible) |
| **`Clock` injectée** | le service ne lit jamais l'heure directement : les tests fixent la date, comme exigé pour simuler les étapes de fin d'abonnement |

---

## 4. L'architecture hexagonale, expliquée simplement

Idée : **la règle métier au centre ne connaît ni Spring, ni la base, ni le web.** Tout ce qui est technique
est sur les bords, branché par des « prises » (les *ports*).

```
        monde extérieur (HTTP, autres modules)
                      |
              adapter/in/web              <- reçoit les requêtes REST
                      |
           application/port/in            <- "ce que le module sait faire" (prises d'entrée)
                      |
      application/service  (DroitAccesService)   <- orchestre
                      |
       domain  (DroitAcces, PolitiqueLecture)    <- les règles, sans Spring
                      |
           application/port/out           <- "ce dont le module a besoin" (prises de sortie)
                      |
              adapter/out/persistence     <- parle à PostgreSQL via R2DBC
```

**Règle de dépendance** : les flèches vont toujours vers le centre. Le `domain` n'importe rien de Spring.
Conséquence pratique : on a pu **compiler et tester la règle « peut lire ? » sans démarrer Spring ni la base**.

**Règle du projet** : un module n'appelle jamais les tables d'un autre ; il passe par un *port d'entrée*
(`application/port/in`) de l'autre module. C'est pourquoi `acces` demande ses informations à M3, M6 et M9
par des ports de sortie, sans jamais lire leurs tables.

---

## 5. Les fichiers, un par un

Racine : `src/main/java/com/yowyob/teachingeducation/acces/`

### `domain/` : les règles (aucune dépendance Spring)

| Fichier | Rôle |
|---|---|
| `DroitAcces` | le droit lui-même. Immuable : `revoquer()` renvoie un **nouvel** objet. Refuse à la construction les états impossibles (fin avant début, achat sur un contenu campus, révocation sans motif…) |
| `OrigineDroit` | `ACHAT`, `INSCRIPTION`, `CLASSE`, `CO_FORMATEUR` |
| `EtatDroit` | `ACTIF`, `REVOQUE` |
| `TypeCible` | `COURS` ou `UNITE` |
| `PhaseCampus` | phase de l'abonnement ; `lectureOuverteAuxMembres()` vaut vrai pour `ACTIF` et `LECTURE_SEULE` |
| `UniteRef` | ce que `acces` doit savoir d'une unité : son cours et son institution (nulle si contenu public) |
| `ContexteUtilisateur` | l'utilisateur connecté : son identifiant et son institution (nulle pour un compte public) |
| `PolitiqueLecture` | **la règle « peut lire ? »**, une fonction pure qui reçoit tout et renvoie une décision |
| `DecisionLecture`, `MotifRefus` | le résultat : autorisée, ou refusée avec un motif |
| `UniteInconnueException` | levée quand l'unité demandée n'existe pas |

### `application/` : ce que le module fait

| Fichier | Rôle |
|---|---|
| `port/in/AccorderDroitUseCase` | « créer un droit », **idempotent** : rejouer la même demande renvoie le droit déjà créé |
| `port/in/RevoquerDroitUseCase` | « révoquer » par référence (désinscription) ou « tout révoquer » (suppression de compte) |
| `port/in/VerifierLectureUseCase` | « cet utilisateur peut-il lire cette unité ? » |
| `port/out/DroitAccesRepositoryPort` | prise vers la base (enregistrer, retrouver, mettre à jour) |
| `port/out/CatalogueUnitesPort` | prise vers **M6** : unité -> cours et institution |
| `port/out/PhaseCampusPort` | prise vers **M3** : phase d'abonnement d'un campus |
| `port/out/CompteActifPort` | prise vers **M9** : le compte est-il actif ? |
| `service/DroitAccesService` | implémente les trois ports d'entrée en s'appuyant sur les ports de sortie et sur `PolitiqueLecture` |

### `adapter/` : la partie technique

| Fichier | Rôle |
|---|---|
| `adapter/out/persistence/DroitAccesEntity` | la ligne de la table `acces_droit` (traduction base <-> objet) |
| `adapter/out/persistence/DroitAccesR2dbcAdapter` | implémente `DroitAccesRepositoryPort` avec R2DBC. Seul fichier qui connaît la table |
| `adapter/in/web/DroitAccesController` | expose `GET /api/acces/unites/{uniteId}/autorisation` |
| `adapter/in/web/ContexteUtilisateurJwt` | lit l'utilisateur et son institution dans le jeton du Kernel |
| `AccesConfiguration` | fournit la `Clock` (horloge) si personne d'autre ne le fait |

### Base de données et tests

| Fichier | Rôle |
|---|---|
| `src/main/resources/db/changelog/acces/changelog.yaml` (changeSet `acces-001-droit`) | crée `acces_droit` |
| `src/test/.../domain/DroitAccesTest` | règles de l'objet droit |
| `src/test/.../domain/PolitiqueLectureTest` | règle « peut lire ? » + test de propriété sur 5 000 tirages |
| `src/test/.../application/DroitAccesServiceTest` | scénarios complets avec une base en mémoire |

---

## 6. La table `acces_droit` et ses garde-fous

Les règles du domaine sont **doublées par des contraintes SQL** : même si un bug contournait le code Java,
la base refuserait l'état impossible.

| Contrainte | Ce qu'elle garantit |
|---|---|
| `acces_droit_unique` sur *(utilisateur, cible_type, cible_id, origine, reference_origine)* | **un seul droit par paiement** (et par inscription), même si la confirmation arrive 5 fois ou en parallèle (RNF-03) |
| `acces_droit_institution_ck` | une inscription ou une classe a toujours une institution ; un achat n'en a jamais |
| `acces_droit_motif_ck` | un droit révoqué a un motif |
| `acces_droit_periode_ck` | la fin n'est jamais avant le début |
| index partiels `WHERE etat = 'ACTIF'` | la question « droits actifs de cet utilisateur » reste rapide (RNF-13) |

---

## 7. Comment les autres modules s'en servent

Les autres modules appellent les **ports d'entrée** (jamais la base).

**M7, après confirmation du paiement :**
```java
return accorderDroit.accorder(new AccorderDroitCommande(
        acheteurId, TypeCible.UNITE, uniteId,
        null,                     // pas d'institution : achat public
        OrigineDroit.ACHAT,
        paiementId,               // référence : rend l'opération idempotente
        null, null))              // début = maintenant, pas de fin
    .then();
```

**M4, à l'inscription d'un étudiant (un droit par cours de ses matières) :**
```java
accorderDroit.accorder(new AccorderDroitCommande(
        etudiantId, TypeCible.COURS, coursId, institutionId,
        OrigineDroit.INSCRIPTION, inscriptionId, null, null));
```
**M4, à la désinscription :**
```java
revoquerDroit.revoquerParReference(OrigineDroit.INSCRIPTION, inscriptionId, "désinscription");
```

**N'importe quel module, avant de servir un contenu :**
```java
verifierLecture.verifier(new ContexteUtilisateur(utilisateurId, institutionId), uniteId)
    .flatMap(decision -> decision.autorisee() ? servir() : refuser(decision.motif()));
```

> **Piège de la programmation réactive** : un `Mono` ne s'exécute que lorsqu'il est **souscrit**
> (en le retournant à Spring, ou avec `flatMap`/`then`). Appeler `accorder(...)` sans utiliser le résultat
> ne crée **aucun** droit.

---

## 8. Les tests

Ils vérifient les exigences du cahier des charges, pas seulement le code :

- **Idempotence (RNF-03)** : la même confirmation rejouée 5 fois crée un seul droit.
- **Isolation (RNF-06)** : jamais de lecture d'un contenu campus depuis une autre institution (test de
  propriété sur 5 000 combinaisons aléatoires, reproductible grâce à la graine fixe).
- **Fin d'abonnement (RF-ABO-02)** : lecture autorisée en `LECTURE_SEULE`, refusée en `BLOQUE`, **rétablie
  après renouvellement sans rien recréer**.
- **Désinscription** : tous les droits de l'inscription sont révoqués ; une seconde révocation ne fait rien.

Lancer : `mvn test` (Maven) ou `./gradlew test` (Gradle).

> Statut : la partie `domain` a été compilée et vérifiée (76 contrôles). Les classes qui utilisent Spring et
> Reactor n'ont pas pu être compilées dans l'environnement de rédaction ; **lancez les tests et signalez
> toute erreur de compilation**.

---

## 9. À brancher et à confirmer avant intégration

| Point | Action | Avec qui |
|---|---|---|
| `CatalogueUnitesPort` | écrire l'adaptateur qui interroge le module catalogue | M6 |
| `PhaseCampusPort` | écrire l'adaptateur qui lit la phase d'abonnement | M3 |
| `CompteActifPort` | écrire l'adaptateur sur la suspension de comptes | M9 |
| Nom de la revendication de l'institution dans le jeton | changer `REVENDICATION_INSTITUTION` dans `ContexteUtilisateurJwt` | M1 |
| Format du changelog Liquibase | convertir le `.sql` si YAML/XML imposé ; référencer le fichier dans le changelog principal | M1 |
| Documentation OpenAPI du contrôleur | ajouter les annotations selon la convention du projet | M1 |

---

## 10. Pour ajouter une fonctionnalité (méthode)

1. **Règle métier** : l'écrire dans `domain/` (sans Spring) et la tester par un test JUnit simple.
2. **Cas d'utilisation** : ajouter une méthode dans un port d'entrée, et l'implémenter dans `DroitAccesService`.
3. **Besoin extérieur** : si une donnée vient d'un autre module ou du Kernel, ajouter un **port de sortie**.
4. **Technique** : implémenter le port dans `adapter/`, et ajouter une migration Liquibase si la base change.
5. **Test** : un test de service avec la base en mémoire (voir `DroitAccesServiceTest`).

---

## 11. Petit glossaire

- **Port** : interface Java qui décrit un besoin ou un service, sans dire comment c'est réalisé.
- **Adaptateur** : classe qui réalise un port avec une technologie (R2DBC, REST, Kernel…).
- **Idempotent** : rejouer l'opération donne le même résultat qu'une seule fois.
- **`Mono<T>`** : un résultat qui arrivera plus tard (0 ou 1 valeur). **`Flux<T>`** : 0 à N valeurs.
- **Record** : classe Java 21 immuable déclarée en une ligne, avec constructeur et accesseurs générés.
- **Migration** : fichier qui modifie la base de façon versionnée et rejouable (Liquibase).
