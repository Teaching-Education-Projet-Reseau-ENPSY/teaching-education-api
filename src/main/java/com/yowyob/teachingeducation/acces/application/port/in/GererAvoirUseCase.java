package com.yowyob.teachingeducation.acces.application.port.in;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Avoirs des apprenants (règle 3.3) : argent débité que la plateforme n'a pas pu honorer. Un avoir
 * se déduit des paiements suivants, sur n'importe quel cours ; il n'est jamais versé en argent.
 * Chaque opération est idempotente : le paiement concerné sert de clé.
 */
public interface GererAvoirUseCase {

    /** Inscrit un avoir de {@code montantXaf} pour ce paiement. */
    Mono<Void> crediter(String apprenantId, String paiementId, long montantXaf);

    /** Utilise de l'avoir pour ce paiement. Échoue avec {@code AvoirInsuffisantException} s'il manque. */
    Mono<Void> debiter(String apprenantId, String paiementId, long montantXaf);

    /**
     * Achat remboursé en totalité : l'avoir qu'il avait utilisé revient à l'apprenant. Sans effet si cet
     * avoir n'avait pas été utilisé pour ce paiement, ou s'il a déjà été restitué.
     */
    Mono<Void> restituer(String apprenantId, String paiementId, long montantXaf);

    /** Solde utilisable de l'apprenant, en XAF (lu par M7 pour construire un paiement). */
    Mono<Long> solde(String apprenantId);

    /** Contrôle de conservation : clés des événements dont débits et crédits diffèrent (attendu : aucune). */
    Flux<String> evenementsDesequilibres();
}
