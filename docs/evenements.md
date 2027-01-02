# Événements entre modules — mode d'emploi et catalogue

Socle fourni par M1 (`shared/evenement`). Exigence du jalon du 29 janvier : **« une confirmation
rejouée ne crée pas de second droit »**. Ce mécanisme la garantit, à condition de suivre les
quatre règles ci-dessous.

## 1. Quand utiliser un événement plutôt qu'un appel direct

| Besoin | Moyen |
|---|---|
| Lire une donnée d'un autre module, maintenant (« l'étudiant est-il inscrit ? ») | appel de son **port d'entrée** (`application.port.in`) |
| Un fait de mon module doit déclencher un effet dans un autre (« paiement confirmé → créer les droits ») | **événement** |

Un événement découple les modules : M7 ne connaît pas M8 ; si M8 est en panne, le paiement reste
confirmé et les droits seront créés dès que M8 répondra.

## 2. Garanties du socle

- **Publication atomique (boîte d'envoi).** L'événement est une ligne de `socle_evenement_sortant`
  écrite dans la **même transaction** que le changement d'état. Transaction annulée → pas
  d'événement. Transaction validée → l'événement sera livré, même après un redémarrage.
- **Publication unique.** Chaque événement porte une **clé d'idempotence** unique. Une seconde
  publication avec la même clé est ignorée (`publier` renvoie `false`).
- **Traitement unique par abonné (boîte de réception).** Avant d'appeler un abonné, le relais écrit
  un accusé `(evenement_id, abonne)` dans `socle_evenement_traite`, **dans la même transaction que
  les écritures de l'abonné**. Un événement relivré (panne, deux instances) n'a donc qu'un effet.
- **Nouvel essai.** Si un abonné échoue, ses écritures sont annulées et l'événement est représenté
  après 5 s, 10 s, 20 s… (plafond 1 h). Les abonnés qui avaient réussi ne sont pas rappelés. Après
  `teaching.evenements.tentatives-max` échecs (10), l'événement passe en **ECHEC** :
  `SupervisionEvenements.enEchec()` le liste, `relancer(id)` le remet dans la file.
- **Plusieurs instances de l'API.** Le relais réserve les événements avec `FOR UPDATE SKIP LOCKED` :
  deux instances ne livrent jamais le même événement en même temps.
- **Délai.** Le relais passe toutes les 2 s : un abonné reçoit l'événement en quelques secondes.

Tout cela est vérifié par `EvenementsIntegrationTest` (vraie base PostgreSQL).

## 3. Publier (module émetteur)

```java
@Transactional
public Mono<Paiement> confirmer(UUID paiementId, ...) {
    return paiements.trouver(paiementId)
            // 1. Transition d'état idempotente : si le paiement est déjà CONFIRME, ne rien refaire.
            .flatMap(p -> p.estConfirme() ? Mono.just(p) : paiements.enregistrer(p.confirmer())
                    // 2. Publier DANS la même transaction, avec une clé déterministe.
                    .flatMap(confirme -> evenements.publier(EvenementAPublier.de(
                                    "vente.paiement.confirme",
                                    "paiement-confirme:" + confirme.id(),
                                    null,
                                    new PaiementConfirme(confirme.id(), confirme.commandeId(), ...)))
                            .thenReturn(confirme)));
}
```

Injectez `PublicationEvenements`. La charge est un **record** de votre module (sérialisé en JSON).

## 4. S'abonner (module récepteur)

Un bean dans `adapter/in/evenement` de votre module :

```java
@Component
class DroitsApresPaiement implements AbonneEvenement {

    private final AttribuerDroitsUseCase droits;

    @Override public String nom() { return "acces.droits-apres-paiement"; }   // stable, jamais renommé
    @Override public Set<String> types() { return Set.of("vente.paiement.confirme"); }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        PaiementConfirme p = evenement.charge(PaiementConfirme.class);   // record de VOTRE module
        return droits.attribuerApresAchat(p.commandeId(), p.acheteurId(), p.unites());
    }
}
```

- Le record de lecture est déclaré **dans le module récepteur**, avec les seuls champs utiles : pas
  de dépendance de code vers le module émetteur. Les champs inconnus sont ignorés.
- `traiter` s'exécute **hors requête HTTP** : pas de `ContexteRequete`. Appelez un port interne
  qui ne vérifie pas l'utilisateur courant (comme `ouvrirApresControle` chez M9).
- Une erreur dans `traiter` annule tout et provoque un nouvel essai : ne l'avalez pas.

## 5. Les quatre règles

1. **Publier dans la transaction** du changement d'état (`@Transactional` sur la méthode de service).
2. **Clé d'idempotence déterministe**, tirée du fait métier : `paiement-confirme:<paiementId>`,
   `inscription-creee:<inscriptionId>`. Jamais un `UUID.randomUUID()`.
3. **Transition d'état idempotente** chez l'émetteur : un deuxième « confirmer » sur un paiement
   déjà confirmé ne fait rien.
4. **Contrainte d'unicité métier** chez le récepteur, en dernier rempart : par exemple un seul droit
   par `(acheteur, unité, origine)`.

## 6. Catalogue des événements

Nommage : `<module>.<objet>.<fait au passé>`, en minuscules. **Proposition à valider à l'atelier
des contrats** : chaque émetteur fige la charge avec ses abonnés, puis M1 met ce tableau à jour.
Toute modification d'une charge publiée se fait en **ajoutant** des champs, jamais en en retirant.

| Type | Émetteur | Abonnés | Clé d'idempotence | Charge (champs minimaux) |
|---|---|---|---|---|
| `vente.paiement.confirme` | M7 (une seule fois, quand le séquestre est tenu) | M8 (droits, avoir utilisé), M9 (notification) | `paiement-confirme:<paiementId>` | paiementId, commandeId, acheteurId, montantXaf, sousCommandes[vendeurId, montantXaf, unites[]] ; ajoutés par M7 : avoirUtiliseXaf (toujours 0 depuis le 27/12), montantTotalXaf, operateur (`PORTEFEUILLE` depuis le séquestre), confirmeLe, sequestreId, sousCommandes[].lignes[coursId, uniteIds[], coursComplet, montantXaf]. Une seule sous-commande : un panier ne porte qu'un vendeur |
| ~~`vente.paiement.converti_en_avoir`~~ | M7 | — | — | **Abandonné le 27/12/2026** : plus d'avoir avec le séquestre (`docs/kernel/sequestre.md`). Plus publié ; l'abonné de M8 reste sans effet |
| `vente.sequestre.libere` | M7 | M8 (registre : vente, part vendeur, commission) | `sequestre-libere:<sequestreId>` | sequestreId, paiementId, commandeId, vendeurId (organisation Yowyob du vendeur), acheteurId, montantXaf, partVendeurXaf, partPlateformeXaf, libereLe. Règle : montantXaf = partVendeurXaf + partPlateformeXaf (sinon refusé par M8). Publié après `POST /escrows/{id}/release` réussi (`docs/kernel/sequestre.md`) |
| `vente.paiement.rembourse` | M7 (doublon, panne ou cours devenu indisponible, avant la libération) | M8 (droit `ACHAT` révoqué, vente annulée au registre) | `paiement-rembourse:<paiementId>`, ou `paiement-rembourse:<paiementId>:<sequestreId>` si le paiement couvre plusieurs séquestres | paiementId, commandeId, acheteurId, sequestreId, montantXaf, avoirRestitueXaf (toujours 0 depuis l'abandon de l'avoir), motif (`DOUBLON`, `PANNE` ou `COURS_INDISPONIBLE` ; M8 accepte un texte libre), rembourseLe ; facultatif : lignes[coursId, uniteIds[], coursComplet] quand plusieurs séquestres : seuls ces droits sont révoqués. Remboursement toujours total (Kernel) |
| `campus.inscription.creee` | M4 | M8 (droit campus) | `inscription-creee:<inscriptionId>` | inscriptionId, institutionId, etudiantId, programmeVersionId |
| `campus.inscription.retiree` | M4 | M8 (révocation du droit) | `inscription-retiree:<inscriptionId>` | inscriptionId, institutionId, etudiantId |
| `campus.inscription.suspendue` | M4 | M8 (droit campus gelé), M5 (plus de quiz ni de dépôt) | `inscription-suspendue:<inscriptionId>:<depuis>` | inscriptionId, institutionId, etudiantId, depuis |
| `campus.inscription.reactivee` | M4 | M8 (droit campus rouvert), M5 | `inscription-reactivee:<inscriptionId>:<depuis>` | inscriptionId, institutionId, etudiantId, depuis |
| `campus.ressource.publiee` | M4 | M4 (notification des étudiants actifs de la classe, par `NotifierUseCase`) | `ressource-publiee:<ressourceId>` | ressourceId, classeId, institutionId, titre, publieeLe. **Proposé le 28/12/2026** : la publication répond sans attendre les notifications ; l'abonné relit les membres actifs au moment de l'envoi |
| `evaluation.resultats.publies` | M5 | M6 (certificat de réussite : résultats gardés par M6) | `resultats-publies:<calculId>` | institutionId, etudiantId, programmeVersionId, semestreId, moyenne, creditsAcquis, valide |
| `catalogue.cours.publie` | M6 | M7 (offre), M8 | `cours-publie:<coursId>:v<version>` | coursId, version, vendeurId, unites[] ; ajoutés par M6 : titre, diffusion, institutionId, unites[].{id, titre, type, obligatoire, telechargeable, apercu, nombreElements}. Cours PUBLICS seulement : un cours privé campus n'est jamais annoncé (il ne doit pas devenir vendable) |
| `catalogue.cours.retire` | M6 | M7 (retrait de l'offre) | `cours-retire:<coursId>:v<version>` | coursId, version, motif ; ajoutés par M6 : diffusion, institutionId. Cours PUBLICS seulement |
| `catalogue.revue.demandee` | M6 | M6 (notification aux administrateurs du campus, ou de la plateforme pour un cours public) | `revue-demandee:<decisionId>` | coursId, version, auteurId, institutionId, diffusion, titre, soumiseLe. Tous les cours ; une version refusée puis resoumise est une nouvelle demande (chaque ligne d'historique a son identifiant) |
| `catalogue.revue.decidee` | M6 | M6 (notification à l'auteur) | `revue-decidee:<decisionId>` | coursId, version, decision (PUBLIEE, REFUSEE, RETIREE), motif, auteurId, institutionId, titre, decideLe. Tous les cours |
| `catalogue.reconnaissance.decidee` | M6 | M6 (notification à l'auteur) | `reconnaissance-decidee:<demandeId>` | demandeId, coursId, auteurId, decision (ACCEPTEE, REFUSEE), motif, decideeLe |
| `catalogue.co_formateur.attribue` | M6 | M8 (droit `CO_FORMATEUR` sur le cours, référence `attribution:<attributionId>`) | `co-formateur-attribue:<attributionId>` | attributionId, coursId, institutionId (nul pour un cours public), coFormateurId, attribueLe |
| `catalogue.co_formateur.retire` | M6 | M8 (révocation du droit) | `co-formateur-retire:<attributionId>` | attributionId, coursId, institutionId, coFormateurId, motif, retireLe |
| `certification.document.emis` | M6 | M6 (notification au titulaire) | `document-emis:<documentId>` | documentId, type (ATTESTATION_SUIVI, CERTIFICAT_REUSSITE), coursId, version, institutionId, titulaireId, emisLe. Le code de vérification n'y figure pas (le titulaire le lit dans ses documents) |
| `certification.document.revoque` | M6 | — (registre ; abonnés futurs) | `document-revoque:<documentId>` | documentId, type, coursId, version, institutionId, titulaireId, motif, revoqueLe |
| `comptes.compte.supprime` | M2 | M6, M7, M8 (données conservées sans données personnelles, droits clos), M9 | `compte-supprime:<utilisateurId>` | utilisateurId, supprimeLe |
| `institutions.institution.soumise` | M3 | M3 (Kernel), M9 (notification) | `institution-soumise:<institutionId>:<depuis>` | institutionId, depuis |
| `institutions.institution.verifiee` | M3 | M3 (Kernel), M6 (émetteur de certificats habilité), M9 (notification) | `institution-verifiee:<institutionId>` | institutionId, motif, depuis |
| `institutions.institution.refusee` | M3 | M3 (Kernel), M9 (notification) | `institution-refusee:<institutionId>:<depuis>` | institutionId, motif, depuis |
| `institutions.institution.suspendue` | M3 | M3 (Kernel), M4, M5, M6, M8 (campus fermé, données gardées), M9 (notification) | `institution-suspendue:<institutionId>:<depuis>` | institutionId, motif, depuis |
| `institutions.institution.retablie` | M3 | M3 (Kernel), M4, M5, M6, M8 (campus rouvert), M9 (notification) | `institution-retablie:<institutionId>:<depuis>` | institutionId, depuis |
| `institutions.institution.revoquee` | M3 | M3 (Kernel), M4, M5, M6, M8 (fermeture définitive), M9 (notification) | `institution-revoquee:<institutionId>` | institutionId, motif, depuis |
| `institutions.abonnement.etat_change` | M3 | M4, M5, M6, M8 (lecture seule, blocage) | `abonnement-etat:<abonnementId>:<etat>:<depuis>` | institutionId, etat (ACTIF, LECTURE_SEULE, BLOQUE, ANONYMISE), depuis |
| `institutions.invitation.acceptee` | M3 (une seule fois, à l'acceptation par un compte Yowyob dont l'e-mail vérifié est l'e-mail invité) | M4 (si role = ETUDIANT : inscription au programme, qui publie `campus.inscription.creee`) | `invitation-acceptee:<invitationId>` | invitationId, institutionId, utilisateurId (sujet Yowyob du compte qui accepte), role (ETUDIANT, FORMATEUR, ADMINISTRATEUR), programmeVersionId (étudiant seulement, sinon absent), accepteeLe. **Proposé le 28/12/2026** (comptes campus par invitation) : l'acceptation répond sans attendre l'inscription ; une seconde acceptation est sans effet et ne republie rien |
| `acces.droit.revoque` | M8 | M9 (notification) | `droit-revoque:<droitId>` | droitId, apprenantId, motif |

**Ventes par séquestre (décisions des 25 et 27/12/2026, `docs/kernel/sequestre.md`).** Paiement
définitif : M7 libère le séquestre aussitôt après `vente.paiement.confirme`. `vente.paiement.rembourse`
ne sert qu'à un doublon, une panne ou un cours devenu indisponible (`COURS_INDISPONIBLE`, ajouté le
28/12), détectés avant la libération. Aucun gel, donc aucun événement de gel.

**Comptes campus par invitation (décision du 28/12/2026).** L'administrateur n'ouvre aucun compte
Yowyob : M3 enregistre l'étudiant ou le membre en attente et envoie un lien d'invitation (usage unique,
7 jours, lié à l'e-mail importé, seule l'empreinte du jeton est gardée). L'invité crée son compte chez
Yowyob avec cet e-mail, ou se connecte, puis accepte : M3 attribue le rôle et publie
`institutions.invitation.acceptee`. M4 crée alors l'inscription au programme ; les droits campus
suivent par `campus.inscription.creee` (M8).

**États qui vont et viennent** (suspendue / réactivée, suspendue / rétablie). Une suspension peut
être levée puis reprise : la date `depuis` entre dans la clé pour que chaque changement soit un
événement distinct. Un abonné peut recevoir ces événements dans le désordre (nouvel essai après un
échec) : il garde la date du dernier changement appliqué et **ignore un événement plus ancien**
(`depuis` antérieur ou égal). La révocation d'une institution est définitive : après elle, un
`retablie` est ignoré.

## 7. Configuration

```yaml
teaching:
  evenements:
    relais-actif: true      # EVENEMENTS_RELAIS_ACTIF ; false dans un test qui appelle relayer() lui-même
    intervalle: PT2S
    lot: 50
    tentatives-max: 10
```
