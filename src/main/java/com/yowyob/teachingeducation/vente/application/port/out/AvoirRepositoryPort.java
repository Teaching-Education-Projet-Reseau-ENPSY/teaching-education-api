package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.MouvementAvoir;
import reactor.core.publisher.Mono;

/** Avoir des apprenants, en ajout seul. */
public interface AvoirRepositoryPort {

    /**
     * Sérialise, jusqu'à la fin de la transaction en cours, les opérations sur l'avoir de cet
     * acheteur : deux commandes simultanées ne peuvent pas utiliser le même avoir.
     */
    Mono<Void> verrouiller(String acheteurId);

    Mono<Long> solde(String acheteurId);

    /**
     * {@code false} si ce mouvement existe déjà (même paiement, ou même commande sans paiement, et
     * même motif) : une confirmation rejouée ne crée pas un second avoir.
     */
    Mono<Boolean> enregistrer(MouvementAvoir mouvement);
}
