package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.Facture;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface FactureRepositoryPort {

    /** Prochain numéro de la séquence continue des factures. */
    Mono<Long> prochainNumero();

    /** {@code false} si la commande a déjà sa facture. */
    Mono<Boolean> inserer(Facture facture);

    Mono<Facture> parCommande(UUID commandeId, String acheteurId);
}
