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
- **Réservation** : table `vente_reservation`, une ligne par (acheteur, unité). Deux commandes en
  cours ne réservent pas la même unité (409 `UNITE_DEJA_RESERVEE`, CU28 3d). La réservation est
  libérée au règlement, à l'échec ou à l'expiration.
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
- **Prestataire** :
  - `teaching.vente.mode-paiement=SIMULE` (par défaut) : pour le développement et le jalon ; le
    numéro choisit le scénario (voir le contrat) ;
  - `KERNEL` : core PAYMENT (`PaiementKernel`).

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

## Points à confirmer avec le Kernel (matrice K27 à K29)

1. Noms exacts des champs de `POST /api/payments/checkout-sessions`, de
   `POST /guest-checkout/{id}/mobile-money` et de la réponse de `GET /checkout-sessions/{id}`.
   Tout est regroupé dans `PaiementKernel` ; les lectures acceptent plusieurs noms usuels.
2. Prise en charge de MTN et Orange Money, et existence d'un mode test.
3. Retrouver une session par sa référence, pour le cas d'une réponse perdue à la création. En
   attendant, un paiement sans session échoue quand sa commande n'est plus payable.

## Registre des opérations — domaines 10 et 11 (brouillon pour le jalon)

| Op. | Nature | Opération | Règle, erreurs | Test |
|---|---|---|---|---|
| 10-Q1 | Q | Offre publique d'un cours | 404 si non publié au catalogue | `VenteIntegrationTest.lOffreEstPubliqueSansJeton` |
| 10-C1 | C | Fixer les prix (vendeur) | déf. 2.1 ; 403, 409 `OFFRE_MODIFIEE_EN_PARALLELE`, 422 | `OffreTest`, `OffreVendeurTest`, `VenteServiceTest` |
| 10-Q2 | Q | Devis d'un panier | règles 2.5 à 2.7 ; 422 `ARTICLE_DEJA_POSSEDE`, `COURS_NON_DISPONIBLE`, `OFFRE_INDISPONIBLE`, `PROPRE_COURS` | `TarificationTest`, `TarificationProprietesTest` |
| 10-Q3 | Q | Ma situation sur un cours (complément) | règle 2.6 | `VenteServiceTest.quelQueSoitLOrdre…` |
| 11-C1 | C | Valider un devis (commande) | 409 `PRIX_GARANTI_EXPIRE`, `DROITS_MODIFIES`, `UNITE_DEJA_RESERVEE` ; rejouée : 200 | `VenteServiceTest`, `VenteIntegrationTest` |
| 11-C2 | C | Payer une commande | clé d'idempotence ; 409 `COMMANDE_NON_PAYABLE` | `payerDeuxFois…`, `unPrestataireInjoignable…` |
| 11-C3 | C | Vérifier un paiement (retour) | confirmé une seule fois ; anomalie si incohérent | `cinqConfirmations…`, `unDebitIncoherent…` |
| 11-E1 | E | `vente.paiement.confirme` | même transaction que PAYEE | `cinqConfirmationsNeCreentQuUnEvenement…` |
| 11-E2 | E | `vente.paiement.converti_en_avoir` | règle 3.3 | `unDebitTardif…DevientUnAvoir` |
| 11-J1 | J | Rapprochement toutes les 15 min | INITIE → INCONNU → CONFIRME/ECHOUE | `sansNouvelleLePaiementDevientInconnu…` |
| 11-J2 | J | Expiration à 24 h | libère unités et avoir | `uneCommandeNonPayeeExpire…` |
| 11-Q1 | Q | Mes commandes, une commande, une facture | 404 pour un autre acheteur | `lesAchatsDUnAutreSontIntrouvables` |
