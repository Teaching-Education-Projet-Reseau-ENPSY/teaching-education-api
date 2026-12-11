package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.MouvementAvoir;
import reactor.core.publisher.Mono;

/** Avoir des apprenants, en ajout seul. */
public interface AvoirRepositoryPort {

    /**
     * Sérialise, jusqu'à la fin de la transaction en cours, les opérations d'argent de cet acheteur :
     * deux commandes simultanées n'utilisent pas le même avoir, et deux confirmations simultanées
     * (par exemple une commande expirée et une nouvelle) ne sont pas réglées sur la même situation.
     */
    Mono<Void> verrouiller(String acheteurId);

    Mono<Long> solde(String acheteurId);

    /**
     * {@code false} si ce mouvement existe déjà (même paiement, ou même commande sans paiement, et
     * même motif) : une confirmation rejouée ne crée pas un second avoir.
     */
    Mono<Boolean> enregistrer(MouvementAvoir mouvement);
}
