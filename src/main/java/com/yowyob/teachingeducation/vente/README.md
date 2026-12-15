# Module vente (M7) — offres, tarification dégressive, commandes, paiement

Second : M8. Contrat : [`docs/contrats/vente.yaml`](../../../../../../../docs/contrats/vente.yaml).
Calculs : « Modèle mathématique de la solution », chapitres 2 (tarification) et 3 (paiement définitif).

## Ce que fait le module

| Cas | Route | Où |
|---|---|---|
| CU35 Fixer les prix | `PUT /api/vente/cours/{id}/offre`, `GET /api/public/vente/cours/{id}/offre` | `OffreService`, `OffreVendeur` |
| CU28 Acheter (devis) | `POST /api/vente/devis` | `AchatService`, `Tarification` |
| CU29 Proposer le cours complet | `proposerCoursComplet` dans le devis | `Tarification.devis` |
| CU30 Passer au cours complet | article `coursComplet: true` ; `GET /api/vente/cours/{id}/ma-situation` | `AchatService` |
| CU28 Commande | `POST /api/vente/commandes` | `AchatService`, `Commande` |
| CU10 Payer | `POST /api/vente/commandes/{id}/paiements`, `POST /api/vente/paiements/{id}/verification` | `PaiementService`, `ReglementCommandes` |
| Factures, avoir | `GET /api/vente/commandes/{id}/facture`, `GET /api/vente/avoir` | `AchatService` |
| Rapprochement (15 min), expiration (24 h) | tâches planifiées | `TachesVente` |

## Choix de conception

- **Prix** : `Tarification` applique V̄(X) en entiers exacts (`BigInteger`), arrondi sur la valeur et
  jamais sur l'achat. Tests de propriétés T1 à T6 : `TarificationProprietesTest` (3 000 offres
  aléatoires, graine fixe).
- **Ce que l'apprenant détient** (X, D) est lu dans ses commandes payées : le module n'a pas besoin
  de M8 pour calculer un prix.
- **Devis** : prix garanti 15 minutes. Il retient une empreinte des droits de l'apprenant ; si elle
  change avant la commande (achat concurrent), on obtient 409 `DROITS_MODIFIES` (CU28 3c).
- **Une commande en attente par cours** : table `vente_reservation`, clé (acheteur, cours), 409
  `COMMANDE_EN_COURS`. Le devis ne compte que les achats payés : sans cette règle, plusieurs
  commandes créées avant d'en payer une seule dépasseraient ensemble le prix du cours complet. La
  réservation est libérée au règlement, à l'échec ou à l'expiration.
- **Débit tardif** : une commande n'est honorée que si la situation de l'acheteur sur chacun de ses
  cours n'a pas changé depuis le devis (empreinte gardée dans chaque ligne). Sinon elle est
  compensée en avoir. C'est plus strict que « aucune unité déjà détenue », et c'est ce qui garde
  D = V̄(X) ≤ P. Les confirmations d'un même acheteur sont sérialisées par un verrou PostgreSQL.
- **Demande de débit** :
  1. réservation en base, par une mise à jour conditionnelle : un double clic ne déclenche qu'une
     demande ;
  2. création de la session chez le prestataire et enregistrement de son identifiant ;
  3. demande du débit.

  Si la réponse du débit se perd, la session est connue et le rapprochement retrouve le débit.
- **File de rapprochement** : triée par date de dernière vérification (`verifie_le`). Les débits
  incohérents passent en `ANOMALIE`, sortent de la file et sont listés pour l'administrateur.
- **Idempotence (T11)** :
  - un devis donne une seule commande (`uk_vente_commande_devis`) ;
  - une commande a un seul paiement (clé `commande-<id>`, transmise au prestataire) ;
  - toute transition d'état est conditionnelle (`UPDATE ... WHERE etat = ...`) ;
  - l'événement porte une clé déterministe ;
  - un avoir est unique par paiement (ou par commande) et par motif ;
  - une facture est unique par commande.
- **Transactions** : les appels au prestataire sont faits hors transaction ; leur effet (paiement
  confirmé, commande payée, facture, événement) est appliqué dans une seule transaction
  (`TransactionalOperator`).
- **Paiement définitif** (règle 3.1) : aucun remboursement. Un débit confirmé que la commande ne
  peut plus honorer (expirée avec unités acquises entre-temps, cours retiré, débit en double)
  devient un **avoir** (règle 3.3). L'avoir est déduit automatiquement de la commande suivante,
  sur n'importe quel cours. Si l'avoir couvre tout, la commande est payée d'emblée (opérateur
  `AVOIR`).
- **Prestataire** : `VENTE_MODE_PAIEMENT` est OBLIGATOIRE, sans valeur par défaut. Sans lui,
  l'application refuse de démarrer (sinon tous les cours seraient gratuits en production).
  - `SIMULE` : pour le développement, les tests (`src/test/resources/application.properties`) et
    le jalon ; le numéro choisit le scénario (voir le contrat) ;
  - `KERNEL` : core PAYMENT (`PaiementKernel`).
- **Offre** : mode de vente `COMPLET`, `UNITES` ou `MIXTE`, et unités en aperçu public. L'aperçu
  est servi par M6 (lecture du contenu), à confirmer avec M6 et M8.
- **Cours complet** (règle 2.6) : un achat du cours complet rend acquises les unités ajoutées plus
  tard au cours (elles sont « déjà possédées » au devis ; M8 ouvre les droits).
- **Factures** : numérotation continue, par un compteur verrouillé dans la transaction. La facture
  PDF par vendeur envoyée par e-mail (RF-VTE-07, Should) reste à faire avec M9.
- **Compte supprimé** : dès qu'aucun paiement n'est en cours, l'identifiant est remplacé par un
  alias anonyme ; sinon l'événement est représenté plus tard par le relais.

## Intégration avec les autres membres

- **M6 (catalogue)** : le module tient une projection des cours publiés à partir de
  `catalogue.cours.publie` (coursId, version, vendeurId, unites[]) et `catalogue.cours.retire`.
  **Il faut que M6 publie ces événements** : sans eux, aucun cours n'est vendable. Le vendeur ne
  peut fixer ses prix qu'une fois le cours publié. Variante possible : M6 publie aussi un événement
  à la soumission.
- **M8 (accès, registre)** : s'abonne à `vente.paiement.confirme` (droits d'origine ACHAT, une
  ligne par unité de `sousCommandes[].unites`, référence = paiementId ; écritures du registre par
  sous-commande) et à `vente.paiement.converti_en_avoir` (écriture AVOIR). Un `coursComplet: true`
  dans `lignes[]` signale que les unités ajoutées plus tard au cours sont acquises sans frais.
- **M9 (notifications)** : peut s'abonner à `vente.paiement.confirme` pour envoyer la facture.
- **M2 (comptes)** : `comptes.compte.supprime` efface les numéros Mobile Money et les devis ;
  commandes et factures sont conservées.

## À confirmer avec le Kernel AVANT d'activer le mode KERNEL (matrice K27 à K29)

1. Noms exacts des champs de `POST /api/payments/checkout-sessions`, de
   `POST /guest-checkout/{id}/mobile-money` et de la réponse de `GET /checkout-sessions/{id}`.
   Tout est regroupé dans `PaiementKernel` ; les lectures acceptent plusieurs noms usuels.
2. **Renvoi de notre référence** dans la session : sans elle, chaque débit serait classé en
   anomalie.
3. **Respect de la clé d'idempotence** à la création de session.
4. Prise en charge de MTN et Orange Money, et existence d'un mode test.

## Registre des opérations — domaines 10 et 11 (brouillon pour le jalon)

| Op. | Nature | Opération | Règle, erreurs | Test |
|---|---|---|---|---|
| 10-Q1 | Q | Offre publique d'un cours | 404 si non publié au catalogue | `VenteIntegrationTest.lOffreEstPubliqueSansJeton` |
| 10-C1 | C | Fixer les prix (vendeur) | déf. 2.1 ; 403, 409 `OFFRE_MODIFIEE_EN_PARALLELE`, 422 | `OffreTest`, `OffreVendeurTest`, `VenteServiceTest` |
| 10-Q2 | Q | Devis d'un panier | règles 2.5 à 2.7 ; 422 `ARTICLE_DEJA_POSSEDE`, `COURS_NON_DISPONIBLE`, `OFFRE_INDISPONIBLE`, `PROPRE_COURS` | `TarificationTest`, `TarificationProprietesTest` |
| 10-Q3 | Q | Ma situation sur un cours (complément) | règle 2.6 | `VenteServiceTest.quelQueSoitLOrdre…` |
| 11-C1 | C | Valider un devis (commande) | 409 `PRIX_GARANTI_EXPIRE`, `DROITS_MODIFIES`, `COMMANDE_EN_COURS` ; rejouée : 200 | `uneSeuleCommandeEnAttenteParCours` (service et intégration) |
| 11-C2 | C | Payer une commande | réservation de la demande, session avant débit ; 409 `COMMANDE_NON_PAYABLE`, `PAIEMENT_DEJA_EN_COURS` | `unDoubleClicNeDeclencheQuUneDemandeDeDebit`, `laSessionEstEnregistreeAvantLeDebit…` |
| 11-C3 | C | Vérifier un paiement (retour) | confirmé une seule fois, verrou par acheteur ; ANOMALIE si incohérent | `cinqConfirmations…`, `deuxConfirmationsSimultanees…`, `unDebitIncoherent…` |
| 11-Q2 | Q | Paiements en anomalie (administrateur) | 403 sinon | `unDebitIncoherentPasseEnAnomalie…` |
| 11-E1 | E | `vente.paiement.confirme` | même transaction que PAYEE | `cinqConfirmationsNeCreentQuUnEvenement…` |
| 11-E2 | E | `vente.paiement.converti_en_avoir` | règle 3.3 | `unDebitTardif…DevientUnAvoir` |
| 11-J1 | J | Rapprochement toutes les 15 min | INITIE → INCONNU → CONFIRME/ECHOUE ; file triée par dernière vérification | `sansNouvelleLePaiementDevientInconnu…`, `desPaiementsSansReponseNeBloquentPas…` |
| 11-J2 | J | Expiration à 24 h | libère unités et avoir | `uneCommandeNonPayeeExpire…` |
| 11-Q1 | Q | Mes commandes, une commande, une facture | 404 pour un autre acheteur | `lesAchatsDUnAutreSontIntrouvables` |
