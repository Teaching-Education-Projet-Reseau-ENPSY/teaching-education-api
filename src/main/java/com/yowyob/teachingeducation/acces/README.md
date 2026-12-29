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
| Awa achète l'unité A après un paiement Mobile Money confirmé | un droit d'origine `ACHAT` | événement de M7 (vente) |
| Un étudiant est inscrit à un programme | un droit `INSCRIPTION` sur les cours du programme | événement de M4 (campus) |
| Un étudiant est inséré dans une classe virtuelle | un droit `CLASSE` | à brancher avec M4 |
| Un co-formateur reçoit un cours à éditer | un droit `CO_FORMATEUR` sur le cours entier | événements `catalogue.co_formateur.attribue` / `retire` (M6), abonné `DroitsCoFormateur` |

Quand l'utilisateur ouvre un contenu, **le module `acces` décide** : autorisé ou refusé, et pourquoi.
(Cahier des charges : RF-APP-01 ; isolation entre institutions : RNF-06 ; idempotence : RNF-03.)

---

## 2. Les notions à connaître

- **Droit d'accès** : une ligne qui dit « cet utilisateur peut lire cette cible ». Il a une *origine*,
  une *cible*, un *état*, une *date de début*, une *date de fin* facultative, et un *motif* s'il est révoqué.
- **Cible** : un **cours entier** (accès campus) ou **une seule unité** (achat à l'unité).
- **État** : `ACTIF`, `SUSPENDU` (temporaire) ou `REVOQUE` (définitif). « Expiré » n'est pas un état stocké : un droit dont la date de fin est
  passée est simplement hors période, ce qui se calcule à chaque lecture (pas de tâche de nettoyage à écrire).
- **Référence d'origine** : ce qui a créé le droit (identifiant du paiement, de l'inscription, de la classe…).
  Elle sert à deux choses : ne jamais créer deux fois le même droit, et révoquer d'un coup tout ce qu'une
  inscription a créé.
- **Phase du campus** : l'étape de l'abonnement d'une institution (`ACTIF`, `LECTURE_SEULE`, `EXPORT`,
  `BLOQUE`, `ANONYMISE`). La fin d'abonnement **ne révoque aucun droit** : elle restreint seulement la
  lecture, ce qui permet à un renouvellement de tout rétablir sans rien recréer.

### La règle « peut lire ? » (fichier `PolitiqueLecture`)

Un compte actif lit sans droit un **aperçu public** (RF-VTE-01) et **son propre cours**. Sinon, dans cet ordre,
la première condition qui échoue refuse la lecture :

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
| **Migration en YAML (format du projet)** | lisible par tous, et s'inclut dans n'importe quel changelog principal ; c'est le format des autres modules |
| **`R2dbcEntityTemplate`** au lieu d'un `ReactiveCrudRepository` | avec un identifiant UUID créé côté Java, la méthode `save()` de Spring Data croit que la ligne existe déjà et tente un `UPDATE` qui échoue. `insert()` et `update()` explicites évitent ce piège |
| **Identifiants** | utilisateur, cours et unité en `String` (`varchar(64)`) ; institution en `UUID` (convention du projet) |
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
| `EtatDroit` | `ACTIF`, `SUSPENDU`, `REVOQUE` |
| `TypeCible` | `COURS` ou `UNITE` |
| `PhaseCampus` | phase de l'abonnement ; `lectureOuverteAuxMembres()` vaut vrai pour `ACTIF` et `LECTURE_SEULE` |
| `UniteRef` | ce que `acces` doit savoir d'une unité : son cours, son institution (nulle si contenu public), son aperçu et son auteur |
| `ContexteUtilisateur` | l'utilisateur connecté : son identifiant et son institution (nulle pour un compte public) |
| `PolitiqueLecture` | **la règle « peut lire ? »**, une fonction pure qui reçoit tout et renvoie une décision |
| `DecisionLecture`, `MotifRefus` | le résultat : autorisée, ou refusée avec un motif |

### `application/` : ce que le module fait

| Fichier | Rôle |
|---|---|
| `port/in/AccorderDroitUseCase` | créer un droit, **idempotent** |
| `port/in/SuspendreDroitUseCase` | geler et rouvrir les droits d'une référence |
| `port/in/RevoquerDroitUseCase` | révoquer définitivement |
| `port/in/SuivreInscriptionUseCase` | appliquer la vie d'une inscription campus |
| `port/in/VerifierLectureUseCase` | « l'utilisateur connecté peut-il lire cette unité ? » |
| `port/out/*` | base, catalogue (M6), phase du campus (M3), cours d'un programme (M4), compte actif |
| `service/DroitAccesService` | écritures sur les droits ; publie `acces.droit.revoque` |
| `service/InscriptionDroitsService` | inscriptions, y compris événements dans le désordre |
| `service/LectureService` | contrôle l'utilisateur avec `ContexteRequete` puis applique `PolitiqueLecture` |

### `adapter/` : la partie technique

| Fichier | Rôle |
|---|---|
| `adapter/out/persistence/DroitAccesEntity` | la ligne de la table `acces_droit` (traduction base <-> objet) |
| `adapter/out/persistence/DroitAccesR2dbcAdapter` | implémente `DroitAccesRepositoryPort` avec R2DBC. Seul fichier qui connaît la table |
| `adapter/in/web/DroitAccesController` | expose `GET /api/acces/unites/{uniteId}/autorisation` |
| `adapter/in/evenement/*` | abonnés : paiement confirmé, inscriptions, compte supprimé |
| `adapter/out/securite/CompteActifSuspensionsAdapter` | compte actif = pas de suspension en cours |
| `adapter/out/provisoire/*` | **provisoires**, en attendant M6, M3 et M4 |
| `adapter/out/persistence/EtatInscriptionR2dbcAdapter` | table `acces_inscription` |
| `AccesConfiguration` | fournit la `Clock` (horloge) si personne d'autre ne le fait |

### Base de données et tests

| Fichier | Rôle |
|---|---|
| `src/main/resources/db/changelog/acces/changelog.yaml` (changeSets `acces-001-droit`, `acces-002-inscription`) | crée `acces_droit` et `acces_inscription` |
| `src/test/.../domain/DroitAccesTest` | règles de l'objet droit |
| `src/test/.../domain/PolitiqueLectureTest` | règle « peut lire ? » + test de propriété sur 5 000 tirages |
| `src/test/.../application/DroitAccesServiceTest` | scénarios complets avec une base en mémoire |
| `src/test/.../integration/AccesIntegrationTest` | de bout en bout sur PostgreSQL (Docker requis) |

---

## 6. La table `acces_droit` et ses garde-fous

Les règles du domaine sont **doublées par des contraintes SQL** : même si un bug contournait le code Java,
la base refuserait l'état impossible.

| Contrainte | Ce qu'elle garantit |
|---|---|
| `uk_acces_droit_origine` sur *(utilisateur, cible_type, cible_id, origine, reference_origine)* | **un seul droit par paiement** (et par inscription), même si la confirmation arrive 5 fois ou en parallèle (RNF-03) |
| `ck_acces_droit_institution` | une inscription ou une classe a toujours une institution ; un achat n'en a jamais |
| `ck_acces_droit_motif` | un droit révoqué a un motif |
| `ck_acces_droit_periode` | la fin n'est jamais avant le début |
| index partiels `WHERE etat = 'ACTIF'` | la question « droits actifs de cet utilisateur » reste rapide (RNF-13) |

---

## 7. Comment les autres modules s'en servent

Ils **publient des événements** ; ils n'appellent pas ce module pour créer ou retirer un droit.

| Événement | Effet |
|---|---|
| `vente.paiement.confirme` | un droit par unité, ou sur le cours si cours complet |
| `campus.inscription.creee` | un droit par cours du programme |
| `campus.inscription.retiree` | révocation définitive |
| `campus.inscription.suspendue` / `reactivee` | gel / réouverture |
| `comptes.compte.supprime` | révocation de tous les droits |

Avant de servir un contenu, pendant une requête HTTP :

```java
verifierLecture.verifier(uniteId)
    .flatMap(decision -> decision.autorisee() ? servir() : refuser(decision.motif()));
```

---

## 8. Les tests

Ils vérifient les exigences du cahier des charges, pas seulement le code :

- **Idempotence (RNF-03)** : la même confirmation rejouée 5 fois crée un seul droit.
- **Isolation (RNF-06)** : jamais de lecture d'un contenu campus depuis une autre institution (test de
  propriété sur 5 000 combinaisons aléatoires, reproductible grâce à la graine fixe).
- **Fin d'abonnement (RF-ABO-02)** : lecture autorisée en `LECTURE_SEULE`, refusée en `BLOQUE`, **rétablie
  après renouvellement sans rien recréer**.
- **Désinscription** : tous les droits de l'inscription sont révoqués ; une seconde révocation ne fait rien.

Lancer : `mvn verify`, avec Docker démarré (sinon les tests d'intégration sont ignorés).

---

## 9. Reste à faire

| Point | Avec qui |
|---|---|
| Remplacer `CatalogueUnitesProvisoire` (rien n'est lisible tant qu'il est là) | M6 |
| Remplacer `PhaseCampusProvisoire` (lecture campus refusée) | M3 |
| Remplacer `CoursDuProgrammeProvisoire` : les événements d'inscription créée restent en échec ; les relancer ensuite | M4 |
| Droit `CLASSE` ; événements `institutions.*` ; unités ajoutées à un cours | M3, M4, M6 |
| Désactivation d'un formateur de campus : retirer ses attributions de co-formateur (M6) puis ses droits `CO_FORMATEUR` ; événement M3 à confirmer | M3, M6 |
| Brancher `StructureUnitesProvisoire` (découpage des unités) | M6 |
| Brancher `PrixUnitesProvisoire` (prix de base, poids de la progression) | M7 |
| Partenariats : le séquestre n'a que les parts `MERCHANT` et `PLATFORM`, les parts de partenaires sont à décider (section 13) | M8, M7, M1 |
| Liens signés et leur conciliation | M8 avec M9 |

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

---

## 12. Lot 2 : progression, avoirs, « Mes achats » (étape 3 du plan)

**Progression (modèle 7)** : une unité est découpée en éléments (pages, minutes, questions ; 1 pour un lien ou un fichier).
Les éléments vus forment un ensemble (`acces_progression_element`) : relire ne compte pas deux fois. Un
téléchargement, accepté explicitement et journalisé (`acces_telechargement`), vaut 100 %. La progression d'un
achat est la moyenne des unités pondérée par leurs prix de base (simple moyenne si tout est gratuit) : exemple 7.3 = 20 %.
Fichiers : `ProgressionUnite`, `UniteProgressee`, `CalculProgression`, `ProgressionService`, `ProgressionController`.

**Avoirs (règle 3.3, gardés : l'avoir sert de repli quand un remboursement partiel est impossible, K33b)** : un paiement converti en avoir (`vente.paiement.converti_en_avoir`) crédite l'apprenant ;
un paiement confirmé qui utilise de l'avoir (`avoirUtiliseXaf`) le débite. Tout passe par le registre en
partie double `acces_ecriture`, en ajout seul (un déclencheur SQL refuse UPDATE et DELETE ; correction par
écriture inverse). Clés `avoir-credit:<paiementId>` et `avoir-debit:<paiementId>` : rejouer ne change rien.
Le débit vérifie le solde sous un verrou par compte. `ConservationFlux` vérifie M = f + C + ΣQ + Nv + R.

**Routes** : `GET /api/acces/achats`, `GET /api/acces/unites/{id}/progression`, `POST .../progression/elements`,
`POST .../progression/telechargement`, `GET /api/acces/avoir`, `GET /api/acces/registre/controle` (administrateur).

---

## 13. Ventes par séquestre du Kernel (décision du 25/12/2026, `docs/kernel/sequestre.md`)

Chaque vente passe par un séquestre du Kernel, réparti entre le vendeur (`MERCHANT`) et la plateforme
(`PLATFORM`). À la libération, **le Kernel verse lui-même les parts** : la commission est prélevée sans que
nous facturions ni recouvrions rien. Pour M8, cela retire de la liste : les portefeuilles vendeurs (K30), les
versements aux vendeurs et leur seuil (K31, le vendeur retire sa part lui-même), la facture de commission.

**Le registre constate, il ne déplace aucun argent (K39).** À chaque séquestre libéré, il enregistre, en partie
double et en ajout seul : le prix, la part du vendeur (compte `REVENU_VENDEUR:<vendeurId>`), la part de la
plateforme (compte `COMMISSION_PLATEFORME`) et la date. Le prix doit valoir exactement part vendeur + part
plateforme, sinon l'événement est refusé (conservation, modèle 4.1). Relevés : `GET /api/acces/revenus/vendeurs/{id}`
(administrateur de la plateforme, administrateur de l'institution propriétaire de l'organisation, ou formateur pour son organisation personnelle : un simple membre de l'institution reçoit 403) et `GET /api/acces/revenus/plateforme`
(administrateur), avec `du` et `au` facultatifs.

**Remboursement.** Un séquestre remboursé avant libération n'est pas un revenu : la vente est annulée. Le
remboursement est toujours total (le Kernel ne sait pas rembourser une partie).

| Événement | Émetteur | Effet chez M8 |
|---|---|---|
| `vente.paiement.confirme` | M7 (une seule fois, séquestre tenu) | droit `ACHAT`, avoir utilisé (inchangé) |
| `vente.sequestre.libere` (proposé) | M7 | écritures du registre : vente, part vendeur, commission |
| `vente.paiement.rembourse` (proposé) | M7 | droit `ACHAT` révoqué, avoir restitué, vente annulée au registre si elle y figurait |

Charge proposée de `vente.sequestre.libere` : `sequestreId`, `paiementId`, `commandeId`, `vendeurId` (organisation
Yowyob du vendeur), `acheteurId`, `montantXaf`, `partVendeurXaf`, `partPlateformeXaf`, `libereLe`.
Clé d'idempotence `sequestre-libere:<sequestreId>`.

Charge proposée de `vente.paiement.rembourse` : `paiementId`, `commandeId`, `acheteurId`, `sequestreId`,
`montantXaf`, `avoirRestitueXaf` (0 si aucun avoir n'avait servi), `motif` (`ANNULATION` ou `CONTESTATION`),
`rembourseLe` ; facultatif : `lignes[]` (`coursId`, `uniteIds[]`, `coursComplet`) quand le paiement couvrait
plusieurs séquestres : seuls les droits de ces lignes sont révoqués. Clé `paiement-rembourse:<paiementId>`
(ou `paiement-rembourse:<paiementId>:<sequestreId>` s'il y a plusieurs séquestres).

**Vente gelée (contestée, pas encore tranchée).** Proposition : laisser le droit actif pendant le gel. Un gel
suivi d'un déblocage ne doit pas avoir privé l'acheteur de son cours ; un gel suivi d'un remboursement révoque
le droit de toute façon. Si l'équipe préfère suspendre, il suffit de deux abonnés qui appellent
`SuspendreDroitUseCase.suspendreParReference` / `reactiverParReference` (déjà en place) sur de nouveaux
événements `vente.paiement.gele` et `vente.paiement.degele`.

**Avoir et séquestre (décision du 27/12).** Avec le séquestre, l'avoir n'est plus utilisé pour les nouveaux achats
(M7 envoie `avoirUtiliseXaf` à 0 et ne publie plus `vente.paiement.converti_en_avoir`). Le code reste en place,
sans être appelé. `GET /api/acces/unites/{id}/progression` exige désormais le droit de lecture, comme les `POST`.
