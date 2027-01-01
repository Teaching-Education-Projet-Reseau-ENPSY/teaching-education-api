package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.vente.application.port.out.CatalogueVenteRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.CommandeRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.FactureRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.application.service.EvenementsVente.PaiementConfirme;
import com.yowyob.teachingeducation.vente.application.service.EvenementsVente.PaiementRembourse;
import com.yowyob.teachingeducation.vente.application.service.EvenementsVente.SequestreLibere;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Facture;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.Sequestre;
import java.time.Instant;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Effets, EN TRANSACTION, de chaque étape du séquestre sur le paiement et sa commande. Les appels au
 * Kernel sont faits hors transaction par {@link PaiementService} ; ici, seulement leur résultat.
 *
 * <ul>
 *   <li>Chaque changement d'état est une transition CONDITIONNELLE en base (« seulement s'il est
 *       encore dans l'état attendu ») : deux requêtes simultanées, ou une requête et la tâche de
 *       rattrapage, n'ont d'effet qu'une fois.</li>
 *   <li>Un événement est publié dans la MÊME transaction que la transition qui le justifie :
 *       {@code vente.paiement.confirme} au passage à TENU, {@code vente.sequestre.libere} à LIBERE,
 *       {@code vente.paiement.rembourse} à REMBOURSE. Chacun ne l'est donc qu'une fois.</li>
 * </ul>
 */
@Component
class ReglementCommandes {

    private static final Logger JOURNAL = LoggerFactory.getLogger(ReglementCommandes.class);
    private static final ZoneId DOUALA = ZoneId.of("Africa/Douala");

    private final CommandeRepositoryPort commandes;
    private final PaiementRepositoryPort paiements;
    private final FactureRepositoryPort factures;
    private final CatalogueVenteRepositoryPort catalogue;
    private final PublicationEvenements evenements;
    private final TransactionalOperator transaction;
    private final HorlogeVente horloge;

    ReglementCommandes(CommandeRepositoryPort commandes, PaiementRepositoryPort paiements,
            FactureRepositoryPort factures, CatalogueVenteRepositoryPort catalogue, PublicationEvenements evenements,
            TransactionalOperator transaction, HorlogeVente horloge) {
        this.commandes = commandes;
        this.paiements = paiements;
        this.factures = factures;
        this.catalogue = catalogue;
        this.evenements = evenements;
        this.transaction = transaction;
        this.horloge = horloge;
    }

    // ------------------------------------------------------------------ soumission du code

    /**
     * Une seule tentative à la fois : la commande passe de EN_ATTENTE à PAIEMENT_EN_COURS par une
     * mise à jour conditionnelle. Vide si une autre requête l'a déjà fait (double clic, deux onglets).
     */
    Mono<Paiement> soumettre(Commande commande, Paiement prepare) {
        Mono<Paiement> effet = Mono.defer(() -> {
            Paiement enCours = prepare.enCours(horloge.maintenant());
            return commandes.changerEtat(commande.enPaiement(), EtatCommande.EN_ATTENTE)
                    .flatMap(gagne -> gagne
                            ? paiements.changerEtat(enCours, EtatPaiement.PREPARE)
                                    .flatMap(ok -> ok ? Mono.just(enCours) : Mono.<Paiement>error(
                                            new IllegalStateException("Le paiement " + prepare.id()
                                                    + " a changé pendant sa soumission.")))
                            : Mono.<Paiement>empty());
        });
        return transaction.transactional(effet);
    }

    // ------------------------------------------------------------------ issue de la mise en séquestre

    /**
     * Séquestre tenu : enregistré, commande payée et {@code vente.paiement.confirme} publié (M8 crée
     * les droits), une seule fois. La facture attend la libération. Renvoie le paiement TENU, ou vide
     * si une autre voie (requête, tâche de rattrapage) l'avait déjà enregistré : c'est alors elle qui
     * mène la suite.
     *
     * <p>Un séquestre dont le montant ou les parts diffèrent de ceux figés dans le paiement n'est
     * jamais tenu : le paiement passe en REMBOURSEMENT (motif PANNE) et le séquestre sera rendu. Un
     * séquestre trouvé alors que la tentative a été abandonnée est rendu de la même façon.
     */
    Mono<Paiement> tenir(Paiement enCours, Sequestre sequestre) {
        if (!sequestre.concorde(enCours)) {
            JOURNAL.error("ALERTE séquestre {} de la commande {} : {} XAF (vendeur {}, plateforme {}) au lieu de "
                    + "{} XAF (vendeur {}, plateforme {}) : il n'est pas tenu et sera remboursé (PANNE).",
                    sequestre.id(), enCours.commandeId(), sequestre.montant(), sequestre.partVendeur(),
                    sequestre.partPlateforme(), enCours.montant(), enCours.parts().partVendeur(),
                    enCours.parts().partPlateforme());
            return rendreSansTenue(enCours, sequestre, EtatPaiement.EN_COURS);
        }
        Mono<Paiement> effet = Mono.defer(() -> {
            Instant maintenant = horloge.maintenant();
            Paiement tenu = enCours.tenu(sequestre.id(), maintenant);
            return paiements.changerEtat(tenu, EtatPaiement.EN_COURS)
                    .flatMap(applique -> applique
                            ? commandes.trouver(enCours.commandeId())
                                    .flatMap(c -> payer(c, tenu, maintenant))
                                    .thenReturn(tenu)
                            : signalerSiAbandonne(enCours, sequestre));
        });
        return transaction.transactional(effet);
    }

    /** Le paiement n'était plus EN_COURS : abandonné entre-temps, le séquestre trouvé est rendu. */
    private Mono<Paiement> signalerSiAbandonne(Paiement enCours, Sequestre sequestre) {
        return paiements.trouver(enCours.id())
                .filter(p -> p.etat() == EtatPaiement.ABANDONNE)
                .flatMap(abandonne -> {
                    JOURNAL.error("ALERTE séquestre {} trouvé pour la commande {} dont le paiement {} est ABANDONNE : "
                            + "il est remboursé (PANNE).", sequestre.id(), enCours.commandeId(), enCours.id());
                    return paiements.changerEtat(abandonne.aRendreSansTenue(sequestre.id()), EtatPaiement.ABANDONNE)
                            .flatMap(ok -> ok ? paiements.trouver(enCours.id()) : Mono.<Paiement>empty());
                });
    }

    /** EN_COURS → REMBOURSEMENT (PANNE) : le séquestre est rendu sans jamais avoir été tenu. */
    private Mono<Paiement> rendreSansTenue(Paiement paiement, Sequestre sequestre, EtatPaiement attendu) {
        Paiement aRendre = paiement.aRendreSansTenue(sequestre.id());
        return transaction.transactional(Mono.defer(() -> paiements.changerEtat(aRendre, attendu)
                .flatMap(ok -> ok ? Mono.just(aRendre) : Mono.<Paiement>empty())));
    }

    /**
     * Administration : un séquestre bloqué (tenu, ou en libération dont le {@code release} n'a pas
     * abouti) sera remboursé, motif PANNE. Vide si le paiement a changé entre-temps.
     */
    Mono<Paiement> deciderRemboursementAdministrateur(Paiement bloque) {
        Paiement decision = bloque.remboursementParAdministrateur();
        return transaction.transactional(Mono.defer(() -> paiements.changerEtat(decision, bloque.etat())
                .flatMap(ok -> ok ? Mono.just(decision) : Mono.<Paiement>empty())));
    }

    private Mono<Void> payer(Commande commande, Paiement tenu, Instant maintenant) {
        Commande payee = commande.payee(maintenant);
        return commandes.changerEtat(payee, EtatCommande.PAIEMENT_EN_COURS)
                .flatMap(ok -> ok ? Mono.just(payee) : Mono.error(new IllegalStateException(
                        "La commande " + commande.id() + " n'était plus en cours de paiement.")))
                .flatMap(p -> commandes.liberer(p.id())
                        .then(evenements.publier(EvenementAPublier.de(EvenementsVente.PAIEMENT_CONFIRME,
                                EvenementsVente.clePaiementConfirme(tenu.id()), null,
                                PaiementConfirme.de(p, tenu)))))
                .then();
    }

    /** Aucun argent bloqué (code refusé, solde insuffisant, aucun séquestre) : la commande redevient payable. */
    Mono<Void> abandonner(Paiement enCours, String raison) {
        Mono<Void> effet = Mono.defer(() -> paiements.changerEtat(enCours.abandonne(raison), EtatPaiement.EN_COURS)
                .flatMap(applique -> applique
                        ? commandes.trouver(enCours.commandeId())
                                .filter(c -> c.etat() == EtatCommande.PAIEMENT_EN_COURS)
                                .flatMap(c -> commandes.changerEtat(c.redevientPayable(),
                                        EtatCommande.PAIEMENT_EN_COURS))
                                .then()
                        : Mono.<Void>empty()));
        return transaction.transactional(effet);
    }

    /**
     * Commande gratuite (montant 0 calculé par le serveur sur le devis revalidé) : réglée sans séquestre
     * ni code, à appeler DANS la transaction de sa création. Trace : paiement LIBERE à 0 et facture à
     * 0 F ; {@code vente.paiement.confirme} à 0 pour que M8 crée les droits ; pas de
     * {@code vente.sequestre.libere} (ni séquestre, ni part au registre).
     */
    Mono<Void> reglerSansSequestre(Commande commande) {
        return Mono.defer(() -> {
            Instant maintenant = horloge.maintenant();
            Paiement gratuit = Paiement.sansSequestre(commande, maintenant);
            Commande payee = commande.payeeSansSequestre(maintenant);
            return paiements.preparer(gratuit)
                    .then(commandes.changerEtat(payee, EtatCommande.EN_ATTENTE))
                    .then(commandes.liberer(commande.id()))
                    .then(emettreFacture(payee, maintenant))
                    .then(evenements.publier(EvenementAPublier.de(EvenementsVente.PAIEMENT_CONFIRME,
                            EvenementsVente.clePaiementConfirme(gratuit.id()), null,
                            PaiementConfirme.de(payee, gratuit))))
                    .then();
        });
    }

    // ------------------------------------------------------------------ vérification avant libération

    /**
     * Juste avant de libérer : l'acheteur possède-t-il déjà ces unités par un autre achat, et le cours
     * est-il toujours disponible ? La DÉCISION (libérer ou rembourser) est enregistrée avant tout
     * appel au Kernel. Le verrou de l'acheteur sérialise ses vérifications : de deux séquestres en
     * doublon, le second voit le premier en libération et est remboursé. Vide si une autre voie a déjà
     * décidé : c'est elle qui appelle le Kernel, jamais les deux.
     */
    Mono<Paiement> decider(Paiement tenu) {
        Mono<Paiement> effet = Mono.defer(() -> commandes.verrouiller(tenu.acheteurId())
                .then(commandes.trouver(tenu.commandeId()))
                .flatMap(c -> Mono.zip(
                        toutesDisponibles(c),
                        commandes.achatsRetenus(c.acheteurId(), c.id()).any(c::recouvre)))
                .flatMap(t -> {
                    Paiement decision = !t.getT1() ? tenu.remboursement(Paiement.COURS_INDISPONIBLE)
                            : t.getT2() ? tenu.remboursement(Paiement.DOUBLON)
                            : tenu.liberation();
                    return paiements.changerEtat(decision, EtatPaiement.TENU)
                            .flatMap(ok -> ok ? Mono.just(decision) : Mono.<Paiement>empty());
                }));
        return transaction.transactional(effet);
    }

    /**
     * {@code release} accepté : LIBERE, facture émise (cahier v2, CU28 et CU10 : la facture suit la
     * libération) et {@code vente.sequestre.libere}, une seule fois. Un remboursement n'étant possible
     * qu'avant la libération, une commande remboursée n'a jamais de facture : rien à annuler.
     */
    Mono<Paiement> constaterLiberation(Paiement enLiberation) {
        Mono<Paiement> effet = Mono.defer(() -> {
            Instant maintenant = horloge.maintenant();
            Paiement libere = enLiberation.libere(maintenant);
            return paiements.changerEtat(libere, EtatPaiement.LIBERATION)
                    .flatMap(ok -> ok
                            ? commandes.trouver(libere.commandeId())
                                    .flatMap(c -> emettreFacture(c, maintenant))
                                    .then(evenements.publier(EvenementAPublier.de(EvenementsVente.SEQUESTRE_LIBERE,
                                            EvenementsVente.cleSequestreLibere(libere.sequestreId()), null,
                                            SequestreLibere.de(libere))))
                                    .thenReturn(libere)
                            : paiements.trouver(enLiberation.id()));
        });
        return transaction.transactional(effet);
    }

    /**
     * {@code refund} accepté : REMBOURSE, une seule fois. Commande payée : remboursée, puis
     * {@code vente.paiement.rembourse} (M8 révoque le droit ACHAT). Séquestre rendu sans avoir été
     * tenu (parts discordantes) : la commande redevient payable, aucun événement (aucun droit créé).
     */
    Mono<Paiement> constaterRemboursement(Paiement enRemboursement) {
        Mono<Paiement> effet = Mono.defer(() -> {
            Instant maintenant = horloge.maintenant();
            Paiement rembourse = enRemboursement.rembourse(maintenant);
            return paiements.changerEtat(rembourse, EtatPaiement.REMBOURSEMENT)
                    .flatMap(ok -> ok
                            ? commandes.trouver(rembourse.commandeId())
                                    .flatMap(c -> apresRemboursement(c, rembourse, maintenant))
                                    .thenReturn(rembourse)
                            : paiements.trouver(enRemboursement.id()));
        });
        return transaction.transactional(effet);
    }

    private Mono<Void> apresRemboursement(Commande commande, Paiement rembourse, Instant maintenant) {
        if (commande.etat() == EtatCommande.PAYEE) {
            return commandes.changerEtat(commande.remboursee(maintenant), EtatCommande.PAYEE)
                    .then(evenements.publier(EvenementAPublier.de(EvenementsVente.PAIEMENT_REMBOURSE,
                            EvenementsVente.clePaiementRembourse(rembourse.id()), null,
                            PaiementRembourse.de(rembourse))))
                    .then();
        }
        if (commande.etat() == EtatCommande.PAIEMENT_EN_COURS) {
            return commandes.changerEtat(commande.redevientPayable(), EtatCommande.PAIEMENT_EN_COURS).then();
        }
        return Mono.empty();
    }

    // ------------------------------------------------------------------ expiration

    /** 24 heures sans paiement : la commande expire et ses cours sont libérés. */
    Mono<Void> expirer(Commande commande) {
        Mono<Void> effet = Mono.defer(() -> commandes.changerEtat(commande.expiree(), EtatCommande.EN_ATTENTE)
                .flatMap(ok -> ok ? commandes.liberer(commande.id()) : Mono.<Void>empty()));
        return transaction.transactional(effet);
    }

    // ------------------------------------------------------------------ outils

    private Mono<Boolean> toutesDisponibles(Commande commande) {
        return Flux.fromIterable(commande.cours())
                .concatMap(coursId -> catalogue.cours(coursId).map(CoursVendable::publie).defaultIfEmpty(false))
                .all(Boolean::booleanValue);
    }

    private Mono<Boolean> emettreFacture(Commande payee, Instant maintenant) {
        int annee = maintenant.atZone(DOUALA).getYear();
        return factures.prochainNumero()
                .map(n -> Facture.pour(payee, Facture.numero(annee, n), maintenant))
                .flatMap(factures::inserer);
    }
}
