package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.Facture;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface FactureRepositoryPort {

    /**
     * Prochain numéro de facture, pris dans un compteur verrouillé de la transaction en cours : si la
     * transaction est annulée, le numéro l'est aussi. La numérotation est donc continue.
     */
    Mono<Long> prochainNumero();

    /** {@code false} si la commande a déjà sa facture. */
    Mono<Boolean> inserer(Facture facture);

    Mono<Facture> parCommande(UUID commandeId, String acheteurId);
}
