package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import com.yowyob.teachingeducation.vente.VenteProperties;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase;
import com.yowyob.teachingeducation.vente.application.port.in.TraiterPaiementsUseCase;
import com.yowyob.teachingeducation.vente.application.port.out.CommandeRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Operateur;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * CU10 : paiement Mobile Money d'une commande, confirmation au retour de l'apprenant, rapprochement
 * des paiements sans nouvelle et expiration des commandes.
 *
 * <p>Demande de débit, en trois temps, pour ne jamais perdre ni doubler un débit :
 * <ol>
 *   <li>la demande est RÉSERVÉE en base par une mise à jour conditionnelle : un double clic ne
 *       déclenche qu'une demande ;</li>
 *   <li>la session est créée chez le prestataire et son identifiant ENREGISTRÉ ;</li>
 *   <li>le débit est demandé. Si cette réponse se perd, la session est connue : le rapprochement
 *       retrouvera le débit.</li>
 * </ol>
 * Les appels au prestataire sont faits HORS transaction ; seul l'effet de leur résultat est appliqué
 * en transaction ({@link ReglementCommandes}).
 */
@Service
public class PaiementService implements PayerUseCase, TraiterPaiementsUseCase {

    private static final Logger JOURNAL = LoggerFactory.getLogger(PaiementService.class);

    /** Laisse à l'apprenant le temps de valider sur son téléphone avant le premier rapprochement. */
    static final Duration AGE_MIN_RAPPROCHEMENT = Duration.ofMinutes(1);
    /** Au-delà, une demande de débit réservée mais jamais aboutie peut être reprise. */
    static final Duration DUREE_RESERVATION_DEMANDE = Duration.ofMinutes(2);
    static final int LOT = 100;

    private final ContexteRequete contexte;
    private final CommandeRepositoryPort commandes;
    private final PaiementRepositoryPort paiements;
    private final PrestatairePaiementPort prestataire;
    private final ReglementCommandes reglement;
    private final VenteProperties proprietes;
    private final HorlogeVente horloge;

    PaiementService(ContexteRequete contexte, CommandeRepositoryPort commandes, PaiementRepositoryPort paiements,
            PrestatairePaiementPort prestataire, ReglementCommandes reglement, VenteProperties proprietes,
            HorlogeVente horloge) {
        this.contexte = contexte;
        this.commandes = commandes;
        this.paiements = paiements;
        this.prestataire = prestataire;
        this.reglement = reglement;
        this.proprietes = proprietes;
        this.horloge = horloge;
    }

    // ------------------------------------------------------------------ CU10 étapes 1 à 3

    @Override
    public Mono<PaiementDemande> payer(UUID commandeId, PayerCommande demande) {
        return contexte.utilisateur()
                .flatMap(moi -> commandes.trouver(commandeId, moi.id()))
                .switchIfEmpty(Mono.error(ErreursVente::commandeIntrouvable))
                .flatMap(commande -> {
                    if (commande.etat() != EtatCommande.EN_ATTENTE || commande.estPerimee(horloge.maintenant())) {
                        return Mono.error(new Erreurs.Conflit("COMMANDE_NON_PAYABLE",
                                "Cette commande n'est plus en attente de paiement (" + commande.etat() + ")."));
                    }
                    return paiements.parCle(Paiement.cle(commande.id()))
                            .flatMap(existant -> reprendre(commande, existant, demande))
                            .switchIfEmpty(Mono.defer(() -> nouveau(commande, demande)));
                })
                .onErrorMap(ErreursVente::traduire);
    }

    /**
     * Un paiement existe déjà pour la commande. Il est renvoyé tel quel ; si sa demande de débit n'a
     * pas abouti, elle est relancée (une seule à la fois). Un autre numéro ou un autre opérateur est
     * refusé clairement plutôt qu'ignoré.
     */
    private Mono<PaiementDemande> reprendre(Commande commande, Paiement existant, PayerCommande demande) {
        if (!existant.etat().estEnCours()) {
            return Mono.error(new Erreurs.Conflit("COMMANDE_NON_PAYABLE",
                    "Le paiement de cette commande est déjà " + existant.etat() + "."));
        }
        if (!existant.memeMoyen(demande.operateur(), demande.numero())) {
            return Mono.error(new Erreurs.Conflit("PAIEMENT_DEJA_EN_COURS",
                    "Un paiement de cette commande est déjà en cours avec " + existant.operateur() + " au "
                            + masquer(existant.numero()) + ". Validez-le sur ce téléphone, ou attendez son "
                            + "expiration pour payer avec un autre numéro."));
        }
        if (existant.debitDemandeLe() != null) {
            return Mono.just(new PaiementDemande(existant, false));
        }
        return demanderDebit(commande, existant).map(p -> new PaiementDemande(p, false));
    }

    private Mono<PaiementDemande> nouveau(Commande commande, PayerCommande demande) {
        Paiement paiement;
        try {
            paiement = Paiement.initier(commande, demande.operateur(), demande.numero(), horloge.maintenant());
        } catch (IllegalArgumentException e) {
            return Mono.error(new Erreurs.RequeteInvalide("PAIEMENT_INVALIDE", e.getMessage()));
        }
        return paiements.inserer(paiement)
                .flatMap(insere -> insere
                        ? demanderDebit(commande, paiement).map(p -> new PaiementDemande(p, true))
                        // Deux demandes simultanées : la seconde reprend le paiement créé par la première.
                        : paiements.parCle(paiement.cleIdempotence()).flatMap(p -> reprendre(commande, p, demande)));
    }

    /**
     * Réserve la demande, crée et enregistre la session si besoin, puis demande le débit. Si un autre
     * appel détient déjà la réservation (double clic), le paiement est renvoyé sans nouvel appel au
     * prestataire. En cas d'échec, la réservation est rendue : rejouer {@link #payer} relance la
     * demande avec la même clé d'idempotence et la même session.
     */
    private Mono<Paiement> demanderDebit(Commande commande, Paiement paiement) {
        Instant maintenant = horloge.maintenant();
        return paiements.reserverDemande(paiement.id(), maintenant, maintenant.minus(DUREE_RESERVATION_DEMANDE))
                .flatMap(obtenue -> {
                    if (!obtenue) {
                        return paiements.trouver(paiement.id());
                    }
                    Mono<Paiement> avecSession = paiement.sessionId() != null
                            ? Mono.just(paiement)
                            : prestataire.creerSession(paiement, "Teaching/Education - commande " + commande.id())
                                    .flatMap(session -> paiements.enregistrerSession(paiement.id(), session)
                                            .thenReturn(paiement.avecSession(session)));
                    return avecSession
                            .flatMap(p -> prestataire.demanderDebit(p)
                                    .then(Mono.defer(() -> {
                                        Instant le = horloge.maintenant();
                                        return paiements.marquerDebitDemande(p.id(), le)
                                                .thenReturn(p.avecDebitDemande(le));
                                    })))
                            .onErrorResume(e -> paiements.libererDemande(paiement.id()).then(Mono.error(e)));
                });
    }

    // ------------------------------------------------------------------ CU10 étapes 5 et 6

    @Override
    public Mono<SuiviPaiement> verifier(UUID paiementId) {
        return contexte.utilisateur()
                .flatMap(moi -> paiements.trouver(paiementId, moi.id())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Paiement introuvable.")))
                        .flatMap(p -> rapprocher(p)
                                .onErrorResume(e -> {
                                    // Le prestataire ne répond pas : l'état connu est renvoyé, le rapprochement réessaiera.
                                    JOURNAL.warn("Vérification du paiement {} impossible : {}", p.id(), e.toString());
                                    return Mono.empty();
                                })
                                .then(Mono.defer(() -> suivi(paiementId, moi.id())))));
    }

    @Override
    public Mono<SuiviPaiement> consulter(UUID paiementId) {
        return contexte.utilisateur().flatMap(moi -> suivi(paiementId, moi.id()));
    }

    @Override
    public Mono<PageReponse<Paiement>> paiementsEnAnomalie(PageDemandee page) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(paiements.parEtat(EtatPaiement.ANOMALIE, page),
                        paiements.compterParEtat(EtatPaiement.ANOMALIE), page));
    }

    private Mono<SuiviPaiement> suivi(UUID paiementId, String acheteurId) {
        return paiements.trouver(paiementId, acheteurId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Paiement introuvable.")))
                .flatMap(p -> commandes.trouver(p.commandeId(), acheteurId).map(c -> new SuiviPaiement(p, c)));
    }

    // ------------------------------------------------------------------ traitements différés

    @Override
    public Mono<Long> rapprocher() {
        Instant avant = horloge.maintenant().minus(AGE_MIN_RAPPROCHEMENT);
        return paiements.aRapprocher(avant, LOT)
                .concatMap(p -> rapprocher(p)
                        .onErrorResume(e -> {
                            JOURNAL.warn("Rapprochement du paiement {} en échec : {}", p.id(), e.toString());
                            return Mono.empty();
                        })
                        // Toujours daté, même en échec : il passe en fin de file au prochain tour.
                        .then(Mono.defer(() -> paiements.marquerVerifie(p.id(), horloge.maintenant())))
                        .thenReturn(1))
                .count();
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

    /** Interroge le prestataire sur un paiement en cours et applique son résultat. */
    private Mono<Void> rapprocher(Paiement paiement) {
        if (!paiement.etat().estEnCours() || paiement.operateur() == Operateur.AVOIR) {
            return Mono.empty();
        }
        if (paiement.sessionId() == null) {
            // Aucune session n'a été créée chez le prestataire : aucun débit n'a pu y avoir lieu (la
            // session est enregistrée AVANT toute demande de débit). Le paiement échoue quand sa
            // commande n'est plus payable.
            return commandes.trouver(paiement.commandeId())
                    .filter(c -> c.etat() != EtatCommande.EN_ATTENTE || c.estPerimee(horloge.maintenant()))
                    .flatMap(c -> reglement.echouer(paiement));
        }
        return prestataire.consulter(paiement)
                .flatMap(resultat -> reglement.appliquer(paiement, resultat, proprietes.delaiAvantInconnu()));
    }

    /** 677123456 → 6•••••456 : le numéro n'apparaît jamais en clair dans un message. */
    static String masquer(String numero) {
        if (numero == null || numero.length() < 4) {
            return "un autre numéro";
        }
        return numero.charAt(0) + "•".repeat(numero.length() - 4) + numero.substring(numero.length() - 3);
    }
}
