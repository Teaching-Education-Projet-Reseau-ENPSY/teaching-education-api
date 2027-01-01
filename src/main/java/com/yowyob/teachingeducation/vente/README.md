# Module vente (M7) — offres, tarification dégressive, commandes, paiement par séquestre

Second : M8. Contrat : [`docs/contrats/vente.yaml`](../../../../../../../docs/contrats/vente.yaml).
Calculs : « Modèle mathématique de la solution », chapitre 2 (tarification). Paiement :
[`docs/kernel/sequestre.md`](../../../../../../../docs/kernel/sequestre.md), matrice K27 à K32.

## Ce que fait le module

| Cas | Route | Où |
|---|---|---|
| Qui encaisse (lecture) | `GET /api/vente/vendeur` | `VendeurService`, `CompteVendeur` |
| CU35 Fixer les prix | `PUT /api/vente/cours/{id}/offre`, `GET /api/public/vente/cours/{id}/offre` | `OffreService`, `OffreVendeur` |
| CU28 Acheter (devis) | `POST /api/vente/devis` | `AchatService`, `Tarification` |
| CU29 Proposer le cours complet | `proposerCoursComplet` dans le devis | `Tarification.devis` |
| CU30 Passer au cours complet | article `coursComplet: true` ; `GET /api/vente/cours/{id}/ma-situation` | `AchatService` |
| CU28 Commande | `POST /api/vente/commandes` | `AchatService`, `Commande` |
| CU10 Payer (séquestre) | `POST /api/vente/commandes/{id}/paiement/code`, `POST /api/vente/commandes/{id}/paiement` | `PaiementService`, `ReglementCommandes` |
| Suivi, facture | `GET /api/vente/commandes/{id}/paiement`, `GET /api/vente/paiements/{id}`, `GET /api/vente/commandes/{id}/facture` | `PaiementService`, `AchatService` |
| Administration | `GET /api/vente/admin/paiements?etat=…` | `PaiementService` |
| Rattrapage (toutes les 5 min, paiement relu après 2 min), expiration (24 h) | tâches planifiées | `TachesVente` |

## Le paiement par séquestre

```
demande du code ──▶ PREPARE ──code soumis (1 seule tentative)──▶ EN_COURS ──séquestre tenu──▶ TENU
                                                                   │                          │
                    code refusé, solde insuffisant, aucun séquestre ▼                          ▼ vérification
                                                              ABANDONNE          LIBERATION ──▶ LIBERE
                                                         (commande payable)   REMBOURSEMENT ──▶ REMBOURSE
```

- **Parts** (`PartsSequestre`) : `PLATFORM` = prix × commission de la plateforme (paramètre
  commercial, `LireParametresCommerciauxUseCase`), en `BigDecimal`, arrondi à l'unité, demi vers le
  haut ; `MERCHANT` = prix − `PLATFORM`. Parts ET taux sont **figés** dans le paiement de la commande
  (`taux_commission`) : la même requête sert à la demande du code et à la mise en séquestre, et un
  changement du taux par M9 ne touche pas une commande en cours.
- **Qui encaisse** : jamais choisi par le vendeur. Cours d'une institution : organisation Kernel de
  l'institution (port de M3, **en attente** : d'ici là, ces cours ne sont pas vendables). Formateur
  indépendant : organisation du jeton de sa session, retenue à son premier prix, refusée si c'est
  celle d'une institution (`LireOrganisationInstitutionUseCase`).
- **Portefeuilles** : acheteur par `GET /wallets/mine` (son jeton) ; vendeur par
  `GET /wallets/owner/{organisation}`, vérifié à chaque prix et de nouveau à chaque paiement ;
  plateforme par `VENTE_PORTEFEUILLE_PLATEFORME`.
- **Vente désactivée** (mode KERNEL) sans portefeuille de la plateforme ou sans compte de service :
  503 `VENTE_DESACTIVEE`, aucun séquestre. Le compte de service se connecte avec ses identifiants
  (`VENTE_COMPTE_SERVICE_*`), garde son jeton et le renouvelle (`CompteServiceKernel`) ;
  `VENTE_JETON_COMPTE_SERVICE` ne sert qu'au dépannage en développement.
- **États et erreurs du Kernel** : rien n'est supposé (noms configurables `VENTE_STATUTS_*`,
  `VENTE_ERREURS_*`). État relu non reconnu : ni libération, ni remboursement, ni abandon ; journalisé
  et relu par le rattrapage. Erreur non reconnue : échec générique (`PAIEMENT_REFUSE`). Une création,
  une libération ou un remboursement acceptés (2xx) valent par eux-mêmes.
- **Un seul vendeur par panier** : un séquestre par vendeur (le remboursement est toujours total),
  et un code par séquestre. 422 `PANIER_PLUSIEURS_VENDEURS`.
- **Une seule tentative par commande** : `EN_ATTENTE → PAIEMENT_EN_COURS` par mise à jour
  conditionnelle, dans la même transaction que `PREPARE → EN_COURS`. Double clic : 409.
- **Avant tout POST /escrows**, on relit le séquestre de la commande : déjà là, il est repris, jamais
  doublé ; relecture impossible, rien n'est envoyé.
- **Jamais de nouvel essai d'un POST d'argent** (le socle ne rejoue pas les POST). Échec ou réponse
  perdue : on relit `GET /escrows?subjectType=TE_COMMANDE&subjectId=<commande>`. Tenu : on continue
  avec lui ; absent : tentative abandonnée, la commande redevient payable. Relecture impossible : le
  paiement reste `EN_COURS` et la tâche de rattrapage tranche.
- **Séquestre tenu**, en une transaction : paiement `TENU`, commande `PAYEE`,
  `vente.paiement.confirme` (une fois). M8 crée le droit.
- **Facture à la libération** (cahier v2, CU28 et CU10), dans la transaction qui enregistre `LIBERE`.
  Un remboursement n'est possible qu'avant la libération : une commande remboursée n'a jamais de
  facture. Une facture émise ne se supprime ni ne se modifie (un remboursement après facture
  demanderait une facture d'avoir ; ce cas n'existe pas avec la règle actuelle).
- **Vérification avant libération**, sous le verrou PostgreSQL de l'acheteur : il ne possède pas
  déjà ces unités par une autre commande libérée (ou en libération), et le cours est toujours
  publié. La décision (`LIBERATION` ou `REMBOURSEMENT`) est enregistrée AVANT l'appel au Kernel et
  n'est jamais changée ; une seule voie (requête ou rattrapage) appelle le Kernel.
- **Libération / remboursement** : `POST /escrows/{id}/release` ou `/refund` avec le compte de
  service. Réponse perdue : on relit le séquestre ; s'il est déjà libéré (remboursé), on enregistre
  `LIBERE` (`REMBOURSE`) et on publie `vente.sequestre.libere` (`vente.paiement.rembourse`), une fois.
- **Tâche de rattrapage**, filet de sécurité (la relecture se fait d'abord tout de suite, dans la
  requête, CU10 5a). Toutes les 5 minutes (`teaching.vente.rattrapage`), lot de 100, file triée par
  dernière vérification : paiement `EN_COURS` depuis plus de 2 minutes (`teaching.vente.delai-rattrapage`)
  → RELU (GET du séquestre, jamais de nouvelle demande de paiement), même après l'expiration de la
  commande ; `LIBERATION`, `REMBOURSEMENT` → séquestre RELU avant tout envoi (déjà libéré ou remboursé :
  constaté ; encore tenu : ordre envoyé ; inconnu ou gelé : rien n'est envoyé, alerte) ; `TENU` → décidé
  puis mené.
- **Abandon** d'une tentative seulement sur un refus certain du Kernel (4xx sauf 408, 409, 429). Une
  erreur incertaine (délai, 5xx, 409) sans séquestre relu laisse le paiement `EN_COURS`
  (409 `PAIEMENT_A_VERIFIER`) : la tâche de rattrapage tranche après le délai.
- **Montant et parts vérifiés** : un séquestre (créé ou relu) dont le montant ou les parts diffèrent du
  paiement n'est jamais tenu ; il est remboursé (motif `PANNE`), alerte au journal, et la commande
  redevient payable. Même chose pour un séquestre trouvé après l'abandon de la tentative.
- **Remboursement par un administrateur** : `POST /api/vente/admin/paiements/{id}/rembourser`, avant
  libération seulement (paiement `TENU`, ou `LIBERATION` dont le séquestre est encore tenu au Kernel),
  motif `PANNE`.
- **codePreview** du Kernel jamais transmis en mode KERNEL (seul le Kernel simulé donne un indice).
- **Commande gratuite** (passage au cours complet déjà payé) : montant 0 calculé par le serveur sur le
  devis revalidé ; payée d'emblée, sans séquestre ni code ; trace : paiement `LIBERE` à 0 et facture à
  0 F ; `vente.paiement.confirme` à 0 (M8 crée les droits) ; pas de `vente.sequestre.libere`.
- **Plus d'avoir** (27/12) : `avoirUtilise` vaut 0, `vente.paiement.converti_en_avoir` n'est plus
  publié. Les tables `vente_paiement` (ancien Mobile Money, numéros de téléphone) et
  `vente_avoir_mouvement` sont supprimées (changeSet `vente-007`, aucune clé étrangère vers elles).

## Autres choix de conception

- **Prix** : `Tarification` applique V̄(X) en entiers exacts (`BigInteger`), arrondi sur la valeur et
  jamais sur l'achat. Tests de propriétés T1 à T6 : `TarificationProprietesTest`.
- **Ce que l'apprenant détient** (X, D) est lu dans ses commandes payées (une commande remboursée
  ne compte plus) : le module n'a pas besoin de M8 pour calculer un prix.
- **Devis** : prix garanti 15 minutes, empreinte des droits ; 409 `DROITS_MODIFIES` si elle change.
- **Une commande en cours par cours** : table `vente_reservation`, clé (acheteur, cours), 409
  `COMMANDE_EN_COURS`. Pas de commande pour une unité en cours de paiement dans une autre commande.
- **Vendeur sans portefeuille** : pas d'offre (422 `VENDEUR_SANS_PORTEFEUILLE`).
  `GererVendeurUseCase.peutVendre(vendeurId, institutionId)` est offert à M6, à appeler avant de
  publier un cours public payant.
- **Mode** : `VENTE_MODE_PAIEMENT` obligatoire. `SIMULE` : séquestre simulé au même format (le code
  choisit le scénario, voir le contrat) ; `KERNEL` : `PaiementKernel`.
- **Compte supprimé** : dès qu'aucun paiement n'est en cours, l'identifiant est remplacé par un
  alias anonyme et le portefeuille de l'acheteur effacé ; sinon l'événement est représenté plus tard.

## Intégration avec les autres membres

- **M6 (catalogue)** : projection des cours (avec `institutionId`) à partir de
  `catalogue.cours.publie` et `catalogue.cours.retire`. M6 appelle `GererVendeurUseCase.peutVendre`
  avant de publier un cours public payant et quand un prix est fixé.
- **M2 (web)** : empêcher dès l'ajout au panier un cours d'un autre vendeur (« Votre panier contient
  déjà un cours d'un autre vendeur ») ; le serveur répond de toute façon 422
  `PANIER_PLUSIEURS_VENDEURS`.
- **M8 (accès, registre)** : `vente.paiement.confirme` (droit ACHAT, référence = paiementId),
  `vente.sequestre.libere` (registre : part vendeur, commission), `vente.paiement.rembourse`
  (révocation, vente annulée). Un seul séquestre par paiement : `lignes` est omis du remboursement.
- **M9 (notifications)** : peut s'abonner à `vente.paiement.confirme`.
- **M9 (plateforme)** : le taux de commission vient de `LireParametresCommerciauxUseCase`.
- **M3 (institutions)** : port de lecture « institution → `organisationKernelId` » demandé à M3 ;
  il se branche dans `OrganisationsInstitutions.organisationDeLInstitution`.

## À obtenir de Yowyob, puis à relever au premier essai (docs/kernel/sequestre.md)

1. Compte de service et sa connexion → `VENTE_COMPTE_SERVICE_URL_JETON`, `_IDENTIFIANT`, `_SECRET`.
2. Portefeuille de la plateforme → `VENTE_PORTEFEUILLE_PLATEFORME`.
3. Noms des états d'un séquestre → `VENTE_STATUTS_*` ; `errorCode` d'un code refusé et d'un solde
   insuffisant → `VENTE_ERREURS_*`.
4. Un second `POST /escrows` pour la même commande est-il refusé ? Nos protections n'en dépendent pas.

## Registre des opérations — domaines 10 et 11

| Op. | Nature | Opération | Règle, erreurs | Test |
|---|---|---|---|---|
| 10-Q1 | Q | Offre publique d'un cours | 404 si non publié au catalogue | `VenteIntegrationTest.lOffreEstPubliqueSansJeton` |
| 10-C0 | C | Organisation d'encaissement (au premier prix) | 422 `VENDEUR_SANS_PORTEFEUILLE`, `ORGANISATION_D_INSTITUTION` | `unVendeurSansPortefeuille…`, `lOrganisationDUneInstitution…`, `unCoursDInstitution…` |
| 10-C1 | C | Fixer les prix (vendeur) | déf. 2.1 ; 403, 409, 422 (dont `VENDEUR_SANS_PORTEFEUILLE`) | `OffreTest`, `OffreVendeurTest`, `VenteServiceTest` |
| 10-Q2 | Q | Devis d'un panier | règles 2.5 à 2.7 ; 422 `PANIER_PLUSIEURS_VENDEURS`, `ARTICLE_DEJA_POSSEDE`… | `TarificationTest`, `unPanierDePlusieursVendeursEstRefuse` |
| 10-Q3 | Q | Ma situation sur un cours (complément) | règle 2.6 | `quelQueSoitLOrdre…` |
| 11-C1 | C | Valider un devis (commande) | 409 `PRIX_GARANTI_EXPIRE`, `DROITS_MODIFIES`, `COMMANDE_EN_COURS` | `uneSeuleCommandeEnAttenteParCours` |
| 11-C2 | C | Demander le code | parts arrondies et figées ; 422 `PORTEFEUILLE_ABSENT`, `VENDEUR_SANS_PORTEFEUILLE` | `PartsSequestreTest`, `lesPartsSontArrondies…` |
| 11-C3 | C | Payer avec le code | une tentative ; jamais rejoué ; 409, 422 `CODE_REFUSE`, `SOLDE_INSUFFISANT` | `unDoubleClic…`, `uneReponsePerdue…`, `unCodeRefuse…`, `unSoldeInsuffisant…` |
| 11-C4 | C | Vérifier puis libérer ou rembourser | verrou de l'acheteur ; décision avant l'appel | `deuxCommandesDeLaMemeUnite…`, `deuxSequestresDeLaMemeUnite…`, `unCoursRetire…` |
| 11-E1 | E | `vente.paiement.confirme` | même transaction que TENU | `unSequestreTenu…`, `unPaiementDejaPaye…` |
| 11-E2 | E | `vente.sequestre.libere` | après release ; une fois | `uneLiberationAReponsePerdue…` |
| 11-E3 | E | `vente.paiement.rembourse` | après refund ; une fois | `deuxCommandesDeLaMemeUnite…` |
| 11-J1 | J | Rattrapage toutes les 5 min | EN_COURS > 2 min relu, même expiré ; décisions relues puis menées | `unPlantageApresLaMiseEnSequestre…`, `desPaiementsSansReponseNeBloquentPas…` |
| 11-J2 | J | Expiration à 24 h | libère les cours | `uneCommandeNonPayeeExpire…` |
| 11-Q1 | Q | Mes commandes, un paiement, une facture | 404 pour un autre acheteur | `lesAchatsDUnAutreSontIntrouvables` |
| 11-Q2 | Q | Paiements par état (administrateur) | 403 sinon | `seulLAdministrateurVoitLesPaiementsParEtat` |
