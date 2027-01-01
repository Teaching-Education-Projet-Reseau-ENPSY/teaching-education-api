package com.yowyob.teachingeducation.vente.application.port.in;

import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.DefiPaiement;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Paiement d'une commande par le séquestre du Kernel, en deux appels faits avec le jeton de
 * l'acheteur (CU10 ; docs/kernel/sequestre.md, étapes 2 à 6).
 */
public interface PayerUseCase {

    /**
     * Étape 1 : prépare le paiement (portefeuilles, parts figées) et demande le code à Yowyob, qui
     * l'envoie à l'acheteur. Peut être rejouée tant que le code n'a pas été soumis.
     */
    Mono<CodeDemande> demanderCode(UUID commandeId);

    /**
     * Étape 2 : met l'argent en séquestre avec le code saisi. Une seule tentative à la fois par
     * commande (409 {@code PAIEMENT_DEJA_EN_COURS}) ; jamais de nouvel essai automatique. Un séquestre
     * tenu publie {@code vente.paiement.confirme}, puis il est vérifié et libéré aussitôt.
     */
    Mono<SuiviPaiement> payer(UUID commandeId, PayerCommande commande);

    Mono<SuiviPaiement> consulter(UUID paiementId);

    /** Paiement de la commande, pour suivre son état depuis la page de la commande. */
    Mono<SuiviPaiement> paiementDeCommande(UUID commandeId);

    /** Administration de la plateforme : paiements dans un état donné (ex. TENU ou LIBERATION bloqués). */
    Mono<PageReponse<Paiement>> paiementsParEtat(EtatPaiement etat, PageDemandee page);

    /**
     * Administration : rembourser un séquestre bloqué, avant libération seulement (motif PANNE).
     * Renvoie le paiement après l'ordre (REMBOURSE, ou REMBOURSEMENT si le Kernel n'a pas répondu :
     * la tâche de rattrapage terminera).
     */
    Mono<Paiement> rembourserParAdministrateur(UUID paiementId);

    /** @param jetonDefi {@code challengeToken} reçu à l'étape 1 */
    record PayerCommande(String jetonDefi, String code) {
    }

    record CodeDemande(Paiement paiement, DefiPaiement defi) {
    }

    record SuiviPaiement(Paiement paiement, Commande commande) {
    }
}
