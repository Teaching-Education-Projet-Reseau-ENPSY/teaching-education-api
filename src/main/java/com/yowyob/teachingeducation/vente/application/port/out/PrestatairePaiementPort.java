package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.DefiPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.Sequestre;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Séquestre du core PAYMENT du Kernel (docs/kernel/sequestre.md, matrice K27 à K32). Implémenté par
 * le Kernel ({@code teaching.vente.mode-paiement=KERNEL}) ou par un Kernel simulé pour le
 * développement ({@code SIMULE}).
 *
 * <p>Les échecs du Kernel arrivent en {@link EchecPrestataire} : {@link EchecPrestataire#certain()}
 * dit si l'on SAIT qu'aucun argent n'a bougé (refus 4xx), ou si la réponse s'est perdue.
 */
public interface PrestatairePaiementPort {

    /** Portefeuille de l'acheteur ({@code GET /wallets/mine}, avec son jeton) ; vide s'il n'en a pas. */
    Mono<String> portefeuilleAcheteur(String jetonAcheteur);

    /** Portefeuille d'une organisation ({@code GET /wallets/owner/{id}}) ; vide si elle n'en a pas. */
    Mono<String> portefeuilleOrganisation(String organisationId);

    /** {@code POST /escrows/challenge}, avec le jeton de l'acheteur : Yowyob lui envoie un code. */
    Mono<DefiPaiement> demanderCode(Paiement paiement, String jetonAcheteur);

    /**
     * {@code POST /escrows}, avec le jeton de l'acheteur, le jeton du défi et son code. JAMAIS rejoué
     * automatiquement : en cas d'échec, l'appelant relit le séquestre par {@link #sequestreDe(UUID)}.
     */
    Mono<Sequestre> creerSequestre(Paiement paiement, String jetonDefi, String code, String jetonAcheteur);

    /** {@code GET /escrows?subjectType=TE_COMMANDE&subjectId=<commande>} ; vide s'il n'y en a pas. */
    Mono<Sequestre> sequestreDe(UUID commandeId);

    /** {@code GET /escrows/{id}}. */
    Mono<Sequestre> sequestre(String sequestreId);

    /** {@code POST /escrows/{id}/release} (compte de service) : chaque part va à son portefeuille. */
    Mono<Sequestre> liberer(String sequestreId);

    /** {@code POST /escrows/{id}/refund} (compte de service) : remboursement total à l'acheteur. */
    Mono<Sequestre> rembourser(String sequestreId, String motif);

    /** {@code POST /escrows/{id}/freeze} (compte de service) : vente contestée, avant libération. */
    Mono<Sequestre> geler(String sequestreId, String motif);

    /**
     * Échec d'un appel au séquestre.
     *
     * @param certain vrai quand le Kernel a répondu par un refus (4xx) : rien n'a été fait ; faux quand
     *                la réponse s'est perdue (délai, coupure, 5xx) : l'opération a pu avoir lieu
     * @param raison  {@link Paiement#CODE_REFUSE}, {@link Paiement#SOLDE_INSUFFISANT}, ou nul
     */
    final class EchecPrestataire extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final boolean certain;
        private final String raison;

        public EchecPrestataire(boolean certain, String raison, String message, Throwable cause) {
            super(message, cause);
            this.certain = certain;
            this.raison = raison;
        }

        public boolean certain() {
            return certain;
        }

        public String raison() {
            return raison;
        }
    }
}
