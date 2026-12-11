package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.vente.VenteProperties;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase;
import com.yowyob.teachingeducation.vente.application.port.in.TraiterPaiementsUseCase;
import com.yowyob.teachingeducation.vente.application.port.out.CommandeRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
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
 * <p>Les appels au prestataire sont faits HORS transaction ; seul l'effet de leur résultat est
 * appliqué en transaction ({@link ReglementCommandes}).
 */
@Service
public class PaiementService implements PayerUseCase, TraiterPaiementsUseCase {

    private static final Logger JOURNAL = LoggerFactory.getLogger(PaiementService.class);

    /** Laisse à l'apprenant le temps de valider sur son téléphone avant le premier rapprochement. */
    static final Duration AGE_MIN_RAPPROCHEMENT = Duration.ofMinutes(1);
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
                            .flatMap(existant -> reprendre(commande, existant))
                            .switchIfEmpty(Mono.defer(() -> nouveau(commande, demande)));
                })
                .onErrorMap(ErreursVente::traduire);
    }

    /** Un paiement existe déjà pour la commande : on le renvoie, en relançant la demande de débit si elle n'a pas abouti. */
    private Mono<PaiementDemande> reprendre(Commande commande, Paiement existant) {
        if (!existant.etat().estEnCours()) {
            return Mono.error(new Erreurs.Conflit("COMMANDE_NON_PAYABLE",
                    "Le paiement de cette commande est déjà " + existant.etat() + "."));
        }
        Mono<Paiement> pret = existant.sessionId() == null ? demanderDebit(commande, existant) : Mono.just(existant);
        return pret.map(p -> new PaiementDemande(p, false));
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
                        : paiements.parCle(paiement.cleIdempotence()).flatMap(p -> reprendre(commande, p)));
    }

    /**
     * Demande le débit au prestataire, avec la clé d'idempotence du paiement. En cas d'échec de
     * l'appel, le paiement reste initié sans session : rejouer {@link #payer} relance la demande avec la
     * même clé, sans risque de double débit.
     */
    private Mono<Paiement> demanderDebit(Commande commande, Paiement paiement) {
        String libelle = "Teaching/Education - commande " + commande.id();
        return prestataire.demanderDebit(paiement, libelle)
                .flatMap(session -> paiements.enregistrerSession(paiement.id(), session)
                        .thenReturn(paiement.avecSession(session)));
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
                                .then(suivi(paiementId, moi.id()))));
    }

    @Override
    public Mono<SuiviPaiement> consulter(UUID paiementId) {
        return contexte.utilisateur().flatMap(moi -> suivi(paiementId, moi.id()));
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
                        .thenReturn(1)
                        .onErrorResume(e -> {
                            JOURNAL.warn("Rapprochement du paiement {} en échec : {}", p.id(), e.toString());
                            return Mono.empty();
                        }))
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
            // La demande de débit n'a jamais été acceptée par le prestataire (pas d'identifiant de
            // session) : on ne peut pas l'interroger. Le paiement échoue quand sa commande n'est plus
            // payable. Point à confirmer avec le Kernel : retrouver une session par sa référence, pour
            // couvrir une réponse perdue (matrice des capacités, K29).
            return commandes.trouver(paiement.commandeId())
                    .filter(c -> c.etat() != EtatCommande.EN_ATTENTE || c.estPerimee(horloge.maintenant()))
                    .flatMap(c -> reglement.echouer(paiement));
        }
        return prestataire.consulter(paiement)
                .flatMap(resultat -> reglement.appliquer(paiement, resultat, proprietes.delaiAvantInconnu()));
    }
}
