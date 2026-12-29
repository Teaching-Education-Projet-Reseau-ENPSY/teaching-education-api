package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.plateforme.application.port.in.LireParametresCommerciauxUseCase;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import com.yowyob.teachingeducation.vente.VenteProperties;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase;
import com.yowyob.teachingeducation.vente.application.port.in.TraiterPaiementsUseCase;
import com.yowyob.teachingeducation.vente.application.port.out.CommandeRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort.EchecPrestataire;
import com.yowyob.teachingeducation.vente.application.port.out.CatalogueVenteRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.PartsSequestre;
import com.yowyob.teachingeducation.vente.domain.Sequestre;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Paiement d'une commande par le séquestre du Kernel (docs/kernel/sequestre.md ; CU10).
 *
 * <ol>
 *   <li>{@link #demanderCode} : portefeuilles, parts figées, {@code POST /escrows/challenge} ;</li>
 *   <li>{@link #payer} : une seule tentative par commande (mise à jour conditionnelle), puis
 *       {@code POST /escrows} avec le code. Jamais rejoué : en cas d'échec, le séquestre est RELU
 *       ({@code GET /escrows?subjectType=TE_COMMANDE&subjectId=…}) ; tenu : on continue ; absent :
 *       l'acheteur peut réessayer ;</li>
 *   <li>séquestre tenu : {@code vente.paiement.confirme} (une fois), vérification, puis libération
 *       immédiate ou remboursement d'un doublon.</li>
 * </ol>
 * La tâche de rattrapage ({@link #rattraper()}) termine ce qu'un plantage ou une panne du Kernel a
 * laissé en suspens. Les appels au Kernel sont faits HORS transaction ({@link ReglementCommandes}).
 */
@Service
public class PaiementService implements PayerUseCase, TraiterPaiementsUseCase {

    private static final Logger JOURNAL = LoggerFactory.getLogger(PaiementService.class);

    /**
     * Une décision (libérer, rembourser) plus ancienne est reprise par le rattrapage. Les deux délais
     * de la tâche (intervalle 2 min, relecture après 5 min) sont en configuration ; celui-ci ne sert
     * qu'à ne pas doubler la requête en cours.
     */
    static final Duration AGE_MIN_DECISION = Duration.ofMinutes(1);
    static final int LOT = 100;
    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    private final ContexteRequete contexte;
    private final CommandeRepositoryPort commandes;
    private final PaiementRepositoryPort paiements;
    private final CatalogueVenteRepositoryPort catalogue;
    private final VendeurService vendeurs;
    private final PrestatairePaiementPort prestataire;
    private final LireParametresCommerciauxUseCase parametres;
    private final ReglementCommandes reglement;
    private final VenteProperties proprietes;
    private final HorlogeVente horloge;

    PaiementService(ContexteRequete contexte, CommandeRepositoryPort commandes, PaiementRepositoryPort paiements,
            CatalogueVenteRepositoryPort catalogue, VendeurService vendeurs, PrestatairePaiementPort prestataire,
            LireParametresCommerciauxUseCase parametres, ReglementCommandes reglement, VenteProperties proprietes,
            HorlogeVente horloge) {
        this.contexte = contexte;
        this.commandes = commandes;
        this.paiements = paiements;
        this.catalogue = catalogue;
        this.vendeurs = vendeurs;
        this.prestataire = prestataire;
        this.parametres = parametres;
        this.reglement = reglement;
        this.proprietes = proprietes;
        this.horloge = horloge;
    }

    // ------------------------------------------------------------------ étape 1 : le code

    @Override
    public Mono<CodeDemande> demanderCode(UUID commandeId) {
        if (!proprietes.venteActive()) {
            return Mono.error(new VenteDesactivee(proprietes.raisonInactivite()));
        }
        return contexte.utilisateur()
                .flatMap(moi -> commandes.trouver(commandeId, moi.id())
                        .switchIfEmpty(Mono.error(ErreursVente::commandeIntrouvable))
                        .flatMap(commande -> {
                            if (!commande.estPayable(horloge.maintenant())) {
                                return Mono.error(nonPayable(commande));
                            }
                            return paiements.parCommande(commande.id())
                                    .map(Optional::of).defaultIfEmpty(Optional.empty())
                                    .flatMap(existant -> {
                                        if (existant.isPresent() && !existant.get().etat().preparable()) {
                                            return Mono.error(dejaEnCours());
                                        }
                                        return preparer(moi, commande, existant.map(Paiement::id).orElse(null));
                                    });
                        }))
                .onErrorMap(PaiementService::traduire);
    }

    private Mono<CodeDemande> preparer(UtilisateurCourant moi, Commande commande, UUID idPrecedent) {
        Instant maintenant = horloge.maintenant();
        Mono<String> portefeuilleAcheteur = prestataire.portefeuilleAcheteur(moi.jeton())
                .switchIfEmpty(Mono.error(() -> new Erreurs.RegleMetier("PORTEFEUILLE_ABSENT",
                        "Vous n'avez pas encore de portefeuille Yowyob : ouvrez-le et rechargez-le par Mobile "
                                + "Money, puis revenez payer.")));
        // Portefeuille du vendeur relu à chaque paiement : il peut avoir disparu depuis le prix.
        Mono<String[]> vendeur = organisationQuiEncaisse(commande)
                .flatMap(organisation -> prestataire.portefeuilleOrganisation(organisation)
                        .switchIfEmpty(Mono.error(VendeurService::sansPortefeuille))
                        .map(portefeuille -> new String[] {organisation, portefeuille}));
        Mono<BigDecimal> taux = parametres.commissionPourcent(maintenant)
                .map(pourcent -> pourcent.divide(CENT, MathContext.DECIMAL64));
        return Mono.zip(portefeuilleAcheteur, vendeur, taux)
                .map(t -> Paiement.preparer(idPrecedent, commande, t.getT2()[0],
                        PartsSequestre.calculer(commande.montantAPayer(), t.getT3()),
                        new Paiement.Portefeuilles(t.getT1(), t.getT2()[1], proprietes.portefeuillePlateforme()),
                        maintenant))
                .flatMap(p -> paiements.preparer(p)
                        .flatMap(ok -> ok
                                ? prestataire.demanderCode(p, moi.jeton()).map(defi -> new CodeDemande(p, defi))
                                : Mono.error(dejaEnCours())));
    }

    /**
     * L'organisation qui encaisse tous les cours de la commande (institution ou formateur
     * indépendant). Deux organisations différentes : 422, un séquestre ne paie qu'un portefeuille.
     */
    private Mono<String> organisationQuiEncaisse(Commande commande) {
        return Flux.fromIterable(commande.cours())
                .concatMap(coursId -> catalogue.cours(coursId)
                        .switchIfEmpty(Mono.error(ErreursVente::coursIntrouvable))
                        .flatMap(cours -> vendeurs.organisationDe(cours)
                                .switchIfEmpty(Mono.error(VendeurService::sansPortefeuille))))
                .distinct()
                .collectList()
                .flatMap(organisations -> organisations.size() == 1 ? Mono.just(organisations.get(0))
                        : Mono.error(new Erreurs.RegleMetier("PANIER_PLUSIEURS_VENDEURS",
                                "Ces cours ne sont pas encaissés par la même organisation : passez une commande par "
                                        + "vendeur.")));
    }

    // ------------------------------------------------------------------ étape 2 : la mise en séquestre

    @Override
    public Mono<SuiviPaiement> payer(UUID commandeId, PayerCommande demande) {
        if (demande == null || vide(demande.jetonDefi()) || vide(demande.code())) {
            return Mono.error(new Erreurs.RequeteInvalide("CODE_REQUIS",
                    "Saisissez le code reçu de Yowyob (et renvoyez le challengeToken de la demande de code)."));
        }
        if (!proprietes.venteActive()) {
            return Mono.error(new VenteDesactivee(proprietes.raisonInactivite()));
        }
        return contexte.utilisateur()
                .flatMap(moi -> commandes.trouver(commandeId, moi.id())
                        .switchIfEmpty(Mono.error(ErreursVente::commandeIntrouvable))
                        .flatMap(commande -> paiements.parCommande(commande.id())
                                .switchIfEmpty(Mono.error(PaiementService::codeNonDemande))
                                .flatMap(p -> {
                                    if (p.etat() == EtatPaiement.EN_COURS) {
                                        return Mono.error(dejaEnCours());
                                    }
                                    if (EtatPaiement.SEQUESTRE_CREE.contains(p.etat())) {
                                        return Mono.error(new Erreurs.Conflit("COMMANDE_NON_PAYABLE",
                                                "Cette commande est déjà payée."));
                                    }
                                    if (p.etat() != EtatPaiement.PREPARE) {
                                        return Mono.error(codeNonDemande());
                                    }
                                    if (!commande.estPayable(horloge.maintenant())) {
                                        return Mono.error(nonPayable(commande));
                                    }
                                    return reglement.soumettre(commande, p)
                                            .switchIfEmpty(Mono.error(PaiementService::dejaEnCours))
                                            .flatMap(enCours -> mettreEnSequestre(enCours, demande, moi.jeton()));
                                }))
                        .flatMap(p -> suivi(p.id(), moi.id())))
                .onErrorMap(PaiementService::traduire);
    }

    /**
     * POST /escrows, UNE fois. Puis, séquestre tenu : vérification et libération (une erreur à ce
     * stade est laissée à la tâche de rattrapage : l'argent est en séquestre et l'accès accordé).
     * Renvoie le paiement relu en base.
     */
    private Mono<Paiement> mettreEnSequestre(Paiement enCours, PayerCommande demande, String jeton) {
        return avantMiseEnSequestre(enCours)
                .flatMap(existant -> existant.isPresent()
                        ? continuerAvec(enCours, existant.get())
                        : prestataire.creerSequestre(enCours, demande.jetonDefi(), demande.code(), jeton)
                                .flatMap(sequestre -> reglement.tenir(enCours, sequestre))
                                .onErrorResume(e -> apresEchec(enCours, e)))
                .flatMap(tenu -> mener(tenu)
                        .onErrorResume(e -> {
                            JOURNAL.warn("Libération du paiement {} différée : {}", tenu.id(), e.toString());
                            return Mono.empty();
                        }))
                .then(Mono.defer(() -> paiements.trouver(enCours.id())));
    }

    /**
     * Avant tout POST /escrows (premier essai ou nouvel essai) : relire le séquestre de la commande.
     * Un séquestre déjà là (tenu ou d'état inconnu) est repris, jamais doublé. Relecture impossible :
     * rien n'est envoyé, la tentative est abandonnée (aucun argent n'a bougé).
     */
    private Mono<Optional<Sequestre>> avantMiseEnSequestre(Paiement enCours) {
        return prestataire.sequestreDe(enCours.commandeId())
                .filter(s -> s.statut() != Sequestre.Statut.REMBOURSE)
                .map(Optional::of).defaultIfEmpty(Optional.empty())
                .onErrorResume(e -> {
                    JOURNAL.warn("Relecture avant séquestre de la commande {} impossible : {}", enCours.commandeId(),
                            e.toString());
                    return reglement.abandonner(enCours, Paiement.AUCUN_SEQUESTRE)
                            .then(Mono.error(new Erreurs.Conflit("KERNEL_INDISPONIBLE",
                                    "Yowyob ne répond pas pour le moment : rien n'a été prélevé, réessayez dans "
                                            + "quelques instants avec un nouveau code.")));
                });
    }

    /** Séquestre déjà présent pour la commande : tenu, on continue ; état inconnu, on attend. */
    private Mono<Paiement> continuerAvec(Paiement enCours, Sequestre existant) {
        if (existant.argentPreleve()) {
            return reglement.tenir(enCours, existant);
        }
        JOURNAL.warn("Séquestre {} de la commande {} dans un état non reconnu ({}) : le paiement reste en cours.",
                existant.id(), enCours.commandeId(), existant.brut());
        return Mono.error(aVerifier());
    }

    private static Erreurs.Conflit aVerifier() {
        return new Erreurs.Conflit("PAIEMENT_A_VERIFIER",
                "Nous vérifions votre paiement auprès de Yowyob. Consultez votre commande dans quelques minutes ; "
                        + "ne payez pas une seconde fois.");
    }

    /**
     * La mise en séquestre a échoué ou sa réponse s'est perdue : jamais de nouvel essai. On RELIT le
     * séquestre de la commande. Tenu : on continue avec lui. Absent : la tentative est abandonnée et
     * l'acheteur peut réessayer. Relecture impossible : le paiement reste EN_COURS, la tâche de
     * rattrapage tranchera (sauf refus certain du Kernel, qui ne laisse aucun doute).
     */
    private Mono<Paiement> apresEchec(Paiement enCours, Throwable erreur) {
        EchecPrestataire echec = erreur instanceof EchecPrestataire e ? e
                : new EchecPrestataire(false, null, erreur.toString(), erreur);
        String raison = echec.raison() != null ? echec.raison() : Paiement.AUCUN_SEQUESTRE;
        return prestataire.sequestreDe(enCours.commandeId())
                .filter(s -> s.statut() != Sequestre.Statut.REMBOURSE)
                .map(Optional::of).defaultIfEmpty(Optional.empty())
                .onErrorResume(relecture -> {
                    JOURNAL.warn("Relecture du séquestre de la commande {} impossible : {}", enCours.commandeId(),
                            relecture.toString());
                    return echec.certain() ? Mono.just(Optional.empty()) : Mono.error(aVerifier());
                })
                .flatMap(relu -> relu.isPresent()
                        ? continuerAvec(enCours, relu.get())
                        : reglement.abandonner(enCours, raison).then(Mono.<Paiement>error(erreurAcheteur(raison))));
    }

    // ------------------------------------------------------------------ vérification, libération, remboursement

    /**
     * Mène un séquestre tenu jusqu'au bout. Les décisions sont enregistrées avant les appels au
     * Kernel ; une libération ou un remboursement dont la réponse se perd est RELU avant de conclure.
     */
    Mono<Paiement> mener(Paiement paiement) {
        return switch (paiement.etat()) {
            case TENU -> reglement.decider(paiement)
                    .flatMap(this::mener)
                    // Une autre voie a décidé : elle mène la suite.
                    .switchIfEmpty(Mono.defer(() -> paiements.trouver(paiement.id())));
            case LIBERATION -> prestataire.liberer(paiement.sequestreId())
                    .onErrorResume(e -> relireApres(paiement, e))
                    .flatMap(s -> s.statut() == Sequestre.Statut.LIBERE
                            ? reglement.constaterLiberation(paiement)
                            : issueInattendue(paiement, s));
            case REMBOURSEMENT -> prestataire.rembourser(paiement.sequestreId(), paiement.motif())
                    .onErrorResume(e -> relireApres(paiement, e))
                    .flatMap(s -> s.statut() == Sequestre.Statut.REMBOURSE
                            ? reglement.constaterRemboursement(paiement)
                            : issueInattendue(paiement, s));
            default -> Mono.just(paiement);
        };
    }

    /** L'appel a échoué : le séquestre est relu ; s'il est déjà dans l'état voulu, l'appel avait abouti. */
    private Mono<Sequestre> relireApres(Paiement paiement, Throwable erreur) {
        JOURNAL.warn("{} du séquestre {} : réponse en échec ({}), relecture.", paiement.etat(),
                paiement.sequestreId(), erreur.toString());
        return prestataire.sequestre(paiement.sequestreId());
    }

    private Mono<Paiement> issueInattendue(Paiement paiement, Sequestre sequestre) {
        return Mono.error(new IllegalStateException("Séquestre " + sequestre.id() + " " + sequestre.statut()
                + " alors que le paiement " + paiement.id() + " est en " + paiement.etat()
                + " : nouvel essai au prochain rattrapage."));
    }

    // ------------------------------------------------------------------ lectures

    @Override
    public Mono<SuiviPaiement> consulter(UUID paiementId) {
        return contexte.utilisateur()
                .flatMap(moi -> paiements.trouver(paiementId, moi.id())
                        .flatMap(this::relireSiEnCours)
                        .then(suivi(paiementId, moi.id())));
    }

    @Override
    public Mono<SuiviPaiement> paiementDeCommande(UUID commandeId) {
        return contexte.utilisateur()
                .flatMap(moi -> commandes.trouver(commandeId, moi.id())
                        .switchIfEmpty(Mono.error(ErreursVente::commandeIntrouvable))
                        .flatMap(c -> paiements.parCommande(c.id())
                                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable(
                                        "Aucun paiement pour cette commande.")))
                                .flatMap(this::relireSiEnCours)
                                .then(Mono.defer(() -> paiements.parCommande(c.id())))
                                .flatMap(p -> commandes.trouver(c.id(), c.acheteurId()).map(cc -> new SuiviPaiement(p, cc)))));
    }

    /**
     * Un paiement resté EN_COURS (réponse perdue, état inconnu) est relu quand l'acheteur le consulte,
     * même après l'expiration de la commande, où la tâche de rattrapage s'arrête : un séquestre tenu
     * qui apparaît est honoré, jamais ignoré. Lecture seule ; aucune erreur n'est remontée.
     */
    private Mono<Void> relireSiEnCours(Paiement paiement) {
        if (paiement.etat() != EtatPaiement.EN_COURS) {
            return Mono.empty();
        }
        return prestataire.sequestreDe(paiement.commandeId())
                .filter(Sequestre::argentPreleve)
                .flatMap(s -> reglement.tenir(paiement, s).flatMap(this::mener))
                .onErrorResume(e -> {
                    JOURNAL.warn("Relecture du paiement {} à la consultation : {}", paiement.id(), e.toString());
                    return Mono.empty();
                })
                .then();
    }

    @Override
    public Mono<PageReponse<Paiement>> paiementsParEtat(EtatPaiement etat, PageDemandee page) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(paiements.parEtat(etat, page), paiements.compterParEtat(etat), page));
    }

    private Mono<SuiviPaiement> suivi(UUID paiementId, String acheteurId) {
        return paiements.trouver(paiementId, acheteurId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Paiement introuvable.")))
                .flatMap(p -> commandes.trouver(p.commandeId(), acheteurId).map(c -> new SuiviPaiement(p, c)));
    }

    // ------------------------------------------------------------------ traitements différés

    @Override
    public Mono<Long> rattraper() {
        Instant maintenant = horloge.maintenant();
        return paiements.aRattraper(maintenant.minus(proprietes.delaiRattrapage()),
                        maintenant.minus(AGE_MIN_DECISION), maintenant, LOT)
                .concatMap(p -> rattraper(p)
                        .onErrorResume(e -> {
                            JOURNAL.warn("Rattrapage du paiement {} en échec : {}", p.id(), e.toString());
                            return Mono.empty();
                        })
                        // Toujours daté, même en échec : il passe en fin de file au prochain tour.
                        .then(Mono.defer(() -> paiements.marquerVerifie(p.id(), horloge.maintenant())))
                        .thenReturn(1))
                .count();
    }

    /**
     * Soumis sans issue : le séquestre est relu au Kernel (tenu : confirmation ; aucun : la commande
     * redevient payable). Tenu, en libération ou en remboursement : mené à son terme.
     */
    private Mono<Paiement> rattraper(Paiement paiement) {
        if (paiement.etat() != EtatPaiement.EN_COURS) {
            return mener(paiement);
        }
        return prestataire.sequestreDe(paiement.commandeId())
                .filter(s -> s.statut() != Sequestre.Statut.REMBOURSE)
                .map(Optional::of).defaultIfEmpty(Optional.empty())
                .flatMap(relu -> {
                    if (relu.isEmpty()) {
                        return reglement.abandonner(paiement, Paiement.AUCUN_SEQUESTRE).then(Mono.<Paiement>empty());
                    }
                    if (relu.get().inconnu()) {
                        // Ni confirmé, ni abandonné : relu au prochain passage.
                        return Mono.error(new IllegalStateException("Séquestre " + relu.get().id() + " dans un état "
                                + "non reconnu (" + relu.get().brut() + ")"));
                    }
                    // Vide si une autre voie l'a tenu : elle mène la suite.
                    return reglement.tenir(paiement, relu.get()).flatMap(this::mener);
                });
    }

    @Override
    public Mono<Long> expirerCommandes() {
        return commandes.perimees(horloge.maintenant(), LOT)
                .concatMap(c -> reglement.expirer(c)
                        .thenReturn(1)
                        .onErrorResume(e -> {
                            JOURNAL.warn("Expiration de la commande {} en échec : {}", c.id(), e.toString());
                            return Mono.empty();
                        }))
                .count();
    }

    // ------------------------------------------------------------------ erreurs

    private static boolean vide(String texte) {
        return texte == null || texte.isBlank();
    }

    private static Throwable traduire(Throwable erreur) {
        if (erreur instanceof EchecPrestataire e) {
            if (e.raison() != null || e.certain()) {
                return erreurAcheteur(e.raison() != null ? e.raison() : Paiement.AUCUN_SEQUESTRE);
            }
            return new Erreurs.Conflit("KERNEL_INDISPONIBLE",
                    "Yowyob ne répond pas pour le moment : réessayez dans quelques instants.");
        }
        return ErreursVente.traduire(erreur);
    }

    private static Erreurs.Conflit dejaEnCours() {
        return new Erreurs.Conflit("PAIEMENT_DEJA_EN_COURS",
                "Un paiement de cette commande est déjà en cours : attendez son issue.");
    }

    private static Erreurs.Conflit codeNonDemande() {
        return new Erreurs.Conflit("CODE_NON_DEMANDE", "Demandez d'abord le code de confirmation.");
    }

    private static Erreurs.Conflit nonPayable(Commande commande) {
        return new Erreurs.Conflit("COMMANDE_NON_PAYABLE",
                "Cette commande n'est plus en attente de paiement (" + commande.etat() + ").");
    }

    /** Erreur montrée à l'acheteur après une tentative qui n'a bloqué aucun argent. */
    static ErreurApplication erreurAcheteur(String raison) {
        return switch (raison) {
            case Paiement.SOLDE_INSUFFISANT -> new Erreurs.RegleMetier("SOLDE_INSUFFISANT",
                    "Solde insuffisant dans votre portefeuille Yowyob : rechargez-le par Mobile Money, puis "
                            + "demandez un nouveau code.");
            case Paiement.CODE_REFUSE -> new Erreurs.RegleMetier("CODE_REFUSE",
                    "Code incorrect ou expiré : demandez un nouveau code.");
            case Paiement.REFUSE -> new Erreurs.RegleMetier("PAIEMENT_REFUSE",
                    "Yowyob a refusé le paiement et aucun argent n'a été prélevé : demandez un nouveau code pour "
                            + "réessayer.");
            default -> new Erreurs.Conflit("PAIEMENT_NON_ABOUTI",
                    "Le paiement n'a pas abouti et aucun argent n'a été prélevé : demandez un nouveau code pour "
                            + "réessayer.");
        };
    }
}
