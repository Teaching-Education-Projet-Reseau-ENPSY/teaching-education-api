package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.vente.application.port.out.AvoirRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.CatalogueVenteRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.CommandeRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.FactureRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.application.service.EvenementsVente.PaiementConfirme;
import com.yowyob.teachingeducation.vente.application.service.EvenementsVente.PaiementConvertiEnAvoir;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Facture;
import com.yowyob.teachingeducation.vente.domain.MotifAvoir;
import com.yowyob.teachingeducation.vente.domain.MouvementAvoir;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.RegleDebitTardif;
import com.yowyob.teachingeducation.vente.domain.ResultatPrestataire;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Effets d'un paiement sur sa commande : c'est ici que se trouvent les garanties de CU10 et de la
 * règle 3.3 du modèle mathématique.
 *
 * <ul>
 *   <li>Chaque changement d'état est une transition CONDITIONNELLE en base (« seulement s'il est
 *       encore en cours ») : une confirmation rejouée, ou reçue en même temps par le retour de
 *       l'apprenant et par le rapprochement, n'a d'effet qu'une fois (T11).</li>
 *   <li>Les droits ne sont pas créés ici : l'événement {@code vente.paiement.confirme} est publié
 *       dans la MÊME transaction que le passage à l'état payé ; M8 crée les droits.</li>
 *   <li>Un débit confirmé est toujours honoré ou converti en avoir, jamais ignoré ni rendu.</li>
 * </ul>
 */
@Component
class ReglementCommandes {

    private static final Logger JOURNAL = LoggerFactory.getLogger(ReglementCommandes.class);
    private static final ZoneId DOUALA = ZoneId.of("Africa/Douala");

    private final CommandeRepositoryPort commandes;
    private final PaiementRepositoryPort paiements;
    private final AvoirRepositoryPort avoirs;
    private final FactureRepositoryPort factures;
    private final CatalogueVenteRepositoryPort catalogue;
    private final PublicationEvenements evenements;
    private final TransactionalOperator transaction;
    private final HorlogeVente horloge;

    ReglementCommandes(CommandeRepositoryPort commandes, PaiementRepositoryPort paiements, AvoirRepositoryPort avoirs,
            FactureRepositoryPort factures, CatalogueVenteRepositoryPort catalogue, PublicationEvenements evenements,
            TransactionalOperator transaction, HorlogeVente horloge) {
        this.commandes = commandes;
        this.paiements = paiements;
        this.avoirs = avoirs;
        this.factures = factures;
        this.catalogue = catalogue;
        this.evenements = evenements;
        this.transaction = transaction;
        this.horloge = horloge;
    }

    // ------------------------------------------------------------------ résultats du prestataire

    /** Applique ce que le prestataire rapporte d'un paiement en cours. */
    Mono<Void> appliquer(Paiement paiement, ResultatPrestataire resultat, Duration delaiAvantInconnu) {
        return switch (resultat.etat()) {
            case CONFIRME -> resultat.concorde(paiement) ? confirmer(paiement) : anomalie(paiement, resultat);
            case ECHOUE -> echouer(paiement);
            case EN_COURS -> paiement.etat() == EtatPaiement.INITIE
                    && paiement.creeLe().plus(delaiAvantInconnu).isBefore(horloge.maintenant())
                    ? marquerInconnu(paiement)
                    : Mono.empty();
        };
    }

    /**
     * Débit vérifié : le paiement devient confirmé, une seule fois, et la commande est réglée. Le
     * verrou de l'acheteur, pris en premier, sérialise ses confirmations simultanées : la seconde voit
     * l'achat payé par la première et la compense au lieu de la payer une seconde fois.
     */
    Mono<Void> confirmer(Paiement paiement) {
        Mono<Void> effet = Mono.defer(() -> {
            Instant maintenant = horloge.maintenant();
            Paiement confirme = paiement.confirme(maintenant);
            return avoirs.verrouiller(paiement.acheteurId())
                    .then(paiements.changerEtat(confirme, EtatPaiement.EN_COURS))
                    .flatMap(applique -> applique
                            ? commandes.trouver(paiement.commandeId()).flatMap(c -> regler(c, confirme, maintenant))
                            : Mono.<Void>empty());
        });
        return transaction.transactional(effet);
    }

    /** Refus ou annulation : aucun droit, les unités et l'avoir sont libérés. */
    Mono<Void> echouer(Paiement paiement) {
        Mono<Void> effet = Mono.defer(() -> {
            Instant maintenant = horloge.maintenant();
            return paiements.changerEtat(paiement.echoue(), EtatPaiement.EN_COURS)
                    .flatMap(applique -> applique
                            ? commandes.trouver(paiement.commandeId())
                                    .filter(c -> c.etat() == EtatCommande.EN_ATTENTE)
                                    .flatMap(c -> commandes.changerEtat(c.echouee(maintenant), EtatCommande.EN_ATTENTE)
                                            .flatMap(ok -> ok ? liberer(c, maintenant) : Mono.<Void>empty()))
                            : Mono.<Void>empty());
        });
        return transaction.transactional(effet);
    }

    /** 24 heures sans confirmation : la commande expire ; le rapprochement du paiement continue. */
    Mono<Void> expirer(Commande commande) {
        Mono<Void> effet = Mono.defer(() -> {
            Instant maintenant = horloge.maintenant();
            return commandes.changerEtat(commande.expiree(), EtatCommande.EN_ATTENTE)
                    .flatMap(ok -> ok ? liberer(commande, maintenant) : Mono.<Void>empty());
        });
        return transaction.transactional(effet);
    }

    Mono<Void> marquerInconnu(Paiement paiement) {
        return Mono.defer(() -> paiements.changerEtat(paiement.inconnu(), Set.of(EtatPaiement.INITIE)).then());
    }

    /**
     * CU10, exception 5d : montant, devise ou référence incohérents. Rien n'est accordé ; le paiement
     * passe en ANOMALIE, sort du rapprochement automatique et apparaît à l'administrateur.
     */
    private Mono<Void> anomalie(Paiement paiement, ResultatPrestataire resultat) {
        JOURNAL.warn("ANOMALIE paiement {} (commande {}) : le prestataire rapporte un débit de {} {} réf. {}, "
                        + "attendu {} {} réf. {}. Aucun droit accordé.", paiement.id(), paiement.commandeId(),
                resultat.montant(), resultat.devise(), resultat.reference(), paiement.montant(), paiement.devise(),
                paiement.cleIdempotence());
        return Mono.defer(() -> paiements.changerEtat(paiement.anomalie(), EtatPaiement.EN_COURS).then());
    }

    // ------------------------------------------------------------------ règlement d'une commande

    /**
     * Règle une commande dont le paiement vient d'être confirmé. À appeler DANS une transaction.
     *
     * <ul>
     *   <li>commande en attente : honorée, sauf si un autre achat a été payé entre-temps sur un de ses
     *       cours (son prix figé n'est plus juste) ;</li>
     *   <li>commande expirée (débit tardif) : règle 3.3, honorée ou compensée ;</li>
     *   <li>commande déjà réglée ou échouée (débit en double) : montant porté à l'avoir.</li>
     * </ul>
     */
    Mono<Void> regler(Commande commande, Paiement confirme, Instant maintenant) {
        return Mono.defer(() -> switch (commande.etat()) {
            case EN_ATTENTE -> droitsModifies(commande)
                    .flatMap(modifies -> modifies
                            ? compenser(commande, confirme, maintenant)
                            : honorer(commande, confirme, maintenant));
            case EXPIREE -> Mono.zip(
                            droitsModifies(commande),
                            toutesPubliees(commande),
                            avoirReconstituable(commande))
                    .flatMap(t -> RegleDebitTardif.decider(t.getT1(), t.getT2(), t.getT3())
                            == RegleDebitTardif.Decision.HONORER
                            ? reprendreAvoir(commande, maintenant).then(honorer(commande, confirme, maintenant))
                            : compenser(commande, confirme, maintenant));
            case ECHOUEE -> compenser(commande, confirme, maintenant);
            case PAYEE, COMPENSEE -> crediter(commande, confirme, maintenant);
        });
    }

    private Mono<Void> honorer(Commande commande, Paiement confirme, Instant maintenant) {
        return Mono.defer(() -> honorerMaintenant(commande, confirme, maintenant));
    }

    private Mono<Void> honorerMaintenant(Commande commande, Paiement confirme, Instant maintenant) {
        Commande payee = commande.payee(maintenant);
        return commandes.changerEtat(payee, commande.etat())
                .flatMap(ok -> ok ? Mono.just(payee) : Mono.error(new IllegalStateException(
                        "La commande " + commande.id() + " a changé d'état pendant son règlement ; nouvel essai.")))
                .flatMap(p -> commandes.liberer(p.id())
                        .then(emettreFacture(p, confirme, maintenant))
                        .then(evenements.publier(EvenementAPublier.de(EvenementsVente.PAIEMENT_CONFIRME,
                                EvenementsVente.clePaiementConfirme(confirme.id()), null,
                                PaiementConfirme.de(p, confirme)))))
                .then();
    }

    private Mono<Void> compenser(Commande commande, Paiement confirme, Instant maintenant) {
        return Mono.defer(() -> compenserMaintenant(commande, confirme, maintenant));
    }

    private Mono<Void> compenserMaintenant(Commande commande, Paiement confirme, Instant maintenant) {
        Commande compensee = commande.compensee(maintenant);
        return commandes.changerEtat(compensee, commande.etat())
                .flatMap(ok -> ok ? Mono.just(compensee) : Mono.error(new IllegalStateException(
                        "La commande " + commande.id() + " a changé d'état pendant son règlement ; nouvel essai.")))
                // Seule une commande encore en attente retient son avoir : expirée ou échouée, il est déjà rendu.
                .flatMap(c -> (commande.etat() == EtatCommande.EN_ATTENTE ? liberer(commande, maintenant)
                        : commandes.liberer(commande.id()))
                        .then(crediter(c, confirme, maintenant)));
    }

    /** Porte le montant débité à l'avoir de l'apprenant ; jamais versé en argent (règle 3.3). */
    private Mono<Void> crediter(Commande commande, Paiement confirme, Instant maintenant) {
        if (confirme.montant() <= 0) {
            return Mono.empty();
        }
        MouvementAvoir credit = MouvementAvoir.debitNonHonore(commande.acheteurId(), confirme.montant(), commande.id(),
                confirme.id(), maintenant);
        return avoirs.enregistrer(credit)
                .flatMap(nouveau -> nouveau
                        ? evenements.publier(EvenementAPublier.de(EvenementsVente.PAIEMENT_CONVERTI_EN_AVOIR,
                                EvenementsVente.clePaiementAvoir(confirme.id()), null,
                                new PaiementConvertiEnAvoir(confirme.id(), commande.id(), commande.acheteurId(),
                                        confirme.montant(), maintenant))).then()
                        : Mono.<Void>empty());
    }

    /** Libère les unités réservées et rend l'avoir que la commande retenait. */
    private Mono<Void> liberer(Commande commande, Instant maintenant) {
        Mono<Void> unites = commandes.liberer(commande.id());
        if (commande.avoirUtilise() <= 0) {
            return unites;
        }
        return unites.then(avoirs.enregistrer(MouvementAvoir.commande(commande.acheteurId(), commande.avoirUtilise(),
                commande.id(), MotifAvoir.RESTITUTION, maintenant))).then();
    }

    /** Commande expirée finalement honorée : l'avoir qu'elle utilisait (rendu à l'expiration) est repris. */
    private Mono<Void> reprendreAvoir(Commande commande, Instant maintenant) {
        if (commande.avoirUtilise() <= 0) {
            return Mono.empty();
        }
        return avoirs.enregistrer(MouvementAvoir.commande(commande.acheteurId(), commande.avoirUtilise(), commande.id(),
                MotifAvoir.REPRISE, maintenant)).then();
    }

    private Mono<Boolean> avoirReconstituable(Commande commande) {
        if (commande.avoirUtilise() <= 0) {
            return Mono.just(true);
        }
        return avoirs.verrouiller(commande.acheteurId())
                .then(avoirs.solde(commande.acheteurId()))
                .map(solde -> solde >= commande.avoirUtilise());
    }

    /** Un autre achat a-t-il été payé, depuis le devis, sur un cours de la commande ? */
    private Mono<Boolean> droitsModifies(Commande commande) {
        return Flux.fromIterable(commande.lignes())
                .filter(l -> l.empreinteDroits() != null)
                .concatMap(l -> commandes.situation(commande.acheteurId(), l.coursId())
                        .map(s -> !s.empreinte().equals(l.empreinteDroits())))
                .any(Boolean::booleanValue);
    }

    private Mono<Boolean> toutesPubliees(Commande commande) {
        return Flux.fromIterable(commande.cours())
                .concatMap(coursId -> catalogue.cours(coursId).map(CoursVendable::publie).defaultIfEmpty(false))
                .all(Boolean::booleanValue);
    }

    private Mono<Boolean> emettreFacture(Commande payee, Paiement confirme, Instant maintenant) {
        int annee = maintenant.atZone(DOUALA).getYear();
        return factures.prochainNumero()
                .map(n -> Facture.pour(payee, confirme, Facture.numero(annee, n), maintenant))
                .flatMap(factures::inserer);
    }
}
